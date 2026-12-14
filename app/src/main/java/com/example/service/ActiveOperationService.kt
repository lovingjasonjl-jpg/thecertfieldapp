package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.firebase.CertRepository
import com.example.data.model.CommsMessage
import com.example.data.model.FieldUnit
import com.example.data.model.MessageType
import com.example.data.model.Operation
import com.example.data.model.OperatorProfile
import com.example.data.model.RoleFormatter
import com.example.data.model.UnitStatus
import com.example.location.FieldLocationTracker
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * Foreground service active strictly while the operator has an active operation selected.
 * Keeps live GPS telemetry updating when the screen locks or app is minimized, and posts
 * real-time Android notifications for emergency alerts and incoming team comms messages.
 */
class ActiveOperationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var locationJob: Job? = null

    @Volatile
    private var activeOperationId: String? = null

    @Volatile
    private var activeOperationName: String = "Active Operation"

    @Volatile
    private var activeJoinCode: String = ""

    @Volatile
    private var isSharingGps: Boolean = true

    @Volatile
    private var latestOperation: Operation? = null

    @Volatile
    private var latestProfile: OperatorProfile? = null

    @Volatile
    private var latestMyUnit: FieldUnit? = null

    @Volatile
    private var lastBackgroundTelemetryMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(this)
        }
        ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_USER_PAUSE -> {
                ActiveAppTracker.notifyStopRequestedFromNotification()
                stopSelfCleanly()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopSelfCleanly()
                return START_NOT_STICKY
            }
        }

        val opId = intent?.getStringExtra(EXTRA_OP_ID)?.takeIf { it.isNotBlank() }
        val user = Firebase.auth.currentUser
        if (opId == null || user == null || !hasLocationPermission(this)) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        val opName = intent.getStringExtra(EXTRA_OP_NAME)?.takeIf { it.isNotBlank() } ?: "Active Operation"
        val joinCode = intent.getStringExtra(EXTRA_OP_CODE).orEmpty()
        val sharingGps = intent.getBooleanExtra(EXTRA_IS_SHARING_GPS, true)

        activeOperationName = opName
        activeJoinCode = joinCode
        isSharingGps = sharingGps

        val ongoingNotification = buildOngoingNotification(
            operationName = opName,
            joinCode = joinCode,
            sharingGps = sharingGps,
            activeAlertText = latestOperation?.takeIf { it.activeAlert }?.activeAlertLabel,
        )

        try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                0
            }
            ServiceCompat.startForeground(this, ONGOING_NOTIFICATION_ID, ongoingNotification, fgsType)
        } catch (_: SecurityException) {
            stopSelfCleanly()
            return START_NOT_STICKY
        } catch (_: IllegalStateException) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        if (activeOperationId != opId || monitorJob?.isActive != true) {
            activeOperationId = opId
            startOperationMonitoring(opId, user.uid)
        } else {
            refreshOngoingNotification()
        }
        restartLocationTrackingIfNeeded(opId)

        return START_REDELIVER_INTENT
    }

    private fun startOperationMonitoring(opId: String, uid: String) {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val repository = CertRepository(applicationContext)

            launch {
                var seededOp = false
                var previousAlert = false
                var previousAlertLabel: String? = null
                repository.observeOperation(opId)
                    .catch { /* Ignore transient listener errors */ }
                    .collect { op ->
                        if (op == null || uid !in op.memberUids || Firebase.auth.currentUser?.uid != uid) {
                            stopSelfCleanly()
                            return@collect
                        }
                        latestOperation = op
                        activeOperationName = op.name
                        activeJoinCode = op.joinCode

                        if (!seededOp) {
                            seededOp = true
                            previousAlert = op.activeAlert
                            previousAlertLabel = op.activeAlertLabel
                        } else {
                            val alertActivatedOrUpdated = op.activeAlert &&
                                (!previousAlert || op.activeAlertLabel != previousAlertLabel)
                            previousAlert = op.activeAlert
                            previousAlertLabel = op.activeAlertLabel

                            if (alertActivatedOrUpdated && !ActiveAppTracker.isAppForeground.value) {
                                postEmergencyAlertNotification(
                                    operationName = op.name,
                                    alertLabel = op.activeAlertLabel?.takeIf { it.isNotBlank() }
                                        ?: "EMERGENCY RESPONSE ACTIVE",
                                )
                            }
                        }
                        refreshOngoingNotification()
                    }
            }

            launch {
                repository.observeOperatorProfile(uid)
                    .catch { /* Ignore transient listener errors */ }
                    .collect { profile ->
                        latestProfile = profile
                        if (profile != null && profile.activeOperationId != opId) {
                            stopSelfCleanly()
                        }
                    }
            }

            launch {
                repository.observeUnits(opId, uid)
                    .catch { /* Ignore transient listener errors */ }
                    .collect { units ->
                        latestMyUnit = units.firstOrNull { it.userId == uid }
                    }
            }

            launch {
                var seededMessages = false
                val seenIds = mutableSetOf<String>()
                repository.observeMessages(opId, uid)
                    .catch { /* Ignore transient listener errors */ }
                    .collect { messages ->
                        if (!seededMessages) {
                            seededMessages = true
                            messages.forEach { if (it.id.isNotBlank()) seenIds.add(it.id) }
                            return@collect
                        }
                        val freshMessages = messages.filter { it.id.isNotBlank() && seenIds.add(it.id) }
                        if (!ActiveAppTracker.isAppForeground.value) {
                            freshMessages
                                .filter { it.senderUid != uid }
                                .takeLast(3)
                                .forEach { msg ->
                                    postCommsMessageNotification(msg)
                                }
                        }
                    }
            }
        }
    }

    private fun restartLocationTrackingIfNeeded(opId: String) {
        locationJob?.cancel()
        if (!isSharingGps || !hasLocationPermission(this)) return

        val tracker = FieldLocationTracker(applicationContext)
        locationJob = serviceScope.launch {
            val repository = CertRepository(applicationContext)
            tracker.observeLocationUpdates(5000L)
                .catch { /* Ignore transient location provider errors */ }
                .collect { reading ->
                    if (ActiveAppTracker.isAppForeground.value) return@collect
                    if (!isSharingGps) return@collect
                    val now = System.currentTimeMillis()
                    if (now - lastBackgroundTelemetryMs < 5000L) return@collect

                    val op = latestOperation ?: return@collect
                    if (op.id != opId) return@collect
                    val uid = Firebase.auth.currentUser?.uid ?: return@collect
                    if (uid !in op.memberUids) return@collect

                    val profile = latestProfile
                    val myUnit = latestMyUnit
                    lastBackgroundTelemetryMs = now

                    repository.upsertMyUnitTelemetry(
                        operationId = op.id,
                        memberUids = op.memberUids,
                        callsign = myUnit?.callsign ?: profile?.callsign?.ifBlank { "UNIT-1" } ?: "UNIT-1",
                        squadName = myUnit?.squadName ?: op.squadNames.firstOrNull() ?: "Alpha Squad",
                        role = RoleFormatter.displayName(myUnit?.role ?: profile?.role),
                        status = UnitStatus.fromRaw(myUnit?.status),
                        latitude = reading.latitude,
                        longitude = reading.longitude,
                        accuracyMeters = reading.accuracyMeters,
                        headingDegrees = reading.bearingDegrees,
                        speedMps = reading.speedMps,
                        batteryPercent = reading.batteryPercent,
                        assignedZoneId = myUnit?.assignedZoneId,
                    )
                }
        }
    }

    private fun refreshOngoingNotification() {
        val notification = buildOngoingNotification(
            operationName = activeOperationName,
            joinCode = activeJoinCode,
            sharingGps = isSharingGps,
            activeAlertText = latestOperation?.takeIf { it.activeAlert }?.activeAlertLabel,
        )
        safeNotify(ONGOING_NOTIFICATION_ID, notification)
    }

    private fun buildOngoingNotification(
        operationName: String,
        joinCode: String,
        sharingGps: Boolean,
        activeAlertText: String?,
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val pauseIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, ActiveOperationService::class.java).apply {
                action = ACTION_USER_PAUSE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val codePart = if (joinCode.isNotBlank()) "Code $joinCode • " else ""
        val statusPart = when {
            !activeAlertText.isNullOrBlank() -> "ALERT: $activeAlertText"
            sharingGps -> "Live background GPS & alert monitoring active"
            else -> "Background alert & comms monitoring active (GPS paused)"
        }

        return NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_cert_field)
            .setContentTitle("$operationName — Active Op")
            .setContentText("$codePart$statusPart")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$codePart$statusPart"))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .addAction(0, "Pause Tracking", pauseIntent)
            .build()
    }

    private fun postEmergencyAlertNotification(
        operationName: String,
        alertLabel: String,
    ) {
        val openAppIntent = PendingIntent.getActivity(
            this,
            200,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_cert_field)
            .setContentTitle("ALERT • $operationName")
            .setContentText(alertLabel)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alertLabel))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .build()

        safeNotify(ALERT_NOTIFICATION_ID, notification)
    }

    private fun postCommsMessageNotification(msg: CommsMessage) {
        val openAppIntent = PendingIntent.getActivity(
            this,
            201,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val isAlert = msg.parsedType == MessageType.ALERT
        val channelId = if (isAlert) CHANNEL_ALERTS else CHANNEL_COMMS
        val bodyText = msg.body
        val title = "${msg.senderCallsign.ifBlank { "TEAM" }} • ${msg.targetChannel.ifBlank { "ALL HANDS" }}"

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_stat_cert_field)
            .setContentTitle(title)
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(if (isAlert) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(if (isAlert) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .build()

        val id = COMMS_NOTIFICATION_BASE_ID + (msg.id.hashCode() and 0x0FFF)
        safeNotify(id, notification)
    }

    @SuppressLint("MissingPermission")
    private fun safeNotify(id: Int, notification: Notification) {
        if (!hasNotificationPermission(this)) return
        try {
            NotificationManagerCompat.from(this).notify(id, notification)
        } catch (_: SecurityException) {
            // Permission may have been revoked mid-session
        }
    }

    private fun stopSelfCleanly() {
        monitorJob?.cancel()
        locationJob?.cancel()
        activeOperationId = null
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        stopSelf()
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        locationJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ONGOING = "cert_active_op_ongoing"
        const val CHANNEL_COMMS = "cert_comms_messages"
        const val CHANNEL_ALERTS = "cert_emergency_alerts"

        private const val ONGOING_NOTIFICATION_ID = 4101
        private const val ALERT_NOTIFICATION_ID = 4102
        private const val COMMS_NOTIFICATION_BASE_ID = 4200

        private const val ACTION_START_OR_UPDATE = "com.example.service.ACTION_START_OR_UPDATE"
        private const val ACTION_STOP = "com.example.service.ACTION_STOP"
        private const val ACTION_USER_PAUSE = "com.example.service.ACTION_USER_PAUSE"

        private const val EXTRA_OP_ID = "extra_op_id"
        private const val EXTRA_OP_NAME = "extra_op_name"
        private const val EXTRA_OP_CODE = "extra_op_code"
        private const val EXTRA_IS_SHARING_GPS = "extra_is_sharing_gps"

        fun hasLocationPermission(context: Context): Boolean {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }

        fun hasNotificationPermission(context: Context): Boolean {
            return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        }

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

            val ongoingChannel = NotificationChannel(
                CHANNEL_ONGOING,
                "Active Operation Tracking",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Persistent status notification while participating in an active operation"
                setShowBadge(false)
            }

            val commsChannel = NotificationChannel(
                CHANNEL_COMMS,
                "Field Team Comms",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Incoming radio & squad messages while in an active operation"
            }

            val alertsChannel = NotificationChannel(
                CHANNEL_ALERTS,
                "Emergency Field Alerts",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "High-priority emergency alerts triggered by teammates or command"
                enableVibration(true)
            }

            manager.createNotificationChannels(listOf(ongoingChannel, commsChannel, alertsChannel))
        }

        fun startOrUpdate(
            context: Context,
            operationId: String,
            operationName: String,
            joinCode: String,
            isSharingGps: Boolean,
        ) {
            if (operationId.isBlank() || !hasLocationPermission(context)) return
            ensureChannels(context)
            val intent = Intent(context, ActiveOperationService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_OP_ID, operationId)
                putExtra(EXTRA_OP_NAME, operationName)
                putExtra(EXTRA_OP_CODE, joinCode)
                putExtra(EXTRA_IS_SHARING_GPS, isSharingGps)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: SecurityException) {
                // Background FGS location start restricted or permission revoked
            } catch (_: IllegalStateException) {
                // App not in eligible state to start foreground service
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, ActiveOperationService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
