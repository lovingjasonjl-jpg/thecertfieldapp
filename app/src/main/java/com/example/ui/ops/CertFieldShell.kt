package com.example.ui.ops

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.data.model.Operation
import com.example.data.model.UiState
import com.example.data.model.UnitStatus
import com.example.location.FieldLocationTracker
import com.example.service.ActiveAppTracker
import com.example.service.ActiveOperationService
import com.example.ui.auth.signOut
import com.example.ui.comms.CommsScreen
import com.example.ui.map.LiveMapScreen
import com.example.ui.map.statusColor
import com.example.ui.teams.TeamsScreen
import com.example.ui.theme.MonoReadoutSmall
import com.example.ui.theme.StatusAlert
import com.example.ui.zones.PatrolZonesScreen
import kotlinx.coroutines.flow.catch

@Composable
fun CertFieldShell(
    viewModel: FieldOpsViewModel,
    defaultDisplayName: String,
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = LocalLifecycleOwner.current.lifecycleScope
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val locationTracker = remember(context) { FieldLocationTracker(context) }

    val profileState by viewModel.operatorProfileState.collectAsStateWithLifecycle()
    val operationsState by viewModel.operationsState.collectAsStateWithLifecycle()
    val activeOpState by viewModel.activeOperationState.collectAsStateWithLifecycle()
    val unitsState by viewModel.unitsState.collectAsStateWithLifecycle()
    val zonesState by viewModel.zonesState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val myLocation by viewModel.myLocation.collectAsStateWithLifecycle()
    val isLocationSharing by viewModel.isLocationSharingEnabled.collectAsStateWithLifecycle()
    val isBackgroundOpsEnabled by viewModel.isBackgroundOpsEnabled.collectAsStateWithLifecycle()
    val selectedSquadFilter by viewModel.selectedSquadFilter.collectAsStateWithLifecycle()
    val selectedCommsChannel by viewModel.selectedCommsChannel.collectAsStateWithLifecycle()
    val mapStyleMode by viewModel.mapStyleMode.collectAsStateWithLifecycle()
    val focusedCoordinate by viewModel.focusedCoordinate.collectAsStateWithLifecycle()
    val zoneDraft by viewModel.zoneDraft.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snackMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppStarted by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            val started = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            isAppStarted = started
            ActiveAppTracker.setForeground(started)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        ActiveAppTracker.setForeground(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        ActiveAppTracker.stopRequestedFromNotification.collect {
            viewModel.toggleBackgroundOps(false)
        }
    }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasNotificationPermission by remember {
        mutableStateOf(ActiveOperationService.hasNotificationPermission(context))
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    // Request foreground location permission once on active session entry if not granted
    LaunchedEffect(Unit) {
        if (!hasLocationPermission) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                )
            )
        }
    }

    // Collect live GPS updates whenever foreground permission is granted
    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            locationTracker.observeLocationUpdates(4000L)
                .catch { /* Ignore transient location provider errors */ }
                .collect { reading ->
                    viewModel.onNewGpsReading(reading)
                }
        }
    }

    val activeOp = (activeOpState as? UiState.Success)?.data
    val profile = (profileState as? UiState.Success)?.data
    val operations = (operationsState as? UiState.Success)?.data ?: emptyList()
    var codesEditorTab by remember { mutableStateOf<CodesAndAlertsTab?>(null) }
    var showMemberPermissions by remember { mutableStateOf(false) }

    LaunchedEffect(activeOp?.id) {
        showMemberPermissions = false
        codesEditorTab = null
    }

    // Prompt once for POST_NOTIFICATIONS when inside an active operation on Android 13+
    var promptedNotificationsForSession by remember { mutableStateOf(false) }
    LaunchedEffect(activeOp?.id, hasLocationPermission, hasNotificationPermission) {
        if (activeOp != null &&
            hasLocationPermission &&
            !hasNotificationPermission &&
            !promptedNotificationsForSession &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            promptedNotificationsForSession = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Manage ActiveOperationService strictly while participating in an active operation
    LaunchedEffect(
        activeOp?.id,
        activeOp?.name,
        activeOp?.joinCode,
        hasLocationPermission,
        isLocationSharing,
        isBackgroundOpsEnabled,
        isAppStarted,
    ) {
        val op = activeOp
        if (op != null && isBackgroundOpsEnabled && hasLocationPermission) {
            if (isAppStarted) {
                ActiveOperationService.startOrUpdate(
                    context = context,
                    operationId = op.id,
                    operationName = op.name,
                    joinCode = op.joinCode,
                    isSharingGps = isLocationSharing,
                )
            }
        } else {
            ActiveOperationService.stop(context)
        }
    }

    when {
        profileState is UiState.Loading || (profile?.activeOperationId != null && activeOpState is UiState.Loading) -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator()
                    Text("Syncing CERT Field Network...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        showMemberPermissions && activeOp != null && activeOp.commanderUid == viewModel.currentUserId -> {
            val units = (unitsState as? UiState.Success)?.data ?: emptyList()
            MemberPermissionsScreen(
                operation = activeOp,
                units = units,
                isBusy = isBusy,
                onUpdateRights = viewModel::updateMemberRights,
                onRemoveMember = viewModel::removeMemberFromOperation,
                onBack = { showMemberPermissions = false },
            )
        }
        codesEditorTab != null -> {
            val activeOpSnapshot = activeOp
            val canEditSharedCodes = activeOpSnapshot != null &&
                (activeOpSnapshot.commanderUid == viewModel.currentUserId ||
                    activeOpSnapshot.rightsFor(viewModel.currentUserId).canEditCodes)
            val initialConfig = if (activeOpSnapshot != null && canEditSharedCodes) {
                activeOpSnapshot.toTacticalCodesConfig()
            } else {
                profile?.toTacticalCodesConfig() ?: activeOpSnapshot?.toTacticalCodesConfig() ?: com.example.data.model.TacticalCodesConfig()
            }
            val scopeText = when {
                activeOpSnapshot != null && canEditSharedCodes -> "Shared across ${activeOpSnapshot.name}"
                activeOpSnapshot != null -> "Personal profile codes (Operation editing restricted)"
                else -> "Personal operator defaults"
            }
            CodesAndAlertsScreen(
                initialConfig = initialConfig,
                initialTab = codesEditorTab ?: CodesAndAlertsTab.STATUS_CODES,
                scopeSubtitle = scopeText,
                isBusy = isBusy,
                onSave = { updatedConfig ->
                    viewModel.saveTacticalCodesConfig(updatedConfig)
                },
                onBack = { codesEditorTab = null },
            )
        }
        activeOp == null -> {
            OperationSetupScreen(
                currentUserId = viewModel.currentUserId,
                profile = profile,
                operations = operations,
                isBusy = isBusy,
                defaultDisplayName = defaultDisplayName,
                snackbarHostState = snackbarHostState,
                onSaveIdentity = { callsign, role ->
                    viewModel.saveOperatorProfile(callsign, role)
                },
                onSaveCustomRoles = { callsign, activeRole, customRoles ->
                    viewModel.saveCustomRoles(callsign, activeRole, customRoles)
                },
                onCreateOperation = { name, callsign, role, squadsRaw ->
                    viewModel.createOperation(name, callsign, role, squadsRaw)
                },
                onJoinOperation = { code, callsign, role ->
                    viewModel.joinOperationByCode(code, callsign, role)
                },
                onSelectOperation = { opId ->
                    viewModel.selectExistingOperation(opId)
                },
                onDeleteOperation = { opId ->
                    viewModel.deleteOperation(opId)
                },
                onLeaveOperation = { opId ->
                    viewModel.leaveOperation(opId)
                },
                onOpenCodesAndAlerts = {
                    codesEditorTab = CodesAndAlertsTab.STATUS_CODES
                },
                onSignOut = {
                    ActiveOperationService.stop(context)
                    signOut(credentialManager, scope, onSignedOut)
                },
            )
        }
        else -> {
            val units = (unitsState as? UiState.Success)?.data ?: emptyList()
            val zones = (zonesState as? UiState.Success)?.data ?: emptyList()
            val messages = (messagesState as? UiState.Success)?.data ?: emptyList()
            val myUnit = units.firstOrNull { it.userId == viewModel.currentUserId }
            val myStatus = myUnit?.parsedStatus ?: UnitStatus.PATROLLING

            ActiveOperationScaffold(
                operation = activeOp,
                currentUserId = viewModel.currentUserId,
                selectedTab = selectedTab,
                myStatus = myStatus,
                unitsCount = units.size,
                zonesCount = zones.size,
                isBackgroundOpsEnabled = isBackgroundOpsEnabled,
                hasLocationPermission = hasLocationPermission,
                hasNotificationPermission = hasNotificationPermission,
                snackbarHostState = snackbarHostState,
                onSelectTab = viewModel::selectTab,
                onUpdateMyStatus = viewModel::updateMyStatus,
                onTriggerAlert = viewModel::triggerEmergencyAlert,
                onStandDownAlert = viewModel::standDownEmergencyAlert,
                onToggleBackgroundOps = viewModel::toggleBackgroundOps,
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onOpenCodesAndAlerts = { tab -> codesEditorTab = tab },
                onOpenMemberRights = { showMemberPermissions = true },
                onSwitchOperation = viewModel::switchToOperationHub,
                onLeaveOperation = viewModel::leaveCurrentOperation,
                onDeleteOperation = viewModel::deleteCurrentOperation,
                onSignOut = {
                    ActiveOperationService.stop(context)
                    signOut(credentialManager, scope, onSignedOut)
                },
            ) {
                when (selectedTab) {
                    FieldTab.LIVE_MAP -> LiveMapScreen(
                        operation = activeOp,
                        currentUserId = viewModel.currentUserId,
                        units = units,
                        zones = zones,
                        myLocation = myLocation,
                        hasLocationPermission = hasLocationPermission,
                        isLocationSharing = isLocationSharing,
                        selectedSquadFilter = selectedSquadFilter,
                        mapStyleMode = mapStyleMode,
                        focusedCoordinate = focusedCoordinate,
                        zoneDraft = zoneDraft,
                        onRequestLocationPermission = {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                )
                            )
                        },
                        onToggleLocationSharing = viewModel::toggleLocationSharing,
                        onSelectSquadFilter = viewModel::setSquadFilter,
                        onSelectMapStyleMode = viewModel::setMapStyleMode,
                        onClearFocusedCoordinate = viewModel::clearFocusedCoordinate,
                        onStartZoneDrawing = viewModel::startZoneDrawing,
                        onCancelZoneDrawing = viewModel::cancelZoneDrawing,
                        onMapTappedForZone = viewModel::onMapTappedForZone,
                        onUndoPolygonPoint = viewModel::undoLastPolygonPoint,
                        onUpdateDraftRadius = viewModel::updateDraftRadius,
                        onOpenZoneConfirm = viewModel::openZoneConfirmDialog,
                        onDismissZoneConfirm = viewModel::dismissZoneConfirmDialog,
                        onCommitPatrolZone = viewModel::commitPatrolZone,
                        onUpdateZoneAssignment = viewModel::updateZoneAssignment,
                        onDeleteZone = viewModel::deleteZone,
                        onUpdateMyStatus = viewModel::updateMyStatus,
                        onStartEditingZonePath = viewModel::startEditingZonePath,
                        onMoveDraftPoint = viewModel::moveDraftPoint,
                        onInsertDraftPoint = viewModel::insertDraftPoint,
                        onSaveEditedZonePath = viewModel::saveEditedZonePath,
                    )

                    FieldTab.ZONES -> PatrolZonesScreen(
                        operation = activeOp,
                        currentUserId = viewModel.currentUserId,
                        zones = zones,
                        myLocation = myLocation,
                        onPlotZoneOnMap = viewModel::startZoneDrawing,
                        onFocusZoneOnMap = viewModel::focusMapOn,
                        onUpdateZoneAssignment = viewModel::updateZoneAssignment,
                        onDeleteZone = viewModel::deleteZone,
                        onEditZonePath = viewModel::startEditingZonePath,
                    )

                    FieldTab.TEAMS -> TeamsScreen(
                        operation = activeOp,
                        currentUserId = viewModel.currentUserId,
                        units = units,
                        zones = zones,
                        myLocation = myLocation,
                        onAddSquad = viewModel::addSquad,
                        onUpdateRoleNames = viewModel::updateOperationRoleNames,
                        onAssignUnit = viewModel::assignUnit,
                        onOpenMemberRights = { showMemberPermissions = true },
                        onLocateUnitOnMap = viewModel::focusMapOn,
                    )

                    FieldTab.COMMS -> CommsScreen(
                        operation = activeOp,
                        currentUserId = viewModel.currentUserId,
                        messages = messages,
                        selectedChannel = selectedCommsChannel,
                        onSelectChannel = viewModel::setCommsChannel,
                        onSendMessage = viewModel::sendComms,
                        onCustomizeCodes = { codesEditorTab = CodesAndAlertsTab.RADIO_CODES },
                        onViewPinOnMap = viewModel::focusMapOn,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveOperationScaffold(
    operation: Operation,
    currentUserId: String,
    selectedTab: FieldTab,
    myStatus: UnitStatus,
    unitsCount: Int,
    zonesCount: Int,
    isBackgroundOpsEnabled: Boolean,
    hasLocationPermission: Boolean,
    hasNotificationPermission: Boolean,
    snackbarHostState: SnackbarHostState,
    onSelectTab: (FieldTab) -> Unit,
    onUpdateMyStatus: (UnitStatus) -> Unit,
    onTriggerAlert: (label: String?, body: String?) -> Unit,
    onStandDownAlert: () -> Unit,
    onToggleBackgroundOps: (Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenCodesAndAlerts: (CodesAndAlertsTab) -> Unit,
    onOpenMemberRights: () -> Unit,
    onSwitchOperation: () -> Unit,
    onLeaveOperation: () -> Unit,
    onDeleteOperation: () -> Unit,
    onSignOut: () -> Unit,
    content: @Composable () -> Unit,
) {
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAlertDispatchDialog by remember { mutableStateOf(false) }
    val tacticalConfig = remember(operation) { operation.toTacticalCodesConfig() }
    val myRights = remember(operation, currentUserId) { operation.rightsFor(currentUserId) }
    val isCommander = operation.commanderUid == currentUserId

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Command Top Bar
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = operation.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                    )
                                    val bgSuffix = if (isBackgroundOpsEnabled && hasLocationPermission) " · BG LIVE" else ""
                                    Text(
                                        text = "CODE ${operation.joinCode} · $unitsCount UNITS · $zonesCount ZONES$bgSuffix",
                                        style = MonoReadoutSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { showAlertDispatchDialog = true },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("toggle_alert_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Campaign,
                                            contentDescription = "Emergency response alerts",
                                            tint = if (operation.activeAlert) StatusAlert else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    Box {
                                        IconButton(
                                            onClick = { showOverflowMenu = true },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("operation_menu_button"),
                                        ) {
                                            Icon(Icons.Filled.MoreVert, contentDescription = "Operation menu")
                                        }
                                        DropdownMenu(
                                            expanded = showOverflowMenu,
                                            onDismissRequest = { showOverflowMenu = false },
                                        ) {
                                            if (isCommander) {
                                                DropdownMenuItem(
                                                    text = { Text("Member Rights & Access") },
                                                    leadingIcon = {
                                                        Icon(Icons.Filled.AdminPanelSettings, contentDescription = null)
                                                    },
                                                    onClick = {
                                                        showOverflowMenu = false
                                                        onOpenMemberRights()
                                                    },
                                                    modifier = Modifier.testTag("menu_member_rights"),
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        if (isBackgroundOpsEnabled) "Background Tracking & Alerts: ON"
                                                        else "Background Tracking & Alerts: OFF"
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = if (isBackgroundOpsEnabled) {
                                                            Icons.Filled.NotificationsActive
                                                        } else {
                                                            Icons.Filled.NotificationsOff
                                                        },
                                                        contentDescription = null,
                                                    )
                                                },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    val next = !isBackgroundOpsEnabled
                                                    if (next && !hasNotificationPermission) {
                                                        onRequestNotificationPermission()
                                                    }
                                                    onToggleBackgroundOps(next)
                                                },
                                                modifier = Modifier.testTag("menu_background_ops"),
                                            )
                                            DropdownMenuItem(
                                                text = { Text("10-Codes & Alerts") },
                                                leadingIcon = { Icon(Icons.Filled.Tune, contentDescription = null) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    onOpenCodesAndAlerts(CodesAndAlertsTab.STATUS_CODES)
                                                },
                                                modifier = Modifier.testTag("menu_codes_alerts"),
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Switch Operation") },
                                                leadingIcon = { Icon(Icons.Filled.SwapHoriz, contentDescription = null) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    onSwitchOperation()
                                                },
                                            )
                                            if (isCommander) {
                                                DropdownMenuItem(
                                                    text = { Text("Delete Operation") },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Filled.DeleteOutline,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.error,
                                                        )
                                                    },
                                                    onClick = {
                                                        showOverflowMenu = false
                                                        showDeleteConfirm = true
                                                    },
                                                )
                                            } else {
                                                DropdownMenuItem(
                                                    text = { Text("Leave Operation") },
                                                    onClick = {
                                                        showOverflowMenu = false
                                                        onLeaveOperation()
                                                    },
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text("Sign Out") },
                                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    onSignOut()
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            // 1-Tap Operator Status Bar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                listOf(
                                    UnitStatus.PATROLLING,
                                    UnitStatus.RESPONDING,
                                    UnitStatus.HOLDING,
                                    UnitStatus.ALERT,
                                ).forEach { status ->
                                    val color = statusColor(status)
                                    val isSelected = myStatus == status
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { onUpdateMyStatus(status) },
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(color)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = "${tacticalConfig.codeFor(status)} · ${tacticalConfig.labelFor(status)}",
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = color.copy(alpha = 0.2f),
                                            selectedLabelColor = color,
                                        ),
                                        border = if (isSelected) {
                                            BorderStroke(1.dp, color)
                                        } else {
                                            FilterChipDefaults.filterChipBorder(enabled = true, selected = false)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // Active Emergency Response Alert Banner
                    if (operation.activeAlert) {
                        val activeBannerText = operation.activeAlertLabel
                            ?.takeIf { it.isNotBlank() }
                            ?: tacticalConfig.alertBannerTitle
                        Surface(
                            color = StatusAlert,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Campaign,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = activeBannerText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        FieldTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { onSelectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            if (useRail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        Spacer(Modifier.size(12.dp))
                        FieldTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { onSelectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}"),
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        content()
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    content()
                }
            }
        }
    }

    if (showAlertDispatchDialog) {
        AlertDialog(
            onDismissRequest = { showAlertDispatchDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.Campaign, contentDescription = null, tint = StatusAlert)
                    Text(if (operation.activeAlert) "Manage Active Alert" else "Trigger Emergency Alert")
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!myRights.canTriggerAlerts) {
                        Text(
                            text = "Alert activation and stand-down are currently restricted by the Operation Commander.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        if (operation.activeAlert) {
                            Button(
                                onClick = {
                                    showAlertDispatchDialog = false
                                    onStandDownAlert()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("stand_down_alert_button"),
                            ) {
                                Text("Stand Down Active Alert")
                            }
                        }

                        Button(
                            onClick = {
                                showAlertDispatchDialog = false
                                onTriggerAlert(tacticalConfig.alertBannerTitle, tacticalConfig.alertBroadcastBody)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StatusAlert,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("activate_default_alert_button"),
                        ) {
                            Text("Activate Default Alert")
                        }

                        tacticalConfig.alertPresets.forEachIndexed { idx, preset ->
                            Card(
                                onClick = {
                                    showAlertDispatchDialog = false
                                    onTriggerAlert(preset.bannerText(), preset.message)
                                },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, StatusAlert.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("trigger_alert_preset_$idx"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = preset.bannerText(),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = StatusAlert,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = preset.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = {
                        showAlertDispatchDialog = false
                        onOpenCodesAndAlerts(CodesAndAlertsTab.ALERTS)
                    },
                    modifier = Modifier.testTag("alert_dialog_customize_button"),
                ) {
                    Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Adjust Alerts & 10-Codes")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAlertDispatchDialog = false }) {
                    Text("Close")
                }
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Operation?") },
            text = {
                Text(
                    "Permanently delete '${operation.name}' (code ${operation.joinCode}), including all patrol zones, unit telemetry, and comms logs for all members?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteOperation()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

private fun tabIcon(tab: FieldTab, selected: Boolean) = when (tab) {
    FieldTab.LIVE_MAP -> if (selected) Icons.Filled.Map else Icons.Outlined.Map
    FieldTab.ZONES -> if (selected) Icons.Filled.Explore else Icons.Outlined.Explore
    FieldTab.TEAMS -> if (selected) Icons.Filled.Groups else Icons.Outlined.Groups
    FieldTab.COMMS -> if (selected) Icons.Filled.Radio else Icons.Outlined.Radio
}
