package com.example.ui.zones

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Pentagon
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Operation
import com.example.data.model.PatrolZone
import com.example.data.model.ZonePriority
import com.example.data.model.ZoneShapeType
import com.example.data.model.ZoneStatus
import com.example.domain.GeoMath
import com.example.location.LiveGpsReading
import com.example.ui.theme.MonoReadoutSmall
import com.example.ui.theme.StatusAlert
import com.example.ui.theme.StatusHolding
import com.example.ui.theme.StatusPatrolling
import kotlin.math.roundToInt

@Composable
fun PatrolZonesScreen(
    operation: Operation,
    currentUserId: String,
    zones: List<PatrolZone>,
    myLocation: LiveGpsReading?,
    onPlotZoneOnMap: (ZoneShapeType) -> Unit,
    onFocusZoneOnMap: (Double, Double) -> Unit,
    onUpdateZoneAssignment: (zoneId: String, team: String, status: ZoneStatus) -> Unit,
    onDeleteZone: (zoneId: String) -> Unit,
    onEditZonePath: (PatrolZone) -> Unit = {},
) {
    var teamFilter by remember { mutableStateOf<String?>(null) }
    var zoneToReassign by remember { mutableStateOf<PatrolZone?>(null) }
    var showPlotMenu by remember { mutableStateOf(false) }
    val canManageZones = remember(operation, currentUserId) {
        operation.rightsFor(currentUserId).canManageZones
    }

    LaunchedEffect(operation.id, operation.squadNames) {
        if (teamFilter != null && teamFilter !in operation.squadNames) {
            teamFilter = null
        }
    }
    LaunchedEffect(canManageZones, zones) {
        if (!canManageZones) {
            zoneToReassign = null
            showPlotMenu = false
        } else {
            val target = zoneToReassign ?: return@LaunchedEffect
            if (zones.none { it.id == target.id }) {
                zoneToReassign = null
            }
        }
    }

    val filteredZones = remember(zones, teamFilter) {
        if (teamFilter == null) zones else zones.filter { it.assignedTeam == teamFilter }
    }

    val activeCount = zones.count { it.parsedZoneStatus == ZoneStatus.ACTIVE }
    val clearedCount = zones.count { it.parsedZoneStatus == ZoneStatus.CLEARED }
    val criticalCount = zones.count { it.parsedPriority == ZonePriority.CRITICAL && it.parsedZoneStatus == ZoneStatus.ACTIVE }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("zones_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                // Summary Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ZoneStatPill(
                        label = "Active",
                        value = activeCount.toString(),
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    ZoneStatPill(
                        label = "Critical",
                        value = criticalCount.toString(),
                        accent = StatusAlert,
                        modifier = Modifier.weight(1f),
                    )
                    ZoneStatPill(
                        label = "Cleared",
                        value = clearedCount.toString(),
                        accent = StatusPatrolling,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (!canManageZones) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier.testTag("zones_restricted_banner"),
                    ) {
                        Text(
                            text = "Zone editing is restricted by the Commander (view-only access).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            item {
                // Team filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = teamFilter == null,
                        onClick = { teamFilter = null },
                        label = { Text("All Sectors (${zones.size})") },
                    )
                    operation.squadNames.forEach { squad ->
                        val count = zones.count { it.assignedTeam == squad }
                        FilterChip(
                            selected = teamFilter == squad,
                            onClick = { teamFilter = if (teamFilter == squad) null else squad },
                            label = { Text("$squad ($count)") },
                        )
                    }
                }
            }

            if (filteredZones.isEmpty()) {
                item {
                    Card(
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
                                imageVector = Icons.Filled.Explore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text = "No Patrol Zones or Routes Set",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Plot a circular sector, custom polygon perimeter, or point-to-point patrol route on the live map and assign it to any team.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (canManageZones) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { onPlotZoneOnMap(ZoneShapeType.CIRCLE) },
                                        modifier = Modifier.testTag("empty_plot_circle_zone"),
                                    ) {
                                        Text("Plot Sector")
                                    }
                                    OutlinedButton(
                                        onClick = { onPlotZoneOnMap(ZoneShapeType.ROUTE) },
                                        modifier = Modifier.testTag("empty_plot_route_zone"),
                                    ) {
                                        Icon(Icons.Filled.Route, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Plot Route")
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = filteredZones,
                    key = { index, zone -> zone.id.ifBlank { "zone_${zone.name}_$index" } },
                ) { _, zone ->
                    PatrolZoneCard(
                        zone = zone,
                        myLocation = myLocation,
                        canManageZones = canManageZones,
                        canEditOrDelete = canManageZones && (zone.createdByUid == currentUserId || operation.commanderUid == currentUserId),
                        onFocusMap = { onFocusZoneOnMap(zone.centerLat, zone.centerLng) },
                        onReassignClick = { zoneToReassign = zone },
                        onEditPath = { onEditZonePath(zone) },
                        onToggleStatus = {
                            val next = if (zone.parsedZoneStatus == ZoneStatus.CLEARED) {
                                ZoneStatus.ACTIVE
                            } else {
                                ZoneStatus.CLEARED
                            }
                            onUpdateZoneAssignment(zone.id, zone.assignedTeam, next)
                        },
                        onDelete = { onDeleteZone(zone.id) },
                    )
                }
            }
        }

        if (canManageZones) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            ) {
                FloatingActionButton(
                    onClick = { showPlotMenu = true },
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.testTag("zones_tab_add_button"),
                ) {
                    Icon(Icons.Filled.AddLocationAlt, contentDescription = "Plot new patrol zone or route on map")
                }
                DropdownMenu(
                    expanded = showPlotMenu,
                    onDismissRequest = { showPlotMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Radius Patrol Sector") },
                        leadingIcon = { Icon(Icons.Filled.RadioButtonChecked, contentDescription = null) },
                        onClick = {
                            showPlotMenu = false
                            onPlotZoneOnMap(ZoneShapeType.CIRCLE)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Custom Polygon Perimeter") },
                        leadingIcon = { Icon(Icons.Filled.Pentagon, contentDescription = null) },
                        onClick = {
                            showPlotMenu = false
                            onPlotZoneOnMap(ZoneShapeType.POLYGON)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Patrol Route / Path") },
                        leadingIcon = { Icon(Icons.Filled.Route, contentDescription = null) },
                        onClick = {
                            showPlotMenu = false
                            onPlotZoneOnMap(ZoneShapeType.ROUTE)
                        },
                        modifier = Modifier.testTag("zones_tab_plot_route_option"),
                    )
                }
            }
        }
    }

    val reassignTarget = zoneToReassign
    if (reassignTarget != null) {
        ReassignZoneDialog(
            zone = reassignTarget,
            squadNames = operation.squadNames,
            onDismiss = { zoneToReassign = null },
            onConfirm = { newTeam, newStatus ->
                onUpdateZoneAssignment(reassignTarget.id, newTeam, newStatus)
                zoneToReassign = null
            },
        )
    }
}

