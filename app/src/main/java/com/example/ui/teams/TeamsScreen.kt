package com.example.ui.teams

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PersonPinCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.FieldUnit
import com.example.data.model.Operation
import com.example.data.model.PatrolZone
import com.example.data.model.RoleFormatter
import com.example.data.model.TacticalCodesConfig
import com.example.domain.GeoMath
import com.example.location.LiveGpsReading
import com.example.ui.map.statusColor
import com.example.ui.ops.RolePresetsEditorDialog
import com.example.ui.theme.MonoReadoutLarge
import com.example.ui.theme.MonoReadoutSmall

@Composable
fun TeamsScreen(
    operation: Operation,
    currentUserId: String,
    units: List<FieldUnit>,
    zones: List<PatrolZone>,
    myLocation: LiveGpsReading?,
    onAddSquad: (String) -> Unit,
    onUpdateRoleNames: (List<String>) -> Unit,
    onAssignUnit: (targetUid: String, squadName: String, role: String, zoneId: String?) -> Unit,
    onOpenMemberRights: () -> Unit = {},
    onLocateUnitOnMap: (Double, Double) -> Unit,
) {
    val context = LocalContext.current
    val isCommander = operation.commanderUid == currentUserId
    val canManageTeams = isCommander || operation.rightsFor(currentUserId).canManageTeams

    var showAddSquadDialog by remember { mutableStateOf(false) }
    var showManageRolesDialog by remember { mutableStateOf(false) }
    var unitToAssign by remember { mutableStateOf<FieldUnit?>(null) }

    LaunchedEffect(canManageTeams) {
        if (!canManageTeams) {
            showAddSquadDialog = false
            showManageRolesDialog = false
            if (unitToAssign?.userId != currentUserId) {
                unitToAssign = null
            }
        }
    }

    val squadGroups = remember(operation.squadNames, units) {
        val allNames = (operation.squadNames + units.map { it.squadName.ifBlank { "Alpha Squad" } }).distinct()
        allNames.map { squad ->
            squad to units.filter { it.squadName.ifBlank { "Alpha Squad" } == squad }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("teams_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Invite Code & Team Action Banner
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "OPERATION JOIN CODE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = operation.joinCode,
                            style = MonoReadoutLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "${units.size} active unit(s) across ${operation.squadNames.size} team(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        OutlinedButton(
                            onClick = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "Join CERT Field operation '${operation.name}' using code: ${operation.joinCode}",
                                    )
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Operation Code"))
                            },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Invite")
                        }
                        if (isCommander) {
                            OutlinedButton(
                                onClick = onOpenMemberRights,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("manage_member_rights_button"),
                            ) {
                                Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Rights & Access")
                            }
                        }
                        if (canManageTeams) {
                            OutlinedButton(
                                onClick = { showManageRolesDialog = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("manage_roles_button"),
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit Roles")
                            }
                            Button(
                                onClick = { showAddSquadDialog = true },
                                enabled = operation.squadNames.size < 12,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("add_squad_button"),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (operation.squadNames.size >= 12) "Max 12 Teams" else "Add Team")
                            }
                        }
                    }
                }
            }
        }

        items(squadGroups, key = { it.first }) { (squadName, squadUnits) ->
            val squadZones = zones.filter { it.assignedTeam == squadName }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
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
                        Column {
                            Text(squadName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${squadUnits.size} unit(s) • ${squadZones.size} assigned zone(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (squadZones.isNotEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    text = squadZones.joinToString(", ") { it.name },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    if (squadUnits.isEmpty()) {
                        Text(
                            text = "No units currently assigned to $squadName.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val tacticalConfig = operation.toTacticalCodesConfig()
                        squadUnits.forEach { unit ->
                            val unitRightsLabel = when {
                                unit.userId == operation.commanderUid -> "Admin"
                                operation.memberPermissions.containsKey(unit.userId) ->
                                    operation.rightsFor(unit.userId).accessTierLabel()
                                else -> null
                            }
                            UnitRowCard(
                                unit = unit,
                                tacticalConfig = tacticalConfig,
                                isMe = unit.userId == currentUserId,
                                canAssign = canManageTeams || unit.userId == currentUserId,
                                accessBadge = unitRightsLabel,
                                myLocation = myLocation,
                                assignedZoneName = zones.firstOrNull { it.id == unit.assignedZoneId }?.name,
                                onLocate = { onLocateUnitOnMap(unit.latitude, unit.longitude) },
                                onAssign = { unitToAssign = unit },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddSquadDialog) {
        var squadInput by remember { mutableStateOf("") }
        val cleanInput = squadInput.trim()
        val isDuplicate = operation.squadNames.any { it.equals(cleanInput, ignoreCase = true) }
        val atTeamLimit = operation.squadNames.size >= 12
        AlertDialog(
            onDismissRequest = { showAddSquadDialog = false },
            title = { Text("Create New Team / Squad") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = squadInput,
                        onValueChange = { if (it.length <= 32) squadInput = it },
                        label = { Text("Team Name (e.g. K9 Unit, Charlie Squad)") },
                        singleLine = true,
                        isError = isDuplicate || atTeamLimit,
                        supportingText = {
                            when {
                                atTeamLimit -> Text("Maximum of 12 teams reached for this operation.")
                                isDuplicate -> Text("Team '$cleanInput' already exists.")
                                else -> Text("${operation.squadNames.size}/12 teams configured")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_squad_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddSquad(cleanInput)
                        showAddSquadDialog = false
                    },
                    enabled = !atTeamLimit && cleanInput.length >= 2 && !isDuplicate,
                    modifier = Modifier.testTag("confirm_add_squad_button"),
                ) {
                    Text("Add Team")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddSquadDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showManageRolesDialog) {
        RolePresetsEditorDialog(
            initialRoles = operation.resolvedRoleNames,
            title = "Operation Role List",
            subtitle = "Customize or rename the field roles available when assigning units in this operation.",
            onDismiss = { showManageRolesDialog = false },
            onSave = { updatedRoles ->
                showManageRolesDialog = false
                onUpdateRoleNames(updatedRoles)
            },
        )
    }

    val targetUnit = unitToAssign
    if (targetUnit != null) {
        AssignUnitDialog(
            unit = targetUnit,
            squadNames = operation.squadNames,
            roleNames = operation.resolvedRoleNames,
            zones = zones,
            onDismiss = { unitToAssign = null },
            onConfirm = { squad, role, zoneId ->
                onAssignUnit(targetUnit.userId, squad, role, zoneId)
                unitToAssign = null
            },
        )
    }
}

@Composable
private fun UnitRowCard(
    unit: FieldUnit,
    tacticalConfig: TacticalCodesConfig,
    isMe: Boolean,
    canAssign: Boolean,
    accessBadge: String?,
    myLocation: LiveGpsReading?,
    assignedZoneName: String?,
    onLocate: () -> Unit,
    onAssign: () -> Unit,
) {
    val stColor = statusColor(unit.parsedStatus)
    val distanceStr = if (!isMe && myLocation != null) {
        val dist = GeoMath.haversineMeters(
            myLocation.latitude, myLocation.longitude,
            unit.latitude, unit.longitude,
        )
        val brg = GeoMath.bearingDegrees(
            myLocation.latitude, myLocation.longitude,
            unit.latitude, unit.longitude,
        )
        "${GeoMath.formatDistance(dist)} ${GeoMath.cardinalDirection(brg)}"
    } else if (isMe) {
        "You"
    } else {
        GeoMath.formatCoordinates(unit.latitude, unit.longitude)
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(stColor)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = unit.callsign,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = unit.roleBadgeCode,
                                style = MonoReadoutSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        if (!accessBadge.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = accessBadge.uppercase(),
                                    style = MonoReadoutSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = "${unit.roleDisplayName} • ${tacticalConfig.codeFor(unit.parsedStatus)} · ${tacticalConfig.labelFor(unit.parsedStatus)} • $distanceStr",
                        style = MaterialTheme.typography.bodySmall,
                        color = stColor,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.BatteryStd,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${unit.batteryPercent}%",
                                style = MonoReadoutSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!assignedZoneName.isNullOrBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.PersonPinCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                                Text(
                                    text = assignedZoneName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                    }
                }
            }

            Row {
                if (canAssign) {
                    IconButton(
                        onClick = onAssign,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("assign_unit_${unit.userId}"),
                    ) {
                        Icon(
                            Icons.Filled.SwapHoriz,
                            contentDescription = "Edit role, team, or zone",
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
                IconButton(
                    onClick = onLocate,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        Icons.Filled.Map,
                        contentDescription = "Locate unit on map",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssignUnitDialog(
    unit: FieldUnit,
    squadNames: List<String>,
    roleNames: List<String>,
    zones: List<PatrolZone>,
    onDismiss: () -> Unit,
    onConfirm: (squadName: String, role: String, zoneId: String?) -> Unit,
) {
    val safeSquads = remember(squadNames) {
        squadNames.ifEmpty { listOf("Alpha Squad") }
    }
    var selectedSquad by remember(unit.userId, safeSquads) {
        mutableStateOf(
            if (unit.squadName in safeSquads) unit.squadName else safeSquads.first()
        )
    }
    var roleInput by remember(unit.userId) { mutableStateOf(unit.roleDisplayName) }
    var selectedZoneId by remember(unit.userId) { mutableStateOf(unit.assignedZoneId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Assign ${unit.callsign}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Team / Squad", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    safeSquads.forEach { squad ->
                        FilterChip(
                            selected = selectedSquad == squad,
                            onClick = { selectedSquad = squad },
                            label = { Text(squad) },
                        )
                    }
                }

                Text("Field Role", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = roleInput,
                    onValueChange = { if (it.length <= 32) roleInput = it },
                    label = { Text("Custom or preset role name") },
                    singleLine = true,
                    isError = roleInput.trim().length < 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("assign_unit_role_input"),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    roleNames.forEach { preset ->
                        FilterChip(
                            selected = roleInput.trim().equals(preset, ignoreCase = true),
                            onClick = { roleInput = preset },
                            label = { Text("${RoleFormatter.badgeCode(preset)} · $preset") },
                        )
                    }
                }

                if (zones.isNotEmpty()) {
                    Text("Direct Patrol Sector", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = selectedZoneId == null,
                            onClick = { selectedZoneId = null },
                            label = { Text("None") },
                        )
                        zones.forEach { zone ->
                            FilterChip(
                                selected = selectedZoneId == zone.id,
                                onClick = { selectedZoneId = zone.id },
                                label = { Text(zone.name) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedSquad, roleInput.trim(), selectedZoneId) },
                enabled = roleInput.trim().length >= 2,
                modifier = Modifier.testTag("confirm_assign_unit_button"),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
