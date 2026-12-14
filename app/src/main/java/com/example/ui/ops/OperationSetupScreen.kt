package com.example.ui.ops

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DEFAULT_ROLE_NAMES
import com.example.data.model.Operation
import com.example.data.model.OperatorProfile
import com.example.data.model.RoleFormatter
import com.example.ui.theme.MonoReadoutSmall

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OperationSetupScreen(
    currentUserId: String,
    profile: OperatorProfile?,
    operations: List<Operation>,
    isBusy: Boolean,
    defaultDisplayName: String,
    snackbarHostState: SnackbarHostState,
    onSaveIdentity: (callsign: String, role: String) -> Unit,
    onSaveCustomRoles: (callsign: String, activeRole: String, customRoles: List<String>) -> Unit,
    onCreateOperation: (name: String, callsign: String, role: String, squadsRaw: String) -> Unit,
    onJoinOperation: (code: String, callsign: String, role: String) -> Unit,
    onSelectOperation: (operationId: String) -> Unit,
    onDeleteOperation: (operationId: String) -> Unit,
    onLeaveOperation: (operationId: String) -> Unit,
    onOpenCodesAndAlerts: () -> Unit,
    onSignOut: () -> Unit,
) {
    var callsign by remember(profile?.callsign) {
        mutableStateOf(
            profile?.callsign?.ifBlank { null }
                ?: defaultDisplayName.substringBefore(" ").take(10).uppercase().ifBlank { "UNIT-1" }
        )
    }
    val rolePresets = profile?.resolvedRolePresets ?: DEFAULT_ROLE_NAMES
    var roleInput by remember(profile?.role) {
        mutableStateOf(RoleFormatter.displayName(profile?.role))
    }
    var showRoleEditor by remember { mutableStateOf(false) }
    var modeIndex by remember { mutableIntStateOf(0) } // 0 = Create, 1 = Join
    var operationName by remember { mutableStateOf("") }
    var squadsInput by remember { mutableStateOf("Alpha Squad, Bravo Squad, Perimeter Unit") }
    var joinCodeInput by remember { mutableStateOf("") }
    var opPendingRemoval by remember { mutableStateOf<Operation?>(null) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Top Tactical Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_cert_shield_logo_1796737456177),
                        contentDescription = "CERT shield logo",
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                            ),
                        contentScale = ContentScale.Crop,
                    )
                    Column {
                        Text(
                            text = "The CERT Field App",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = defaultDisplayName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenCodesAndAlerts,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("open_codes_alerts_setup_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = "Adjust 10-codes and alerts",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = { showSignOutConfirm = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sign_out_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Sign out",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Hero Tactical Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(128.dp)
                    .clip(RoundedCornerShape(18.dp)),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_tactical_topo_banner_1796705459007),
                    contentDescription = "Operation dispatch backdrop",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xEE0B1320), Color(0x880B1320))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "ACTIVE DEPLOYMENT SETUP",
                        style = MonoReadoutSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Text(
                        text = "Configure your callsign and join or launch a field patrol network.",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                    )
                }
            }

            // Resume or Delete Past Operations if any exist
            if (operations.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Operations (${operations.size})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    operations.forEach { op ->
                        val isCommander = op.commanderUid == currentUserId
                        Card(
                            onClick = { onSelectOperation(op.id) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("resume_op_${op.id}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Groups,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .padding(8.dp)
                                                .size(20.dp),
                                        )
                                    }
                                    Column {
                                        Text(text = op.name, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "Code: ${op.joinCode}  •  ${op.memberUids.size} unit(s)" +
                                                if (isCommander) "  •  CMD" else "",
                                            style = MonoReadoutSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { opPendingRemoval = op },
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag(if (isCommander) "delete_op_${op.id}" else "leave_op_${op.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = if (isCommander) "Delete operation ${op.name}" else "Remove operation ${op.name}",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Filled.ChevronRight,
                                        contentDescription = "Open operation",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Operator Callsign & Role Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Badge,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text("Operator Identity", style = MaterialTheme.typography.titleMedium)
                    }

                    OutlinedTextField(
                        value = callsign,
                        onValueChange = { if (it.length <= 24) callsign = it },
                        label = { Text("Tactical Callsign (e.g. Alpha-1)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("callsign_input"),
                    )

                    OutlinedTextField(
                        value = roleInput,
                        onValueChange = { if (it.length <= 32) roleInput = it },
                        label = { Text("Field Role / Title (e.g. Entry Breacher)") },
                        singleLine = true,
                        isError = roleInput.trim().length < 2,
                        supportingText = {
                            if (roleInput.trim().length < 2) {
                                Text("Enter at least 2 characters")
                            } else {
                                Text("Badge: ${RoleFormatter.badgeCode(roleInput)}")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("role_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Role Presets",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(
                            onClick = { showRoleEditor = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("customize_roles_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Customize List")
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rolePresets.forEach { preset ->
                            FilterChip(
                                selected = roleInput.trim().equals(preset, ignoreCase = true),
                                onClick = { roleInput = preset },
                                label = { Text("${RoleFormatter.badgeCode(preset)} · $preset") },
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { onSaveIdentity(callsign, roleInput) },
                        enabled = !isBusy && callsign.trim().length >= 2 && roleInput.trim().length >= 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("save_identity_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Save Callsign & Role")
                    }
                }
            }

            // Create / Join Switcher
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = modeIndex == 0,
                    onClick = { modeIndex = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.AddCircleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    modifier = Modifier.testTag("tab_create_op"),
                ) {
                    Text("New Operation")
                }
                SegmentedButton(
                    selected = modeIndex == 1,
                    onClick = { modeIndex = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.GroupAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    modifier = Modifier.testTag("tab_join_op"),
                ) {
                    Text("Join by Code")
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (modeIndex == 0) {
                        Text("Launch Patrol Operation", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = operationName,
                            onValueChange = { if (it.length <= 60) operationName = it },
                            label = { Text("Operation Name (e.g. Facility West Perimeter)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("operation_name_input"),
                        )
                        OutlinedTextField(
                            value = squadsInput,
                            onValueChange = { squadsInput = it },
                            label = { Text("Teams / Squads (comma separated)") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("squads_input"),
                        )
                        Button(
                            onClick = {
                                onCreateOperation(operationName, callsign, roleInput, squadsInput)
                            },
                            enabled = !isBusy &&
                                operationName.trim().length >= 3 &&
                                callsign.trim().length >= 2 &&
                                roleInput.trim().length >= 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .height(50.dp)
                                .testTag("create_operation_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text("Launch Operation & Generate Code")
                        }
                    } else {
                        Text("Join Active Operation", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Enter the 6-character operation code from your team commander.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = joinCodeInput,
                            onValueChange = {
                                val filtered = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(6)
                                joinCodeInput = filtered
                            },
                            label = { Text("6-Char Operation Code (e.g. CRT482)") },
                            singleLine = true,
                            textStyle = MonoReadoutSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("join_code_input"),
                        )
                        Button(
                            onClick = {
                                onJoinOperation(joinCodeInput, callsign, roleInput)
                            },
                            enabled = !isBusy &&
                                joinCodeInput.length == 6 &&
                                callsign.trim().length >= 2 &&
                                roleInput.trim().length >= 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .height(50.dp)
                                .testTag("join_operation_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text("Join Field Network")
                        }
                    }
                }
            }
        }
        }
    }

    if (showRoleEditor) {
        RolePresetsEditorDialog(
            initialRoles = rolePresets,
            title = "Customize Role Names",
            subtitle = "Rename existing roles, remove unused ones, or add custom titles for your CERT team.",
            onDismiss = { showRoleEditor = false },
            onSave = { updatedRoles ->
                showRoleEditor = false
                if (updatedRoles.none { it.equals(roleInput.trim(), ignoreCase = true) }) {
                    roleInput = updatedRoles.first()
                }
                onSaveCustomRoles(callsign, roleInput, updatedRoles)
            },
        )
    }

    val removalTarget = opPendingRemoval
    if (removalTarget != null) {
        val isCommander = removalTarget.commanderUid == currentUserId
        AlertDialog(
            onDismissRequest = { opPendingRemoval = null },
            title = {
                Text(if (isCommander) "Delete Operation?" else "Remove Operation?")
            },
            text = {
                Text(
                    if (isCommander) {
                        "Permanently delete '${removalTarget.name}' (code ${removalTarget.joinCode}), including all patrol zones, unit telemetry, and comms logs for all members?"
                    } else {
                        "Remove '${removalTarget.name}' from your operations list and leave this patrol network?"
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        opPendingRemoval = null
                        if (isCommander) {
                            onDeleteOperation(removalTarget.id)
                        } else {
                            onLeaveOperation(removalTarget.id)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_remove_op_button"),
                ) {
                    Text(if (isCommander) "Delete" else "Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { opPendingRemoval = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Sign Out?") },
            text = {
                Text("Sign out of The CERT Field App? You will need to select your Google account again to reconnect.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    },
                    modifier = Modifier.testTag("confirm_sign_out_button"),
                ) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