@Composable
private fun ZoneStatPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PatrolZoneCard(
    zone: PatrolZone,
    myLocation: LiveGpsReading?,
    canManageZones: Boolean,
    canEditOrDelete: Boolean,
    onFocusMap: () -> Unit,
    onReassignClick: () -> Unit,
    onEditPath: () -> Unit,
    onToggleStatus: () -> Unit,
    onDelete: () -> Unit,
) {
    val zoneColor = remember(zone.colorHex) {
        try {
            Color(android.graphics.Color.parseColor(zone.colorHex))
        } catch (_: Exception) {
            Color(0xFF38BDF8)
        }
    }
    val priorityColor = when (zone.parsedPriority) {
        ZonePriority.CRITICAL -> StatusAlert
        ZonePriority.ELEVATED -> StatusHolding
        ZonePriority.ROUTINE -> StatusPatrolling
    }
    val distanceLabel = if (myLocation != null) {
        val meters = GeoMath.haversineMeters(
            myLocation.latitude, myLocation.longitude,
            zone.centerLat, zone.centerLng,
        )
        GeoMath.formatDistance(meters) + " away"
    } else {
        GeoMath.formatCoordinates(zone.centerLat, zone.centerLng)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, zoneColor.copy(alpha = 0.5f)),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(zoneColor)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), CircleShape)
                    )
                    Column {
                        Text(zone.name, style = MaterialTheme.typography.titleMedium)
                        val shapeLabel = when (zone.parsedShapeType) {
                            ZoneShapeType.ROUTE -> {
                                val routeDist = GeoMath.formatDistance(
                                    GeoMath.polylineLengthMeters(zone.polygonLats, zone.polygonLngs)
                                )
                                "Route (${zone.polygonLats.size} pts • $routeDist)"
                            }
                            ZoneShapeType.POLYGON -> "Polygon (${zone.polygonLats.size} pts)"
                            ZoneShapeType.CIRCLE -> "${zone.radiusMeters.roundToInt()} m radius"
                        }
                        Text(
                            text = "$shapeLabel • $distanceLabel",
                            style = MonoReadoutSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Surface(
                    color = priorityColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = zone.parsedPriority.displayName.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = priorityColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // Team assignment + Zone Status pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = "Team: ${zone.assignedTeam}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Surface(
                    color = if (zone.parsedZoneStatus == ZoneStatus.CLEARED) {
                        StatusPatrolling.copy(alpha = 0.15f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = zone.parsedZoneStatus.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (zone.parsedZoneStatus == ZoneStatus.CLEARED) {
                            StatusPatrolling
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            if (!zone.instructions.isNullOrBlank()) {
                Text(
                    text = zone.instructions,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (canManageZones) {
                        OutlinedButton(
                            onClick = onReassignClick,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Assign")
                        }
                        OutlinedButton(
                            onClick = onToggleStatus,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.CheckCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (zone.parsedZoneStatus == ZoneStatus.CLEARED) "Activate" else "Clear")
                        }
                    }
                    if (canEditOrDelete) {
                        OutlinedButton(
                            onClick = onEditPath,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("edit_path_${zone.id}"),
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Edit Path")
                        }
                    }
                }
                IconButton(
                    onClick = onFocusMap,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        Icons.Filled.Map,
                        contentDescription = "Show zone on map",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                if (canEditOrDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Delete zone",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReassignZoneDialog(
    zone: PatrolZone,
    squadNames: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (team: String, status: ZoneStatus) -> Unit,
) {
    var selectedTeam by remember { mutableStateOf(zone.assignedTeam) }
    var selectedStatus by remember { mutableStateOf(zone.parsedZoneStatus) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update ${zone.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Assigned Team", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    squadNames.forEach { squad ->
                        FilterChip(
                            selected = selectedTeam == squad,
                            onClick = { selectedTeam = squad },
                            label = { Text(squad) },
                        )
                    }
                }
                Text("Sector Status", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ZoneStatus.entries.forEach { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = st },
                            label = { Text(st.displayName) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedTeam, selectedStatus) }) {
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
