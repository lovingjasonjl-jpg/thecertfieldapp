package com.example.ui.ops

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.FieldUnit
import com.example.data.model.MemberRights
import com.example.data.model.Operation
import com.example.ui.theme.MonoReadoutLarge
import com.example.ui.theme.MonoReadoutSmall
import com.example.ui.theme.StatusAlert
import com.example.ui.theme.StatusHolding
import com.example.ui.theme.StatusPatrolling

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MemberPermissionsScreen(
    operation: Operation,
    units: List<FieldUnit>,
    isBusy: Boolean,
    onUpdateRights: (targetUid: String, rights: MemberRights, label: String) -> Unit,
    onRemoveMember: (targetUid: String, label: String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val unitsByUid = remember(units) { units.associateBy { it.userId } }
    val otherMemberUids = remember(operation.memberUids, operation.commanderUid) {
        operation.memberUids.filter { it != operation.commanderUid }.distinct()
    }
    var memberToRemove by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(otherMemberUids) {
        val pending = memberToRemove ?: return@LaunchedEffect
        if (pending.first !in otherMemberUids) {
            memberToRemove = null
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Member Rights & Access", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "${operation.name} · ${operation.memberUids.size} Member(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("member_rights_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("member_rights_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                val commanderUnit = unitsByUid[operation.commanderUid]
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = commanderUnit?.callsign ?: "Operation Commander",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Commander / Admin · Full control retained across alerts, teams, zones, and permissions",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "ADMIN",
                                    style = MonoReadoutSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            if (otherMemberUids.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .testTag("member_rights_empty_state"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text = "No Other Team Members Joined Yet",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Share join code ${operation.joinCode} with your operators. Once they join, you can grant Co-Admin access or restrict individual tools here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(
                                    text = operation.joinCode,
                                    style = MonoReadoutLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                items(otherMemberUids, key = { it }) { memberUid ->
                    val unit = unitsByUid[memberUid]
                    val memberLabel = unit?.callsign?.ifBlank { null } ?: "Operator ${memberUid.take(6)}"
                    val rights = operation.rightsFor(memberUid)
                    val tier = rights.accessTierLabel()
                    val tierColor = when (tier) {
                        "Co-Admin" -> MaterialTheme.colorScheme.primary
                        "Restricted" -> StatusAlert
                        "Standard" -> StatusPatrolling
                        else -> StatusHolding
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .testTag("member_rights_card_$memberUid"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, tierColor.copy(alpha = 0.45f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = memberLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = if (unit != null) {
                                            "${unit.roleDisplayName} · ${unit.squadName}"
                                        } else {
                                            "Joined member · Awaiting telemetry ping"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    color = tierColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = tier.uppercase(),
                                        style = MonoReadoutSmall,
                                        color = tierColor,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            Text(
                                text = "Quick Access Presets",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FilterChip(
                                    selected = rights == MemberRights.CO_ADMIN_PRESET,
                                    onClick = {
                                        onUpdateRights(memberUid, MemberRights.CO_ADMIN_PRESET, memberLabel)
                                    },
                                    enabled = !isBusy,
                                    label = { Text("Co-Admin") },
                                    modifier = Modifier.testTag("preset_coadmin_$memberUid"),
                                )
                                FilterChip(
                                    selected = rights == MemberRights.STANDARD_PRESET,
                                    onClick = {
                                        onUpdateRights(memberUid, MemberRights.STANDARD_PRESET, memberLabel)
                                    },
                                    enabled = !isBusy,
                                    label = { Text("Field Operator") },
                                    modifier = Modifier.testTag("preset_standard_$memberUid"),
                                )
                                FilterChip(
                                    selected = rights == MemberRights.RESTRICTED_PRESET,
                                    onClick = {
                                        onUpdateRights(memberUid, MemberRights.RESTRICTED_PRESET, memberLabel)
                                    },
                                    enabled = !isBusy,
                                    label = { Text("Watch Only") },
                                    modifier = Modifier.testTag("preset_restricted_$memberUid"),
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                            PermissionToggleRow(
                                icon = Icons.Filled.Explore,
                                title = "Patrol Zones",
                                subtitle = "Create sectors, mark cleared/active, and reassign teams",
                                checked = rights.canManageZones,
                                enabled = !isBusy,
                                testTag = "switch_zones_$memberUid",
                                onCheckedChange = { checked ->
                                    onUpdateRights(
                                        memberUid,
                                        rights.copy(canManageZones = checked),
                                        memberLabel,
                                    )
                                },
                            )
                            PermissionToggleRow(
                                icon = Icons.Filled.Campaign,
                                title = "Emergency Alerts",
                                subtitle = "Activate or stand down live emergency alert banners",
                                checked = rights.canTriggerAlerts,
                                enabled = !isBusy,
                                testTag = "switch_alerts_$memberUid",
                                onCheckedChange = { checked ->
                                    onUpdateRights(
                                        memberUid,
                                        rights.copy(canTriggerAlerts = checked),
                                        memberLabel,
                                    )
                                },
                            )
                            PermissionToggleRow(
                                icon = Icons.Filled.Radio,
                                title = "Team Comms",
                                subtitle = "Send radio dispatches and 1-tap quick codes",
                                checked = rights.canSendComms,
                                enabled = !isBusy,
                                testTag = "switch_comms_$memberUid",
                                onCheckedChange = { checked ->
                                    onUpdateRights(
                                        memberUid,
                                        rights.copy(canSendComms = checked),
                                        memberLabel,
                                    )
                                },
                            )
                            PermissionToggleRow(
                                icon = Icons.Filled.Tune,
                                title = "Co-Admin: 10-Codes & Alerts",
                                subtitle = "Customize operation-wide 10-codes and alert presets",
                                checked = rights.canEditCodes,
                                enabled = !isBusy,
                                testTag = "switch_codes_$memberUid",
                                onCheckedChange = { checked ->
                                    onUpdateRights(
                                        memberUid,
                                        rights.copy(canEditCodes = checked),
                                        memberLabel,
                                    )
                                },
                            )
                            PermissionToggleRow(
                                icon = Icons.Filled.Groups,
                                title = "Co-Admin: Teams & Roles",
                                subtitle = "Add squads, edit operation roles, and assign other units",
                                checked = rights.canManageTeams,
                                enabled = !isBusy,
                                testTag = "switch_teams_$memberUid",
                                onCheckedChange = { checked ->
                                    onUpdateRights(
                                        memberUid,
                                        rights.copy(canManageTeams = checked),
                                        memberLabel,
                                    )
                                },
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                OutlinedButton(
                                    onClick = { memberToRemove = memberUid to memberLabel },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error,
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("remove_member_button_$memberUid"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PersonRemove,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Remove from Operation")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val pendingRemoval = memberToRemove
    if (pendingRemoval != null) {
        AlertDialog(
            onDismissRequest = { memberToRemove = null },
            title = { Text("Remove ${pendingRemoval.second}?") },
            text = {
                Text(
                    "${pendingRemoval.second} will lose immediate access to '${operation.name}', live unit positions, patrol zones, and comms."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        memberToRemove = null
                        onRemoveMember(pendingRemoval.first, pendingRemoval.second)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_remove_member_button"),
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { memberToRemove = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun PermissionToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag),
        )
    }
}
