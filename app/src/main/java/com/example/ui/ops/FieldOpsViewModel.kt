package com.example.ui.ops

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.CertRepository
import com.example.data.model.CommsMessage
import com.example.data.model.DEFAULT_ROLE_NAMES
import com.example.data.model.FieldUnit
import com.example.data.model.MemberRights
import com.example.data.model.MessageType
import com.example.data.model.Operation
import com.example.data.model.OperatorProfile
import com.example.data.model.PatrolZone
import com.example.data.model.RoleFormatter
import com.example.data.model.TacticalCodesConfig
import com.example.data.model.UiState
import com.example.data.model.UnitStatus
import com.example.data.model.ZonePriority
import com.example.data.model.ZoneShapeType
import com.example.data.model.ZoneStatus
import com.example.domain.GeoCoordinate
import com.example.domain.GeoMath
import com.example.location.LiveGpsReading
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class FieldTab(val label: String) {
    LIVE_MAP("Live Map"),
    ZONES("Zones"),
    TEAMS("Teams"),
    COMMS("Comms"),
}

enum class MapStyleMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SATELLITE("Satellite"),
}

data class ZoneDraftState(
    val isDrawing: Boolean = false,
    val editingZoneId: String? = null,
    val editingZoneName: String? = null,
    val shapeType: ZoneShapeType = ZoneShapeType.CIRCLE,
    val centerPoint: GeoCoordinate? = null,
    val radiusMeters: Double = 250.0,
    val polygonPoints: List<GeoCoordinate> = emptyList(),
    val showConfirmDialog: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class FieldOpsViewModel(
    private val repository: CertRepository,
    val currentUserId: String,
    private val defaultDisplayName: String,
) : ViewModel() {

    private companion object {
        const val TAG = "FieldOpsVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val TELEMETRY_PUSH_INTERVAL_MS = 5000L
    }

    private fun <T> Flow<T>.toUiStateFlow(errorLabel: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, errorLabel, rootError)
                emit(UiState.Error(rootError.message ?: errorLabel))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    // --- PROFILE & OPERATIONS ---

    val operatorProfileState: StateFlow<UiState<OperatorProfile?>> =
        repository.observeOperatorProfile(currentUserId)
            .toUiStateFlow("Failed to load operator profile")

    val operationsState: StateFlow<UiState<List<Operation>>> =
        repository.observeOperations(currentUserId)
            .toUiStateFlow("Failed to load operations")

    val activeOperationState: StateFlow<UiState<Operation?>> = combine(
        operatorProfileState,
        operationsState,
    ) { profileUi, opsUi ->
        when {
            profileUi is UiState.Error -> UiState.Error(profileUi.message)
            opsUi is UiState.Error -> UiState.Error(opsUi.message)
            profileUi is UiState.Loading || opsUi is UiState.Loading -> UiState.Loading
            else -> {
                val activeId = (profileUi as? UiState.Success)?.data?.activeOperationId
                    ?.takeIf { it.isNotBlank() }
                val ops = (opsUi as? UiState.Success)?.data ?: emptyList()
                val matched = if (activeId == null) null else ops.firstOrNull { it.id == activeId }
                UiState.Success(matched)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
    )

    private val activeOperationIdFlow: Flow<String?> = activeOperationState.map { state ->
        (state as? UiState.Success)?.data?.id?.takeIf { it.isNotBlank() }
    }

    val unitsState: StateFlow<UiState<List<FieldUnit>>> = activeOperationIdFlow
        .flatMapLatest { opId ->
            if (opId == null) flowOf(emptyList()) else repository.observeUnits(opId, currentUserId)
        }
        .toUiStateFlow("Failed to observe live units")

    val zonesState: StateFlow<UiState<List<PatrolZone>>> = activeOperationIdFlow
        .flatMapLatest { opId ->
            if (opId == null) flowOf(emptyList()) else repository.observeZones(opId, currentUserId)
        }
        .toUiStateFlow("Failed to observe patrol zones")

    val messagesState: StateFlow<UiState<List<CommsMessage>>> = activeOperationIdFlow
        .flatMapLatest { opId ->
            if (opId == null) flowOf(emptyList()) else repository.observeMessages(opId, currentUserId)
        }
        .toUiStateFlow("Failed to observe comms log")

    // --- UI & TELEMETRY STATE ---

    private val _selectedTab = MutableStateFlow(FieldTab.LIVE_MAP)
    val selectedTab: StateFlow<FieldTab> = _selectedTab.asStateFlow()

    private val _myLocation = MutableStateFlow<LiveGpsReading?>(null)
    val myLocation: StateFlow<LiveGpsReading?> = _myLocation.asStateFlow()

    private val _isLocationSharingEnabled = MutableStateFlow(true)
    val isLocationSharingEnabled: StateFlow<Boolean> = _isLocationSharingEnabled.asStateFlow()

    private val _isBackgroundOpsEnabled = MutableStateFlow(true)
    val isBackgroundOpsEnabled: StateFlow<Boolean> = _isBackgroundOpsEnabled.asStateFlow()

    private val _selectedSquadFilter = MutableStateFlow<String?>(null)
    val selectedSquadFilter: StateFlow<String?> = _selectedSquadFilter.asStateFlow()

    private val _selectedCommsChannel = MutableStateFlow("ALL HANDS")
    val selectedCommsChannel: StateFlow<String> = _selectedCommsChannel.asStateFlow()

    private val _mapStyleMode = MutableStateFlow(MapStyleMode.DARK)
    val mapStyleMode: StateFlow<MapStyleMode> = _mapStyleMode.asStateFlow()

    private val _focusedCoordinate = MutableStateFlow<GeoCoordinate?>(null)
    val focusedCoordinate: StateFlow<GeoCoordinate?> = _focusedCoordinate.asStateFlow()

    private val _zoneDraft = MutableStateFlow(ZoneDraftState())
    val zoneDraft: StateFlow<ZoneDraftState> = _zoneDraft.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackMessages = _snackMessages.asSharedFlow()

    private var lastTelemetryPushMs = 0L
    private val clearedStaleOperationIds = mutableSetOf<String>()

    init {
        // Auto-clear stale activeOperationId when an operation was deleted or membership ended
        viewModelScope.launch {
            combine(operatorProfileState, operationsState, _isBusy) { profileUi, opsUi, busy ->
                Triple(profileUi, opsUi, busy)
            }.collect { (profileUi, opsUi, busy) ->
                val activeId = (profileUi as? UiState.Success)?.data?.activeOperationId
                    ?.takeIf { it.isNotBlank() }
                val ops = (opsUi as? UiState.Success)?.data
                if (activeId != null && ops != null && !busy && ops.none { it.id == activeId }) {
                    if (clearedStaleOperationIds.add(activeId)) {
                        delay(1200L)
                        val latestActiveId = (operatorProfileState.value as? UiState.Success)
                            ?.data?.activeOperationId?.takeIf { it.isNotBlank() }
                        val latestOps = (operationsState.value as? UiState.Success)?.data
                        if (latestActiveId == activeId &&
                            latestOps != null &&
                            !_isBusy.value &&
                            latestOps.none { it.id == activeId }
                        ) {
                            repository.setActiveOperationId(null)
                        }
                    }
                } else if (activeId != null && ops != null && ops.any { it.id == activeId }) {
                    clearedStaleOperationIds.remove(activeId)
                }
            }
        }

        // Reset operation-scoped UI state when switching operations or if zone rights are revoked
        viewModelScope.launch {
            var previousOpId: String? = null
            activeOperationState.collect { opState ->
                val op = (opState as? UiState.Success)?.data
                val opId = op?.id?.takeIf { it.isNotBlank() }
                if (opId != previousOpId) {
                    previousOpId = opId
                    _selectedSquadFilter.value = null
                    _selectedCommsChannel.value = "ALL HANDS"
                    _zoneDraft.value = ZoneDraftState()
                    _focusedCoordinate.value = null
                } else if (op != null) {
                    val squadFilter = _selectedSquadFilter.value
                    if (squadFilter != null && squadFilter !in op.squadNames) {
                        _selectedSquadFilter.value = null
                    }
                    val commsCh = _selectedCommsChannel.value
                    if (commsCh != "ALL HANDS" && commsCh !in op.squadNames) {
                        _selectedCommsChannel.value = "ALL HANDS"
                    }
                    if (!op.rightsFor(currentUserId).canManageZones && _zoneDraft.value.isDrawing) {
                        _zoneDraft.value = ZoneDraftState()
                    }
                }
            }
        }

        // Keep denormalized memberUids synced across subcollections whenever new teammates join
        viewModelScope.launch {
            combine(
                activeOperationState,
                unitsState,
                zonesState,
                messagesState,
            ) { opState, uState, zState, mState ->
                val op = (opState as? UiState.Success)?.data ?: return@combine null
                val units = (uState as? UiState.Success)?.data ?: emptyList()
                val zones = (zState as? UiState.Success)?.data ?: emptyList()
                val msgs = (mState as? UiState.Success)?.data ?: emptyList()
                Quadruple(op, units, zones, msgs)
            }.collect { tuple ->
                if (tuple != null) {
                    val (op, units, zones, msgs) = tuple
                    val targetSet = op.memberUids.toSet()
                    val activeUnits = units.filter { it.userId in targetSet }
                    val needsSync = activeUnits.any { it.memberUids.toSet() != targetSet } ||
                        zones.any { it.memberUids.toSet() != targetSet } ||
                        msgs.take(100).any { it.memberUids.toSet() != targetSet }
                    if (needsSync) {
                        repository.syncMemberUidsAcrossSubcollections(
                            operationId = op.id,
                            targetMemberUids = op.memberUids,
                            units = activeUnits,
                            zones = zones,
                            messages = msgs,
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: FieldTab) {
        _selectedTab.value = tab
    }

    fun setSquadFilter(squad: String?) {
        _selectedSquadFilter.value = squad
    }

    fun setCommsChannel(channel: String) {
        _selectedCommsChannel.value = channel
    }

    fun setMapStyleMode(mode: MapStyleMode) {
        _mapStyleMode.value = mode
    }

    fun focusMapOn(lat: Double, lng: Double) {
        _focusedCoordinate.value = GeoCoordinate(lat, lng)
        _selectedTab.value = FieldTab.LIVE_MAP
    }

    fun clearFocusedCoordinate() {
        _focusedCoordinate.value = null
    }

    fun toggleLocationSharing(enabled: Boolean) {
        _isLocationSharingEnabled.value = enabled
        val msg = if (enabled) "Live GPS broadcast enabled" else "Live GPS broadcast paused"
        _snackMessages.tryEmit(msg)
    }

    fun toggleBackgroundOps(enabled: Boolean) {
        _isBackgroundOpsEnabled.value = enabled
        val msg = if (enabled) {
            "Active-op background tracking & alert notifications enabled"
        } else {
            "Background tracking paused (foreground only)"
        }
        _snackMessages.tryEmit(msg)
    }

    fun onNewGpsReading(reading: LiveGpsReading) {
        _myLocation.value = reading
        if (!_isLocationSharingEnabled.value) return
        val now = System.currentTimeMillis()
        if (now - lastTelemetryPushMs < TELEMETRY_PUSH_INTERVAL_MS) return
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        if (currentUserId !in op.memberUids) return
        val profile = (operatorProfileState.value as? UiState.Success)?.data ?: return
        val myUnit = ((unitsState.value as? UiState.Success)?.data ?: emptyList())
            .firstOrNull { it.userId == currentUserId }

        lastTelemetryPushMs = now
        viewModelScope.launch {
            repository.upsertMyUnitTelemetry(
                operationId = op.id,
                memberUids = op.memberUids,
                callsign = myUnit?.callsign ?: profile.callsign.ifBlank { "UNIT-1" },
                squadName = myUnit?.squadName ?: op.squadNames.firstOrNull() ?: "Alpha Squad",
                role = RoleFormatter.displayName(myUnit?.role ?: profile.role),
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

    fun saveOperatorProfile(callsign: String, role: String) {
        val currentPresets = (operatorProfileState.value as? UiState.Success)?.data?.resolvedRolePresets
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.upsertOperatorProfile(
                callsign = callsign,
                displayName = defaultDisplayName,
                role = role,
                customRoles = currentPresets,
            )
            _isBusy.value = false
            res.onSuccess {
                _snackMessages.tryEmit("Identity saved (${callsign.trim()} • ${role.trim()})")
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to save profile")
            }
        }
    }

    fun saveCustomRoles(callsign: String, activeRole: String, customRoles: List<String>) {
        val safeCallsign = callsign.trim().take(24).let { if (it.length >= 2) it else "UNIT-1" }
        val safeRole = activeRole.trim().take(32).let {
            if (it.length >= 2) it else customRoles.firstOrNull() ?: "Field Operator"
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.upsertOperatorProfile(
                callsign = safeCallsign,
                displayName = defaultDisplayName,
                role = safeRole,
                customRoles = customRoles,
            )
            _isBusy.value = false
            res.onSuccess {
                _snackMessages.tryEmit("Custom role list saved")
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to save custom roles")
            }
        }
    }

    fun updateOperationRoleNames(roleNames: List<String>) {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        if (!op.rightsFor(currentUserId).canManageTeams) {
            _snackMessages.tryEmit("Role editing access restricted by Commander")
            return
        }
        val profile = (operatorProfileState.value as? UiState.Success)?.data
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateOperationRoleNames(op.id, roleNames)
            if (res.isSuccess && profile != null) {
                repository.upsertOperatorProfile(
                    callsign = profile.callsign.ifBlank { "UNIT-1" },
                    displayName = defaultDisplayName,
                    role = profile.roleDisplayName,
                    customRoles = roleNames,
                )
            }
            _isBusy.value = false
            res.onSuccess {
                _snackMessages.tryEmit("Operation roles updated")
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to update operation roles")
            }
        }
    }

    fun createOperation(
        operationName: String,
        callsign: String,
        role: String,
        squadNamesRaw: String,
    ) {
        val loc = _myLocation.value
        val lat = loc?.latitude ?: 37.7749
        val lng = loc?.longitude ?: -122.4194
        val squads = squadNamesRaw.split(",")
            .map { it.trim().take(32) }
            .filter { it.length >= 2 }
            .distinctBy { it.lowercase() }
            .take(12)
            .ifEmpty { listOf("Alpha Squad", "Bravo Squad", "Perimeter Unit") }
        val existingPresets = (operatorProfileState.value as? UiState.Success)?.data
            ?.resolvedRolePresets
            ?: DEFAULT_ROLE_NAMES

        viewModelScope.launch {
            _isBusy.value = true
            val profileRes = repository.upsertOperatorProfile(
                callsign = callsign,
                displayName = defaultDisplayName,
                role = role,
                customRoles = existingPresets,
            )
            if (profileRes.isFailure) {
                _isBusy.value = false
                _snackMessages.tryEmit(profileRes.exceptionOrNull()?.message ?: "Invalid operator profile")
                return@launch
            }
            val existingProfile = (operatorProfileState.value as? UiState.Success)?.data
            val profile = (existingProfile ?: OperatorProfile(
                userId = currentUserId,
                displayName = defaultDisplayName,
                customRoles = existingPresets,
            )).copy(
                userId = currentUserId,
                callsign = callsign.trim(),
                displayName = defaultDisplayName,
                role = role.trim(),
                customRoles = existingPresets,
            )
            val opRes = repository.createOperation(
                name = operationName,
                squadNames = squads,
                centerLat = lat,
                centerLng = lng,
                profile = profile,
                initialLat = lat,
                initialLng = lng,
            )
            _isBusy.value = false
            opRes.onSuccess {
                _snackMessages.tryEmit("Operation active — share your join code with teammates")
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to create operation")
            }
        }
    }

    fun joinOperationByCode(
        joinCode: String,
        callsign: String,
        role: String,
    ) {
        val loc = _myLocation.value
        val lat = loc?.latitude ?: 37.7749
        val lng = loc?.longitude ?: -122.4194
        val existingPresets = (operatorProfileState.value as? UiState.Success)?.data
            ?.resolvedRolePresets
            ?: DEFAULT_ROLE_NAMES

        viewModelScope.launch {
            _isBusy.value = true
            val profileRes = repository.upsertOperatorProfile(
                callsign = callsign,
                displayName = defaultDisplayName,
                role = role,
                customRoles = existingPresets,
            )
            if (profileRes.isFailure) {
                _isBusy.value = false
                _snackMessages.tryEmit(profileRes.exceptionOrNull()?.message ?: "Invalid operator profile")
                return@launch
            }
            val profile = OperatorProfile(
                userId = currentUserId,
                callsign = callsign.trim(),
                displayName = defaultDisplayName,
                role = role.trim(),
                customRoles = existingPresets,
            )
            val res = repository.joinOperationByCode(
                rawCode = joinCode,
                profile = profile,
                initialLat = lat,
                initialLng = lng,
            )
            _isBusy.value = false
            res.onSuccess {
                _snackMessages.tryEmit("Joined operation network")
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Could not join operation")
            }
        }
    }

    fun selectExistingOperation(operationId: String) {
        viewModelScope.launch {
            repository.setActiveOperationId(operationId).onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to switch operation")
            }
        }
    }

    fun switchToOperationHub() {
        viewModelScope.launch {
            repository.setActiveOperationId(null).onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to switch operation")
            }
        }
    }

    fun leaveOperation(operationId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.leaveOperation(operationId)
            _isBusy.value = false
            res.onSuccess {
                _snackMessages.tryEmit("Removed from operation list")
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Commander cannot leave; delete instead")
            }
        }
    }

    fun leaveCurrentOperation() {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        leaveOperation(op.id)
    }

    fun deleteOperation(operationId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteOperation(operationId)
            _isBusy.value = false
            res.onSuccess {
                _snackMessages.tryEmit("Operation deleted")
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to delete operation")
            }
        }
    }

    fun deleteCurrentOperation() {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        deleteOperation(op.id)
    }

    fun updateMyStatus(newStatus: UnitStatus) {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        val profile = (operatorProfileState.value as? UiState.Success)?.data ?: return
        val myUnit = ((unitsState.value as? UiState.Success)?.data ?: emptyList())
            .firstOrNull { it.userId == currentUserId }
        val loc = _myLocation.value
        val lat = loc?.latitude ?: myUnit?.latitude ?: op.centerLat
        val lng = loc?.longitude ?: myUnit?.longitude ?: op.centerLng
        val config = op.toTacticalCodesConfig()
        val statusCode = config.codeFor(newStatus)
        val statusLabel = config.labelFor(newStatus)

        viewModelScope.launch {
            val res = repository.upsertMyUnitTelemetry(
                operationId = op.id,
                memberUids = op.memberUids,
                callsign = myUnit?.callsign ?: profile.callsign.ifBlank { "UNIT-1" },
                squadName = myUnit?.squadName ?: op.squadNames.firstOrNull() ?: "Alpha Squad",
                role = RoleFormatter.displayName(myUnit?.role ?: profile.role),
                status = newStatus,
                latitude = lat,
                longitude = lng,
                accuracyMeters = loc?.accuracyMeters ?: myUnit?.accuracyMeters ?: 10.0,
                headingDegrees = loc?.bearingDegrees ?: myUnit?.headingDegrees ?: 0.0,
                speedMps = loc?.speedMps ?: myUnit?.speedMps ?: 0.0,
                batteryPercent = loc?.batteryPercent ?: myUnit?.batteryPercent?.toInt() ?: 100,
                assignedZoneId = myUnit?.assignedZoneId,
            )
            res.onSuccess {
                // Broadcast status update using customized 10-code and label when comms enabled
                if (op.rightsFor(currentUserId).canSendComms) {
                    repository.sendCommsMessage(
                        operationId = op.id,
                        memberUids = op.memberUids,
                        senderCallsign = myUnit?.callsign ?: profile.callsign,
                        senderSquad = myUnit?.squadName ?: op.squadNames.firstOrNull() ?: "Alpha Squad",
                        targetChannel = "ALL HANDS",
                        messageType = if (newStatus == UnitStatus.ALERT) MessageType.ALERT else MessageType.STATUS_UPDATE,
                        body = "$statusCode — Status changed to $statusLabel",
                        latitude = lat,
                        longitude = lng,
                    )
                }
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to update status")
            }
        }
    }

    fun triggerEmergencyAlert(
        customBannerLabel: String? = null,
        customBroadcastBody: String? = null,
    ) {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        val myRights = op.rightsFor(currentUserId)
        if (!myRights.canTriggerAlerts) {
            _snackMessages.tryEmit("Emergency alert access restricted by Commander")
            return
        }
        val profile = (operatorProfileState.value as? UiState.Success)?.data
        val myUnit = ((unitsState.value as? UiState.Success)?.data ?: emptyList())
            .firstOrNull { it.userId == currentUserId }
        val config = op.toTacticalCodesConfig()
        val bannerLabel = customBannerLabel?.trim()?.takeIf { it.isNotEmpty() } ?: config.alertBannerTitle
        val dispatchText = customBroadcastBody?.trim()?.takeIf { it.isNotEmpty() } ?: config.alertBroadcastBody

        viewModelScope.launch {
            repository.toggleOperationAlert(op.id, activeAlert = true, activeAlertLabel = bannerLabel).onSuccess {
                if (myRights.canSendComms) {
                    val loc = _myLocation.value
                    repository.sendCommsMessage(
                        operationId = op.id,
                        memberUids = op.memberUids,
                        senderCallsign = myUnit?.callsign ?: profile?.callsign ?: "UNIT",
                        senderSquad = myUnit?.squadName ?: op.squadNames.firstOrNull() ?: "Alpha Squad",
                        targetChannel = "ALL HANDS",
                        messageType = MessageType.ALERT,
                        body = dispatchText,
                        latitude = loc?.latitude,
                        longitude = loc?.longitude,
                    )
                }
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to activate alert")
            }
        }
    }

    fun standDownEmergencyAlert() {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        val myRights = op.rightsFor(currentUserId)
        if (!myRights.canTriggerAlerts) {
            _snackMessages.tryEmit("Emergency alert access restricted by Commander")
            return
        }
        val profile = (operatorProfileState.value as? UiState.Success)?.data
        val myUnit = ((unitsState.value as? UiState.Success)?.data ?: emptyList())
            .firstOrNull { it.userId == currentUserId }
        val config = op.toTacticalCodesConfig()

        viewModelScope.launch {
            repository.toggleOperationAlert(op.id, activeAlert = false, activeAlertLabel = null).onSuccess {
                if (myRights.canSendComms) {
                    val loc = _myLocation.value
                    repository.sendCommsMessage(
                        operationId = op.id,
                        memberUids = op.memberUids,
                        senderCallsign = myUnit?.callsign ?: profile?.callsign ?: "UNIT",
                        senderSquad = myUnit?.squadName ?: op.squadNames.firstOrNull() ?: "Alpha Squad",
                        targetChannel = "ALL HANDS",
                        messageType = MessageType.ALERT,
                        body = config.alertStandDownBody,
                        latitude = loc?.latitude,
                        longitude = loc?.longitude,
                    )
                }
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to stand down alert")
            }
        }
    }

    fun saveTacticalCodesConfig(config: TacticalCodesConfig) {
        val profile = (operatorProfileState.value as? UiState.Success)?.data
        val activeOp = (activeOperationState.value as? UiState.Success)?.data
        val callsign = profile?.callsign?.ifBlank { null } ?: "UNIT-1"
        val role = profile?.roleDisplayName ?: "Field Operator"
        val customRoles = profile?.resolvedRolePresets ?: DEFAULT_ROLE_NAMES
        val canEditSharedCodes = activeOp != null &&
            (activeOp.commanderUid == currentUserId || activeOp.rightsFor(currentUserId).canEditCodes)

        viewModelScope.launch {
            _isBusy.value = true
            val profileRes = repository.saveProfileTacticalCodes(
                callsign = callsign,
                displayName = defaultDisplayName,
                role = role,
                customRoles = customRoles,
                config = config,
            )
            val opRes = if (canEditSharedCodes) {
                repository.updateOperationTacticalCodes(activeOp.id, config)
            } else null
            _isBusy.value = false

            when {
                opRes != null && opRes.isSuccess ->
                    _snackMessages.tryEmit("10-Codes & Alerts updated for operation")
                opRes != null && opRes.isFailure ->
                    _snackMessages.tryEmit(opRes.exceptionOrNull()?.message ?: "Failed to update operation codes")
                profileRes.isSuccess ->
                    _snackMessages.tryEmit(
                        if (activeOp != null) "Personal 10-Codes saved (Operation code editing restricted)"
                        else "10-Codes & Alerts saved to your profile"
                    )
                else ->
                    _snackMessages.tryEmit(profileRes.exceptionOrNull()?.message ?: "Failed to save 10-Codes & Alerts")
            }
        }
    }

    fun updateMemberRights(targetUid: String, rights: MemberRights, label: String = "member") {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        if (op.commanderUid != currentUserId) {
            _snackMessages.tryEmit("Only the Commander can change member rights")
            return
        }
        viewModelScope.launch {
            repository.updateMemberRights(op.id, targetUid, rights).onSuccess {
                _snackMessages.tryEmit("Updated access for $label (${rights.accessTierLabel()})")
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to update member rights")
            }
        }
    }

    fun removeMemberFromOperation(targetUid: String, label: String = "member") {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        if (op.commanderUid != currentUserId) {
            _snackMessages.tryEmit("Only the Commander can remove members")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.removeMemberFromOperation(op.id, targetUid)
            _isBusy.value = false
            res.onSuccess {
                _snackMessages.tryEmit("Removed $label from operation")
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to remove member")
            }
        }
    }

    fun addSquad(squadName: String) {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        if (!op.rightsFor(currentUserId).canManageTeams) {
            _snackMessages.tryEmit("Team management restricted by Commander")
            return
        }
        val clean = squadName.trim().take(32)
        if (clean.length < 2) {
            _snackMessages.tryEmit("Team name must be at least 2 characters")
            return
        }
        if (op.squadNames.size >= 12) {
            _snackMessages.tryEmit("Maximum of 12 teams reached for this operation")
            return
        }
        if (op.squadNames.any { it.equals(clean, ignoreCase = true) }) {
            _snackMessages.tryEmit("Team '$clean' already exists")
            return
        }
        viewModelScope.launch {
            repository.addSquadToOperation(op.id, clean).onSuccess {
                _snackMessages.tryEmit("Added team: $clean")
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to add team")
            }
        }
    }

    fun assignUnit(targetUid: String, squadName: String, role: String, zoneId: String?) {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        if (targetUid != currentUserId && !op.rightsFor(currentUserId).canManageTeams) {
            _snackMessages.tryEmit("Reassigning other units is restricted by Commander")
            return
        }
        val profile = (operatorProfileState.value as? UiState.Success)?.data
        viewModelScope.launch {
            repository.assignUnitDetails(
                operationId = op.id,
                targetUid = targetUid,
                squadName = squadName,
                role = role,
                assignedZoneId = zoneId,
            ).onSuccess {
                if (targetUid == currentUserId && profile != null) {
                    repository.upsertOperatorProfile(
                        callsign = profile.callsign.ifBlank { "UNIT-1" },
                        displayName = defaultDisplayName,
                        role = role,
                        customRoles = profile.resolvedRolePresets,
                    )
                }
                _snackMessages.tryEmit("Updated unit assignment")
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to assign unit")
            }
        }
    }

    // --- ZONE DRAWING & ASSIGNMENT ---

    fun startZoneDrawing(shapeType: ZoneShapeType) {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        if (!op.rightsFor(currentUserId).canManageZones) {
            _snackMessages.tryEmit("Zone creation restricted by Commander")
            return
        }
        _selectedTab.value = FieldTab.LIVE_MAP
        _zoneDraft.value = ZoneDraftState(
            isDrawing = true,
            shapeType = shapeType,
            radiusMeters = 250.0,
        )
    }

    fun startEditingZonePath(zone: PatrolZone) {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        val myRights = op.rightsFor(currentUserId)
        val canEditGeometry = myRights.canManageZones &&
            (zone.createdByUid == currentUserId || op.commanderUid == currentUserId)
        if (!canEditGeometry) {
            _snackMessages.tryEmit("Only the creator or Commander can edit this path")
            return
        }
        val pts = zone.polygonLats.zip(zone.polygonLngs).map { (lat, lng) -> GeoCoordinate(lat, lng) }
        _selectedTab.value = FieldTab.LIVE_MAP
        _focusedCoordinate.value = GeoCoordinate(zone.centerLat, zone.centerLng)
        _zoneDraft.value = ZoneDraftState(
            isDrawing = true,
            editingZoneId = zone.id,
            editingZoneName = zone.name,
            shapeType = zone.parsedShapeType,
            centerPoint = GeoCoordinate(zone.centerLat, zone.centerLng),
            radiusMeters = zone.radiusMeters,
            polygonPoints = pts,
            showConfirmDialog = false,
        )
    }

    fun cancelZoneDrawing() {
        _zoneDraft.value = ZoneDraftState()
    }

    fun onMapTappedForZone(lat: Double, lng: Double) {
        val draft = _zoneDraft.value
        if (!draft.isDrawing) return
        if (draft.shapeType == ZoneShapeType.CIRCLE) {
            val pt = GeoCoordinate(lat, lng)
            _zoneDraft.value = if (draft.editingZoneId != null) {
                draft.copy(centerPoint = pt, showConfirmDialog = false)
            } else {
                draft.copy(centerPoint = pt, showConfirmDialog = true)
            }
        } else {
            if (draft.polygonPoints.size >= 24) {
                _snackMessages.tryEmit("Maximum of 24 waypoints reached")
                return
            }
            val updated = (draft.polygonPoints + GeoCoordinate(lat, lng)).take(24)
            _zoneDraft.value = draft.copy(
                polygonPoints = updated,
                centerPoint = computeShapeCenter(draft.shapeType, updated),
            )
        }
    }

    fun moveDraftPoint(index: Int, lat: Double, lng: Double) {
        val draft = _zoneDraft.value
        if (!draft.isDrawing) return
        if (draft.shapeType == ZoneShapeType.CIRCLE) {
            _zoneDraft.value = draft.copy(centerPoint = GeoCoordinate(lat, lng))
            return
        }
        if (index !in draft.polygonPoints.indices) return
        val updated = draft.polygonPoints.toMutableList().apply {
            this[index] = GeoCoordinate(lat.coerceIn(-90.0, 90.0), lng.coerceIn(-180.0, 180.0))
        }
        _zoneDraft.value = draft.copy(
            polygonPoints = updated,
            centerPoint = computeShapeCenter(draft.shapeType, updated),
        )
    }

    fun insertDraftPoint(insertAtIndex: Int, lat: Double, lng: Double) {
        val draft = _zoneDraft.value
        if (!draft.isDrawing || draft.shapeType == ZoneShapeType.CIRCLE) return
        if (draft.polygonPoints.size >= 24) {
            _snackMessages.tryEmit("Maximum of 24 waypoints reached")
            return
        }
        val safeIndex = insertAtIndex.coerceIn(0, draft.polygonPoints.size)
        val updated = draft.polygonPoints.toMutableList().apply {
            add(safeIndex, GeoCoordinate(lat.coerceIn(-90.0, 90.0), lng.coerceIn(-180.0, 180.0)))
        }
        _zoneDraft.value = draft.copy(
            polygonPoints = updated,
            centerPoint = computeShapeCenter(draft.shapeType, updated),
        )
    }

    fun undoLastPolygonPoint() {
        val draft = _zoneDraft.value
        if (draft.polygonPoints.isNotEmpty()) {
            val trimmed = draft.polygonPoints.dropLast(1)
            _zoneDraft.value = draft.copy(
                polygonPoints = trimmed,
                centerPoint = computeShapeCenter(draft.shapeType, trimmed),
            )
        }
    }

    fun updateDraftRadius(radiusMeters: Double) {
        _zoneDraft.value = _zoneDraft.value.copy(radiusMeters = radiusMeters.coerceIn(50.0, 5000.0))
    }

    fun saveEditedZonePath() {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        val draft = _zoneDraft.value
        val zoneId = draft.editingZoneId ?: return
        val myRights = op.rightsFor(currentUserId)
        if (!myRights.canManageZones) {
            _zoneDraft.value = ZoneDraftState()
            _snackMessages.tryEmit("Zone editing restricted by Commander")
            return
        }
        val polyLats = if (draft.shapeType != ZoneShapeType.CIRCLE) {
            draft.polygonPoints.map { it.latitude }
        } else emptyList()
        val polyLngs = if (draft.shapeType != ZoneShapeType.CIRCLE) {
            draft.polygonPoints.map { it.longitude }
        } else emptyList()

        if (draft.shapeType == ZoneShapeType.POLYGON && polyLats.size < 3) {
            _snackMessages.tryEmit("Perimeter needs at least 3 corners")
            return
        }
        if (draft.shapeType == ZoneShapeType.ROUTE && polyLats.size < 2) {
            _snackMessages.tryEmit("Route needs at least 2 waypoints")
            return
        }
        val center = computeShapeCenter(draft.shapeType, draft.polygonPoints)
            ?: draft.centerPoint
            ?: GeoCoordinate(op.centerLat, op.centerLng)

        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updatePatrolZoneGeometry(
                operationId = op.id,
                zoneId = zoneId,
                shapeType = draft.shapeType,
                centerLat = center.latitude,
                centerLng = center.longitude,
                radiusMeters = if (draft.shapeType == ZoneShapeType.ROUTE) 100.0 else draft.radiusMeters,
                polygonLats = polyLats,
                polygonLngs = polyLngs,
            )
            _isBusy.value = false
            res.onSuccess {
                val label = draft.editingZoneName ?: "Patrol path"
                _zoneDraft.value = ZoneDraftState()
                _snackMessages.tryEmit("Updated path for '$label'")
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to update patrol path")
            }
        }
    }

    private fun computeShapeCenter(
        shapeType: ZoneShapeType,
        points: List<GeoCoordinate>,
    ): GeoCoordinate? {
        if (points.isEmpty()) return null
        val lats = points.map { it.latitude }
        val lngs = points.map { it.longitude }
        return when (shapeType) {
            ZoneShapeType.ROUTE -> GeoMath.polylineMidpoint(lats, lngs)
            ZoneShapeType.POLYGON -> GeoMath.polygonCentroid(lats, lngs)
            ZoneShapeType.CIRCLE -> points.firstOrNull()
        }
    }

    fun openZoneConfirmDialog() {
        val draft = _zoneDraft.value
        if (draft.shapeType == ZoneShapeType.CIRCLE && draft.centerPoint == null) {
            val loc = _myLocation.value
            val op = (activeOperationState.value as? UiState.Success)?.data
            val fallback = GeoCoordinate(
                loc?.latitude ?: op?.centerLat ?: 37.7749,
                loc?.longitude ?: op?.centerLng ?: -122.4194,
            )
            _zoneDraft.value = draft.copy(centerPoint = fallback, showConfirmDialog = true)
        } else {
            _zoneDraft.value = draft.copy(showConfirmDialog = true)
        }
    }

    fun dismissZoneConfirmDialog() {
        _zoneDraft.value = _zoneDraft.value.copy(showConfirmDialog = false)
    }

    fun commitPatrolZone(
        name: String,
        assignedTeam: String,
        priority: ZonePriority,
        colorHex: String,
        instructions: String,
        radiusOverrideMeters: Double? = null,
    ) {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        val myRights = op.rightsFor(currentUserId)
        if (!myRights.canManageZones) {
            _zoneDraft.value = ZoneDraftState()
            _snackMessages.tryEmit("Zone creation restricted by Commander")
            return
        }
        val draft = _zoneDraft.value
        val loc = _myLocation.value
        val polyLats = if (draft.shapeType != ZoneShapeType.CIRCLE) {
            draft.polygonPoints.map { it.latitude }
        } else emptyList()
        val polyLngs = if (draft.shapeType != ZoneShapeType.CIRCLE) {
            draft.polygonPoints.map { it.longitude }
        } else emptyList()

        if (draft.shapeType == ZoneShapeType.POLYGON && polyLats.size < 3) {
            _snackMessages.tryEmit("Tap at least 3 corners to form a polygon perimeter")
            return
        }
        if (draft.shapeType == ZoneShapeType.ROUTE && polyLats.size < 2) {
            _snackMessages.tryEmit("Tap at least 2 waypoints to form a patrol route")
            return
        }

        val center = when (draft.shapeType) {
            ZoneShapeType.ROUTE -> GeoMath.polylineMidpoint(polyLats, polyLngs)
            ZoneShapeType.POLYGON -> GeoMath.polygonCentroid(polyLats, polyLngs)
            ZoneShapeType.CIRCLE -> draft.centerPoint
        } ?: GeoCoordinate(
            loc?.latitude ?: op.centerLat,
            loc?.longitude ?: op.centerLng,
        )

        val resolvedShape = when (draft.shapeType) {
            ZoneShapeType.ROUTE -> ZoneShapeType.ROUTE
            ZoneShapeType.POLYGON -> ZoneShapeType.POLYGON
            ZoneShapeType.CIRCLE -> ZoneShapeType.CIRCLE
        }
        val isRoute = resolvedShape == ZoneShapeType.ROUTE

        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createPatrolZone(
                operationId = op.id,
                memberUids = op.memberUids,
                name = name,
                assignedTeam = assignedTeam,
                priority = priority,
                shapeType = resolvedShape,
                centerLat = center.latitude,
                centerLng = center.longitude,
                radiusMeters = if (isRoute) 100.0 else (radiusOverrideMeters ?: draft.radiusMeters),
                polygonLats = polyLats,
                polygonLngs = polyLngs,
                colorHex = colorHex,
                instructions = instructions,
            )
            _isBusy.value = false
            res.onSuccess {
                _zoneDraft.value = ZoneDraftState()
                val kind = if (isRoute) "Patrol route" else "Patrol zone"
                _snackMessages.tryEmit("$kind '$name' assigned to $assignedTeam")
                if (myRights.canSendComms) {
                    val profile = (operatorProfileState.value as? UiState.Success)?.data
                    val myUnit = ((unitsState.value as? UiState.Success)?.data ?: emptyList())
                        .firstOrNull { it.userId == currentUserId }
                    val detail = if (isRoute) {
                        val lengthStr = GeoMath.formatDistance(GeoMath.polylineLengthMeters(polyLats, polyLngs))
                        "$kind '$name' (${priority.displayName}, $lengthStr) assigned to $assignedTeam."
                    } else {
                        "$kind '$name' (${priority.displayName}) assigned to $assignedTeam."
                    }
                    repository.sendCommsMessage(
                        operationId = op.id,
                        memberUids = op.memberUids,
                        senderCallsign = myUnit?.callsign ?: profile?.callsign ?: "CMD",
                        senderSquad = myUnit?.squadName ?: op.squadNames.firstOrNull() ?: "Alpha Squad",
                        targetChannel = assignedTeam,
                        messageType = MessageType.STATUS_UPDATE,
                        body = detail,
                        latitude = center.latitude,
                        longitude = center.longitude,
                    )
                }
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to create patrol zone")
            }
        }
    }

    fun updateZoneAssignment(zoneId: String, assignedTeam: String, zoneStatus: ZoneStatus) {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        if (!op.rightsFor(currentUserId).canManageZones) {
            _snackMessages.tryEmit("Zone editing restricted by Commander")
            return
        }
        viewModelScope.launch {
            repository.updatePatrolZoneAssignment(op.id, zoneId, assignedTeam, zoneStatus)
                .onSuccess {
                    _snackMessages.tryEmit("Updated sector assignment")
                }
                .onFailure {
                    _snackMessages.tryEmit(it.message ?: "Failed to update zone")
                }
        }
    }

    fun deleteZone(zoneId: String) {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        if (!op.rightsFor(currentUserId).canManageZones) {
            _snackMessages.tryEmit("Zone deletion restricted by Commander")
            return
        }
        viewModelScope.launch {
            repository.deletePatrolZone(op.id, zoneId).onSuccess {
                _snackMessages.tryEmit("Patrol zone removed")
            }.onFailure {
                _snackMessages.tryEmit(it.message ?: "Only creator or commander can delete this zone")
            }
        }
    }

    // --- COMMS ---

    fun sendComms(
        body: String,
        targetChannel: String,
        messageType: MessageType,
        attachGps: Boolean,
    ) {
        val op = (activeOperationState.value as? UiState.Success)?.data ?: return
        if (!op.rightsFor(currentUserId).canSendComms) {
            _snackMessages.tryEmit("Radio comms restricted by Commander")
            return
        }
        val profile = (operatorProfileState.value as? UiState.Success)?.data ?: return
        val myUnit = ((unitsState.value as? UiState.Success)?.data ?: emptyList())
            .firstOrNull { it.userId == currentUserId }
        val loc = if (attachGps) _myLocation.value else null

        viewModelScope.launch {
            repository.sendCommsMessage(
                operationId = op.id,
                memberUids = op.memberUids,
                senderCallsign = myUnit?.callsign ?: profile.callsign.ifBlank { "UNIT" },
                senderSquad = myUnit?.squadName ?: op.squadNames.firstOrNull() ?: "Alpha Squad",
                targetChannel = targetChannel,
                messageType = messageType,
                body = body,
                latitude = loc?.latitude,
                longitude = loc?.longitude,
            ).onFailure {
                _snackMessages.tryEmit(it.message ?: "Failed to transmit message")
            }
        }
    }

    private data class Quadruple<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
    )
}
