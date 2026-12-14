package com.example.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pentagon
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.FieldUnit
import com.example.data.model.Operation
import com.example.data.model.PatrolZone
import com.example.data.model.UnitStatus
import com.example.data.model.ZONE_COLOR_OPTIONS
import com.example.data.model.ZonePriority
import com.example.data.model.ZoneShapeType
import com.example.data.model.ZoneStatus
import com.example.domain.GeoCoordinate
import com.example.domain.GeoMath
import com.example.location.LiveGpsReading
import com.example.ui.ops.MapStyleMode
import com.example.ui.ops.ZoneDraftState
import com.example.ui.theme.MonoReadoutSmall
import com.example.ui.theme.StatusAlert
import com.example.ui.theme.StatusHolding
import com.example.ui.theme.StatusOffDuty
import com.example.ui.theme.StatusPatrolling
import com.example.ui.theme.StatusResponding
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import java.io.File
import kotlin.math.roundToInt

private val EsriWorldImageryTileSource: OnlineTileSourceBase = object : OnlineTileSourceBase(
    "EsriWorldImagery",
    0,
    19,
    256,
    "",
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"),
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val z = MapTileIndex.getZoom(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        return "$baseUrl$z/$y/$x"
    }
}

@Composable
fun LiveMapScreen(
    operation: Operation,
    currentUserId: String,
    units: List<FieldUnit>,
    zones: List<PatrolZone>,
    myLocation: LiveGpsReading?,
    hasLocationPermission: Boolean,
    isLocationSharing: Boolean,
    selectedSquadFilter: String?,
    mapStyleMode: MapStyleMode,
    focusedCoordinate: GeoCoordinate?,
    zoneDraft: ZoneDraftState,
    onRequestLocationPermission: () -> Unit,
    onToggleLocationSharing: (Boolean) -> Unit,
    onSelectSquadFilter: (String?) -> Unit,
    onSelectMapStyleMode: (MapStyleMode) -> Unit,
    onClearFocusedCoordinate: () -> Unit,
    onStartZoneDrawing: (ZoneShapeType) -> Unit,
    onCancelZoneDrawing: () -> Unit,
    onMapTappedForZone: (Double, Double) -> Unit,
    onUndoPolygonPoint: () -> Unit,
    onUpdateDraftRadius: (Double) -> Unit,
    onOpenZoneConfirm: () -> Unit,
    onDismissZoneConfirm: () -> Unit,
    onCommitPatrolZone: (name: String, team: String, priority: ZonePriority, colorHex: String, instructions: String, radiusOverride: Double?) -> Unit,
    onUpdateZoneAssignment: (zoneId: String, team: String, status: ZoneStatus) -> Unit,
    onDeleteZone: (zoneId: String) -> Unit,
    onUpdateMyStatus: (UnitStatus) -> Unit,
    onStartEditingZonePath: (PatrolZone) -> Unit = {},
    onMoveDraftPoint: (Int, Double, Double) -> Unit = { _, _, _ -> },
    onInsertDraftPoint: (Int, Double, Double) -> Unit = { _, _, _ -> },
    onSaveEditedZonePath: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedUnit by remember { mutableStateOf<FieldUnit?>(null) }
    var selectedZone by remember { mutableStateOf<PatrolZone?>(null) }
    var showZoneMenu by remember { mutableStateOf(false) }
    var showLayerMenu by remember { mutableStateOf(false) }
    val canManageZones = remember(operation, currentUserId) {
        operation.rightsFor(currentUserId).canManageZones
    }

    val filteredUnits = remember(units, selectedSquadFilter) {
        if (selectedSquadFilter == null) units
        else units.filter { it.squadName == selectedSquadFilter }
    }
    val filteredZones = remember(zones, selectedSquadFilter) {
        if (selectedSquadFilter == null) zones
        else zones.filter { it.assignedTeam == selectedSquadFilter }
    }

    // Configure OSMDroid purely inside app cacheDir (no storage permissions)
    remember(context) {
        val osmdroidDir = File(context.cacheDir, "osmdroid")
        val tilesDir = File(osmdroidDir, "tiles")
        osmdroidDir.mkdirs()
        tilesDir.mkdirs()
        Configuration.getInstance().apply {
            osmdroidBasePath = osmdroidDir
            osmdroidTileCache = tilesDir
            userAgentValue = context.packageName
        }
        true
    }

    val mapView = remember(context) {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(16.0)
            controller.setCenter(GeoPoint(operation.centerLat, operation.centerLng))
        }
    }

    var hasCenteredOnMyLocation by remember { mutableStateOf(false) }

    LaunchedEffect(operation.id) {
        selectedUnit = null
        selectedZone = null
        hasCenteredOnMyLocation = false
        mapView.controller.setCenter(GeoPoint(operation.centerLat, operation.centerLng))
    }

    LaunchedEffect(canManageZones) {
        if (!canManageZones) {
            showZoneMenu = false
        }
    }

    LaunchedEffect(filteredUnits, filteredZones) {
        selectedUnit = selectedUnit?.let { sel -> filteredUnits.firstOrNull { it.userId == sel.userId } }
        selectedZone = selectedZone?.let { sel -> filteredZones.firstOrNull { it.id == sel.id } }
    }

    BackHandler(enabled = zoneDraft.isDrawing || selectedUnit != null || selectedZone != null) {
        when {
            zoneDraft.isDrawing -> onCancelZoneDrawing()
            selectedUnit != null -> selectedUnit = null
            selectedZone != null -> selectedZone = null
        }
    }

    // Center once on first real GPS fix, or whenever user taps "Focus"
    LaunchedEffect(myLocation?.latitude, myLocation?.longitude) {
        val loc = myLocation ?: return@LaunchedEffect
        if (!hasCenteredOnMyLocation) {
            hasCenteredOnMyLocation = true
            mapView.controller.animateTo(GeoPoint(loc.latitude, loc.longitude), 16.5, 600L)
        }
    }

    LaunchedEffect(focusedCoordinate) {
        val coord = focusedCoordinate ?: return@LaunchedEffect
        mapView.controller.animateTo(GeoPoint(coord.latitude, coord.longitude), 17.0, 600L)
        onClearFocusedCoordinate()
    }

    // Apply selected map layer (Dark Tactical, Light Map, or Satellite Imagery)
    LaunchedEffect(mapStyleMode) {
        val targetTileSource = when (mapStyleMode) {
            MapStyleMode.DARK, MapStyleMode.LIGHT -> TileSourceFactory.MAPNIK
            MapStyleMode.SATELLITE -> EsriWorldImageryTileSource
        }
        mapView.setTileSource(targetTileSource)
        mapView.overlayManager.tilesOverlay.setColorFilter(
            if (mapStyleMode == MapStyleMode.DARK) TilesOverlay.INVERT_COLORS else null
        )
        mapView.invalidate()
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    val latestZoneDraft by rememberUpdatedState(zoneDraft)
    val latestOnMapTapped by rememberUpdatedState(onMapTappedForZone)
    val latestOnMoveDraftPoint by rememberUpdatedState(onMoveDraftPoint)
    val latestOnInsertDraftPoint by rememberUpdatedState(onInsertDraftPoint)

    // Redraw overlays whenever zones, units, or draft change
    LaunchedEffect(filteredZones, filteredUnits, zoneDraft, myLocation, currentUserId) {
        mapView.overlays.clear()

        // 1. Tap listener overlay for interactive zone plotting & clearing selection
        val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                if (p == null) return false
                if (latestZoneDraft.isDrawing) {
                    latestOnMapTapped(p.latitude, p.longitude)
                } else {
                    selectedUnit = null
                    selectedZone = null
                }
                return true
            }

            override fun longPressHelper(p: GeoPoint?): Boolean = false
        })
        mapView.overlays.add(eventsOverlay)

        // 2. Patrol Zones & Routes
        filteredZones.forEach { zone ->
            if (zoneDraft.isDrawing && zone.id == zoneDraft.editingZoneId) {
                return@forEach
            }
            val parsedColor = parseSafeColor(zone.colorHex, AndroidColor.parseColor("#38BDF8"))
            val strokeColor = if (zone.parsedZoneStatus == ZoneStatus.CLEARED) {
                AndroidColor.argb(
                    135,
                    AndroidColor.red(parsedColor),
                    AndroidColor.green(parsedColor),
                    AndroidColor.blue(parsedColor),
                )
            } else {
                parsedColor
            }

            if (zone.parsedShapeType == ZoneShapeType.ROUTE && zone.polygonLats.size >= 2) {
                val points = zone.polygonLats.zip(zone.polygonLngs).map { (lat, lng) -> GeoPoint(lat, lng) }
                val routeLine = Polyline(mapView).apply {
                    setPoints(points)
                    outlinePaint.color = strokeColor
                    outlinePaint.strokeWidth = when (zone.parsedPriority) {
                        ZonePriority.CRITICAL -> 12f
                        ZonePriority.ELEVATED -> 9f
                        ZonePriority.ROUTINE -> 7f
                    }
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.strokeJoin = Paint.Join.ROUND
                    title = zone.name
                    snippet = "Route • ${zone.assignedTeam} • ${zone.parsedZoneStatus.displayName}"
                    setOnClickListener { _, _, _ ->
                        selectedUnit = null
                        selectedZone = zone
                        true
                    }
                }
                mapView.overlays.add(routeLine)

                // Start & End route endpoint pins + intermediate waypoint dots
                points.forEachIndexed { idx, pt ->
                    val endpointLabel = when (idx) {
                        0 -> "S"
                        points.lastIndex -> "E"
                        else -> (idx + 1).toString()
                    }
                    val wpMarker = Marker(mapView).apply {
                        position = pt
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = createRouteWaypointDrawable(
                            context = context,
                            label = endpointLabel,
                            colorInt = parsedColor,
                            isEndpoint = idx == 0 || idx == points.lastIndex,
                        )
                        setOnMarkerClickListener { _, _ ->
                            selectedUnit = null
                            selectedZone = zone
                            true
                        }
                    }
                    mapView.overlays.add(wpMarker)
                }
            } else {
                val points = if (zone.parsedShapeType == ZoneShapeType.POLYGON && zone.polygonLats.size >= 3) {
                    zone.polygonLats.zip(zone.polygonLngs).map { (lat, lng) -> GeoPoint(lat, lng) }
                } else {
                    GeoMath.circlePolygonPoints(zone.centerLat, zone.centerLng, zone.radiusMeters)
                        .map { GeoPoint(it.latitude, it.longitude) }
                }
                val fillAlpha = if (zone.parsedZoneStatus == ZoneStatus.CLEARED) 30 else 65

                val polygon = Polygon(mapView).apply {
                    setPoints(points)
                    fillPaint.color = AndroidColor.argb(
                        fillAlpha,
                        AndroidColor.red(parsedColor),
                        AndroidColor.green(parsedColor),
                        AndroidColor.blue(parsedColor),
                    )
                    outlinePaint.color = strokeColor
                    outlinePaint.strokeWidth = if (zone.parsedPriority == ZonePriority.CRITICAL) 7f else 4f
                    title = zone.name
                    snippet = "Assigned: ${zone.assignedTeam} • ${zone.parsedZoneStatus.displayName}"
                    setOnClickListener { _, _, _ ->
                        selectedUnit = null
                        selectedZone = zone
                        true
                    }
                }
                mapView.overlays.add(polygon)
            }

            // Zone / route badge marker
            val badgePos = if (zone.parsedShapeType == ZoneShapeType.ROUTE && zone.polygonLats.size >= 2) {
                val mid = GeoMath.polylineMidpoint(zone.polygonLats, zone.polygonLngs)
                if (mid != null) GeoPoint(mid.latitude, mid.longitude) else GeoPoint(zone.centerLat, zone.centerLng)
            } else {
                GeoPoint(zone.centerLat, zone.centerLng)
            }
            val zoneBadge = Marker(mapView).apply {
                position = badgePos
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = createZoneLabelDrawable(
                    context = context,
                    title = zone.name,
                    team = zone.assignedTeam,
                    colorInt = parsedColor,
                )
                setOnMarkerClickListener { _, _ ->
                    selectedUnit = null
                    selectedZone = zone
                    true
                }
            }
            mapView.overlays.add(zoneBadge)
        }

        // 3. Draft Zone / Route Preview while drawing or manipulating line
        if (zoneDraft.isDrawing) {
            if (zoneDraft.shapeType == ZoneShapeType.CIRCLE && zoneDraft.centerPoint != null) {
                val circlePts = GeoMath.circlePolygonPoints(
                    zoneDraft.centerPoint.latitude,
                    zoneDraft.centerPoint.longitude,
                    zoneDraft.radiusMeters,
                ).map { GeoPoint(it.latitude, it.longitude) }
                val preview = Polygon(mapView).apply {
                    setPoints(circlePts)
                    fillPaint.color = AndroidColor.argb(65, 245, 158, 11)
                    outlinePaint.color = AndroidColor.parseColor("#F59E0B")
                    outlinePaint.strokeWidth = 5f
                }
                mapView.overlays.add(preview)

                val centerPin = Marker(mapView).apply {
                    position = GeoPoint(zoneDraft.centerPoint.latitude, zoneDraft.centerPoint.longitude)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = createVertexDrawable(context, 1)
                    isDraggable = true
                    setOnMarkerDragListener(object : Marker.OnMarkerDragListener {
                        override fun onMarkerDragStart(marker: Marker) {}
                        override fun onMarkerDrag(marker: Marker) {
                            val updatedPts = GeoMath.circlePolygonPoints(
                                marker.position.latitude,
                                marker.position.longitude,
                                latestZoneDraft.radiusMeters,
                            ).map { GeoPoint(it.latitude, it.longitude) }
                            preview.setPoints(updatedPts)
                            mapView.invalidate()
                        }

                        override fun onMarkerDragEnd(marker: Marker) {
                            latestOnMoveDraftPoint(0, marker.position.latitude, marker.position.longitude)
                        }
                    })
                }
                mapView.overlays.add(centerPin)
            } else if (zoneDraft.shapeType == ZoneShapeType.POLYGON && zoneDraft.polygonPoints.isNotEmpty()) {
                val workingPoints = zoneDraft.polygonPoints.map { GeoPoint(it.latitude, it.longitude) }.toMutableList()
                val poly = if (workingPoints.size >= 3) {
                    Polygon(mapView).apply {
                        setPoints(workingPoints)
                        fillPaint.color = AndroidColor.argb(65, 245, 158, 11)
                        outlinePaint.color = AndroidColor.parseColor("#F59E0B")
                        outlinePaint.strokeWidth = 5f
                    }.also { mapView.overlays.add(it) }
                } else {
                    null
                }

                // Tap '+' handles on segments to insert bend/curve points
                if (workingPoints.size in 2..23) {
                    val segmentCount = if (workingPoints.size >= 3) workingPoints.size else workingPoints.lastIndex
                    for (i in 0 until segmentCount) {
                        val a = workingPoints[i]
                        val b = workingPoints[(i + 1) % workingPoints.size]
                        val midLat = (a.latitude + b.latitude) / 2.0
                        val midLng = (a.longitude + b.longitude) / 2.0
                        val insertIdx = i + 1
                        val plusHandle = Marker(mapView).apply {
                            position = GeoPoint(midLat, midLng)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            icon = createMidpointPlusDrawable(context, AndroidColor.parseColor("#F59E0B"))
                            setOnMarkerClickListener { _, _ ->
                                latestOnInsertDraftPoint(insertIdx, midLat, midLng)
                                true
                            }
                        }
                        mapView.overlays.add(plusHandle)
                    }
                }

                workingPoints.forEachIndexed { idx, pt ->
                    val pin = Marker(mapView).apply {
                        position = pt
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = createVertexDrawable(context, idx + 1)
                        isDraggable = true
                        setOnMarkerDragListener(object : Marker.OnMarkerDragListener {
                            override fun onMarkerDragStart(marker: Marker) {}
                            override fun onMarkerDrag(marker: Marker) {
                                if (idx in workingPoints.indices) {
                                    workingPoints[idx] = GeoPoint(marker.position.latitude, marker.position.longitude)
                                    poly?.setPoints(workingPoints)
                                    mapView.invalidate()
                                }
                            }

                            override fun onMarkerDragEnd(marker: Marker) {
                                latestOnMoveDraftPoint(idx, marker.position.latitude, marker.position.longitude)
                            }
                        })
                    }
                    mapView.overlays.add(pin)
                }
            } else if (zoneDraft.shapeType == ZoneShapeType.ROUTE && zoneDraft.polygonPoints.isNotEmpty()) {
                val workingPoints = zoneDraft.polygonPoints.map { GeoPoint(it.latitude, it.longitude) }.toMutableList()
                val routePreview = if (workingPoints.size >= 2) {
                    Polyline(mapView).apply {
                        setPoints(workingPoints)
                        outlinePaint.color = AndroidColor.parseColor("#38BDF8")
                        outlinePaint.strokeWidth = 9f
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                        outlinePaint.strokeJoin = Paint.Join.ROUND
                    }.also { mapView.overlays.add(it) }
                } else {
                    null
                }

                // Tap '+' handles along route segments to insert road curve waypoints
                if (workingPoints.size in 2..23) {
                    for (i in 0 until workingPoints.lastIndex) {
                        val a = workingPoints[i]
                        val b = workingPoints[i + 1]
                        val midLat = (a.latitude + b.latitude) / 2.0
                        val midLng = (a.longitude + b.longitude) / 2.0
                        val insertIdx = i + 1
                        val plusHandle = Marker(mapView).apply {
                            position = GeoPoint(midLat, midLng)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            icon = createMidpointPlusDrawable(context, AndroidColor.parseColor("#38BDF8"))
                            setOnMarkerClickListener { _, _ ->
                                latestOnInsertDraftPoint(insertIdx, midLat, midLng)
                                true
                            }
                        }
                        mapView.overlays.add(plusHandle)
                    }
                }

                workingPoints.forEachIndexed { idx, pt ->
                    val pin = Marker(mapView).apply {
                        position = pt
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = createVertexDrawable(context, idx + 1, AndroidColor.parseColor("#38BDF8"))
                        isDraggable = true
                        setOnMarkerDragListener(object : Marker.OnMarkerDragListener {
                            override fun onMarkerDragStart(marker: Marker) {}
                            override fun onMarkerDrag(marker: Marker) {
                                if (idx in workingPoints.indices) {
                                    workingPoints[idx] = GeoPoint(marker.position.latitude, marker.position.longitude)
                                    routePreview?.setPoints(workingPoints)
                                    mapView.invalidate()
                                }
                            }

                            override fun onMarkerDragEnd(marker: Marker) {
                                latestOnMoveDraftPoint(idx, marker.position.latitude, marker.position.longitude)
                            }
                        })
                    }
                    mapView.overlays.add(pin)
                }
            }
        }

        // 4. Live Field Unit Markers
        filteredUnits.forEach { unit ->
            val isMe = unit.userId == currentUserId
            val lat = if (isMe && myLocation != null) myLocation.latitude else unit.latitude
            val lng = if (isMe && myLocation != null) myLocation.longitude else unit.longitude
            val statusColorInt = when (unit.parsedStatus) {
                UnitStatus.PATROLLING -> AndroidColor.parseColor("#10B981")
                UnitStatus.RESPONDING -> AndroidColor.parseColor("#38BDF8")
                UnitStatus.HOLDING -> AndroidColor.parseColor("#F59E0B")
                UnitStatus.ALERT -> AndroidColor.parseColor("#EF4444")
                UnitStatus.OFF_DUTY -> AndroidColor.parseColor("#64748B")
            }

            val marker = Marker(mapView).apply {
                position = GeoPoint(lat, lng)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = createUnitMarkerDrawable(
                    context = context,
                    callsign = unit.callsign.ifBlank { "UNIT" },
                    isMe = isMe,
                    statusColorInt = statusColorInt,
                )
                setOnMarkerClickListener { _, _ ->
                    selectedZone = null
                    selectedUnit = unit
                    true
                }
            }
            mapView.overlays.add(marker)
        }

        mapView.invalidate()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier
                .fillMaxSize()
                .testTag("tactical_map_view"),
        )

        // TOP HUD: Squad filter bar + live GPS status pill
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // GPS & Unit Telemetry Strip
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                tonalElevation = 4.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        !hasLocationPermission -> MaterialTheme.colorScheme.error
                                        isLocationSharing && myLocation != null -> StatusPatrolling
                                        else -> StatusHolding
                                    }
                                )
                        )
                        Column {
                            Text(
                                text = when {
                                    !hasLocationPermission -> "GPS Permission Required"
                                    myLocation != null -> GeoMath.formatCoordinates(myLocation.latitude, myLocation.longitude)
                                    else -> "Acquiring GPS lock..."
                                },
                                style = MonoReadoutSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "${filteredUnits.size} unit(s) • ${filteredZones.size} zone(s) • ${mapStyleMode.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (!hasLocationPermission) {
                        Button(
                            onClick = onRequestLocationPermission,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text("Enable GPS", style = MaterialTheme.typography.labelMedium)
                        }
                    } else {
                        IconButton(
                            onClick = { onToggleLocationSharing(!isLocationSharing) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = if (isLocationSharing) Icons.Filled.GpsFixed else Icons.Filled.GpsOff,
                                contentDescription = if (isLocationSharing) "Pause GPS sharing" else "Resume GPS sharing",
                                tint = if (isLocationSharing) StatusPatrolling else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Squad Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedSquadFilter == null,
                    onClick = { onSelectSquadFilter(null) },
                    label = { Text("All Teams") },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    ),
                )
                operation.squadNames.forEach { squad ->
                    FilterChip(
                        selected = selectedSquadFilter == squad,
                        onClick = {
                            onSelectSquadFilter(if (selectedSquadFilter == squad) null else squad)
                        },
                        label = { Text(squad) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        ),
                    )
                }
            }
        }

        // BOTTOM-RIGHT MAP CONTROLS (Map Layers + Center on Me + Create Zone)
        if (!zoneDraft.isDrawing) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 14.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Box {
                    SmallFloatingActionButton(
                        onClick = { showLayerMenu = true },
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("map_style_button"),
                    ) {
                        Icon(
                            imageVector = when (mapStyleMode) {
                                MapStyleMode.DARK -> Icons.Filled.DarkMode
                                MapStyleMode.LIGHT -> Icons.Filled.LightMode
                                MapStyleMode.SATELLITE -> Icons.Filled.SatelliteAlt
                            },
                            contentDescription = "Change map view (${mapStyleMode.label})",
                        )
                    }
                    DropdownMenu(
                        expanded = showLayerMenu,
                        onDismissRequest = { showLayerMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Dark Tactical") },
                            leadingIcon = { Icon(Icons.Filled.DarkMode, contentDescription = null) },
                            trailingIcon = {
                                if (mapStyleMode == MapStyleMode.DARK) {
                                    Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                                }
                            },
                            onClick = {
                                showLayerMenu = false
                                onSelectMapStyleMode(MapStyleMode.DARK)
                            },
                            modifier = Modifier.testTag("map_style_dark"),
                        )
                        DropdownMenuItem(
                            text = { Text("Light Map") },
                            leadingIcon = { Icon(Icons.Filled.LightMode, contentDescription = null) },
                            trailingIcon = {
                                if (mapStyleMode == MapStyleMode.LIGHT) {
                                    Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                                }
                            },
                            onClick = {
                                showLayerMenu = false
                                onSelectMapStyleMode(MapStyleMode.LIGHT)
                            },
                            modifier = Modifier.testTag("map_style_light"),
                        )
                        DropdownMenuItem(
                            text = { Text("Satellite View") },
                            leadingIcon = { Icon(Icons.Filled.SatelliteAlt, contentDescription = null) },
                            trailingIcon = {
                                if (mapStyleMode == MapStyleMode.SATELLITE) {
                                    Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                                }
                            },
                            onClick = {
                                showLayerMenu = false
                                onSelectMapStyleMode(MapStyleMode.SATELLITE)
                            },
                            modifier = Modifier.testTag("map_style_satellite"),
                        )
                    }
                }

                SmallFloatingActionButton(
                    onClick = {
                        val loc = myLocation
                        if (loc != null) {
                            mapView.controller.animateTo(GeoPoint(loc.latitude, loc.longitude), 17.0, 500L)
                        } else {
                            mapView.controller.animateTo(GeoPoint(operation.centerLat, operation.centerLng), 16.0, 500L)
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("center_map_button"),
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = "Center on my GPS position")
                }

                if (canManageZones) {
                    Box {
                        FloatingActionButton(
                            onClick = { showZoneMenu = true },
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                            modifier = Modifier.testTag("create_zone_fab"),
                        ) {
                            Icon(Icons.Filled.AddLocationAlt, contentDescription = "Set Patrol Zone")
                        }
                        DropdownMenu(
                            expanded = showZoneMenu,
                            onDismissRequest = { showZoneMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Radius Patrol Sector") },
                                leadingIcon = { Icon(Icons.Filled.RadioButtonChecked, contentDescription = null) },
                                onClick = {
                                    showZoneMenu = false
                                    onStartZoneDrawing(ZoneShapeType.CIRCLE)
                                },
                                modifier = Modifier.testTag("start_circle_drawing_option"),
                            )
                            DropdownMenuItem(
                                text = { Text("Custom Polygon Perimeter") },
                                leadingIcon = { Icon(Icons.Filled.Pentagon, contentDescription = null) },
                                onClick = {
                                    showZoneMenu = false
                                    onStartZoneDrawing(ZoneShapeType.POLYGON)
                                },
                                modifier = Modifier.testTag("start_polygon_drawing_option"),
                            )
                            DropdownMenuItem(
                                text = { Text("Patrol Route / Path") },
                                leadingIcon = { Icon(Icons.Filled.Route, contentDescription = null) },
                                onClick = {
                                    showZoneMenu = false
                                    onStartZoneDrawing(ZoneShapeType.ROUTE)
                                },
                                modifier = Modifier.testTag("start_route_drawing_option"),
                            )
                        }
                    }
                }
            }
        }

        // DRAWING OVERLAY TOOLBAR
        if (zoneDraft.isDrawing) {
            val isRoute = zoneDraft.shapeType == ZoneShapeType.ROUTE
            val canConfirmShape = when (zoneDraft.shapeType) {
                ZoneShapeType.CIRCLE -> true
                ZoneShapeType.POLYGON -> zoneDraft.polygonPoints.size >= 3
                ZoneShapeType.ROUTE -> zoneDraft.polygonPoints.size >= 2
            }
            Card(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val isEditingExisting = zoneDraft.editingZoneId != null
                            Text(
                                text = if (isEditingExisting) {
                                    "Editing: ${zoneDraft.editingZoneName ?: "Path"}"
                                } else {
                                    when (zoneDraft.shapeType) {
                                        ZoneShapeType.CIRCLE -> "Tap map to set sector center"
                                        ZoneShapeType.POLYGON -> "Tap map corners (${zoneDraft.polygonPoints.size}/24 pts, min 3)"
                                        ZoneShapeType.ROUTE -> "Tap route waypoints (${zoneDraft.polygonPoints.size}/24 pts, min 2)"
                                    }
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Text(
                                text = when (zoneDraft.shapeType) {
                                    ZoneShapeType.CIRCLE -> "Drag pin or tap map to adjust sector position"
                                    ZoneShapeType.POLYGON -> "Drag numbered pins or tap + on edge to bend (${zoneDraft.polygonPoints.size}/24 pts)"
                                    ZoneShapeType.ROUTE -> "Drag numbered pins or tap + on line to fit road curves (${zoneDraft.polygonPoints.size}/24 pts)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (isRoute && zoneDraft.polygonPoints.size >= 2) {
                                val dist = GeoMath.polylineLengthMeters(
                                    zoneDraft.polygonPoints.map { it.latitude },
                                    zoneDraft.polygonPoints.map { it.longitude },
                                )
                                Text(
                                    text = "Route length: ${GeoMath.formatDistance(dist)}",
                                    style = MonoReadoutSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        IconButton(
                            onClick = onCancelZoneDrawing,
                            modifier = Modifier.testTag("cancel_zone_drawing_button"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancel zone drawing")
                        }
                    }

                    if (zoneDraft.shapeType == ZoneShapeType.CIRCLE) {
                        Text(
                            text = "Radius: ${zoneDraft.radiusMeters.roundToInt()} m",
                            style = MonoReadoutSmall,
                        )
                        Slider(
                            value = zoneDraft.radiusMeters.toFloat(),
                            onValueChange = { onUpdateDraftRadius(it.toDouble()) },
                            valueRange = 50f..2000f,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (zoneDraft.shapeType != ZoneShapeType.CIRCLE) {
                            OutlinedButton(
                                onClick = onUndoPolygonPoint,
                                enabled = zoneDraft.polygonPoints.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("undo_zone_point_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Undo")
                            }
                        }
                        val isEditingExisting = zoneDraft.editingZoneId != null
                        Button(
                            onClick = {
                                if (isEditingExisting) onSaveEditedZonePath() else onOpenZoneConfirm()
                            },
                            enabled = canConfirmShape,
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("confirm_zone_shape_button"),
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when {
                                    isEditingExisting && isRoute -> "Save Route"
                                    isEditingExisting -> "Save Shape"
                                    isRoute -> "Assign Route"
                                    else -> "Assign Sector"
                                }
                            )
                        }
                    }
                }
            }
        }

        // SELECTED UNIT INSPECTOR CARD
        val inspectedUnit = selectedUnit
        if (inspectedUnit != null && !zoneDraft.isDrawing) {
            val isMe = inspectedUnit.userId == currentUserId
            val distanceText = if (!isMe && myLocation != null) {
                val dist = GeoMath.haversineMeters(
                    myLocation.latitude, myLocation.longitude,
                    inspectedUnit.latitude, inspectedUnit.longitude,
                )
                val brg = GeoMath.bearingDegrees(
                    myLocation.latitude, myLocation.longitude,
                    inspectedUnit.latitude, inspectedUnit.longitude,
                )
                "${GeoMath.formatDistance(dist)} ${GeoMath.cardinalDirection(brg)}"
            } else if (isMe) {
                "Your live unit"
            } else {
                "Active GPS"
            }

            Card(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 84.dp, bottom = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "${inspectedUnit.callsign} • ${inspectedUnit.squadName}",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "${inspectedUnit.roleDisplayName} • $distanceText • Bat ${inspectedUnit.batteryPercent}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { selectedUnit = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close inspector")
                        }
                    }
                    val tacticalConfig = remember(operation) { operation.toTacticalCodesConfig() }
                    Surface(
                        color = statusColor(inspectedUnit.parsedStatus).copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = "${tacticalConfig.codeFor(inspectedUnit.parsedStatus)} — ${tacticalConfig.labelFor(inspectedUnit.parsedStatus)}",
                            style = MonoReadoutSmall,
                            color = statusColor(inspectedUnit.parsedStatus),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        // SELECTED ZONE / ROUTE INSPECTOR CARD
        val inspectedZone = selectedZone
        if (inspectedZone != null && !zoneDraft.isDrawing) {
            val isRoute = inspectedZone.parsedShapeType == ZoneShapeType.ROUTE
            val detailSummary = if (isRoute && inspectedZone.polygonLats.size >= 2) {
                val lenStr = GeoMath.formatDistance(
                    GeoMath.polylineLengthMeters(inspectedZone.polygonLats, inspectedZone.polygonLngs)
                )
                "Route (${inspectedZone.polygonLats.size} pts • $lenStr) • ${inspectedZone.assignedTeam} • ${inspectedZone.parsedPriority.displayName}"
            } else {
                "Assigned: ${inspectedZone.assignedTeam} • ${inspectedZone.parsedPriority.displayName}"
            }
            Card(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 84.dp, bottom = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(inspectedZone.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = detailSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        IconButton(onClick = { selectedZone = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close inspector")
                        }
                    }
                    if (!inspectedZone.instructions.isNullOrBlank()) {
                        Text(
                            text = inspectedZone.instructions,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (canManageZones) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val nextStatus = if (inspectedZone.parsedZoneStatus == ZoneStatus.CLEARED) {
                                ZoneStatus.ACTIVE
                            } else {
                                ZoneStatus.CLEARED
                            }
                            OutlinedButton(
                                onClick = {
                                    onUpdateZoneAssignment(inspectedZone.id, inspectedZone.assignedTeam, nextStatus)
                                    selectedZone = null
                                },
                            ) {
                                Text(if (nextStatus == ZoneStatus.CLEARED) "Mark Cleared" else "Reactivate")
                            }
                            if (inspectedZone.createdByUid == currentUserId || operation.commanderUid == currentUserId) {
                                OutlinedButton(
                                    onClick = {
                                        onStartEditingZonePath(inspectedZone)
                                        selectedZone = null
                                    },
                                    modifier = Modifier.testTag("edit_zone_path_button"),
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Edit Path")
                                }
                                IconButton(
                                    onClick = {
                                        onDeleteZone(inspectedZone.id)
                                        selectedZone = null
                                    },
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = if (isRoute) "Delete route" else "Delete zone",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "View-only sector (Commander restricted zone edits)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    // CONFIRM NEW PATROL ZONE / ROUTE DIALOG
    if (zoneDraft.showConfirmDialog) {
        CreatePatrolZoneDialog(
            squadNames = operation.squadNames,
            initialRadiusMeters = zoneDraft.radiusMeters,
            shapeType = zoneDraft.shapeType,
            onDismiss = onDismissZoneConfirm,
            onConfirm = { name, team, priority, colorHex, instructions, radius ->
                onCommitPatrolZone(name, team, priority, colorHex, instructions, radius)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CreatePatrolZoneDialog(
    squadNames: List<String>,
    initialRadiusMeters: Double,
    shapeType: ZoneShapeType,
    onDismiss: () -> Unit,
    onConfirm: (name: String, team: String, priority: ZonePriority, colorHex: String, instructions: String, radiusMeters: Double) -> Unit,
) {
    val isRoute = shapeType == ZoneShapeType.ROUTE
    var name by remember { mutableStateOf("") }
    var selectedTeam by remember { mutableStateOf(squadNames.firstOrNull() ?: "Alpha Squad") }
    var selectedPriority by remember { mutableStateOf(ZonePriority.ELEVATED) }
    var selectedColor by remember { mutableStateOf(ZONE_COLOR_OPTIONS.first().hex) }
    var instructions by remember { mutableStateOf("") }
    var radius by remember { mutableStateOf(initialRadiusMeters.toFloat()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (isRoute) Icons.Filled.Route else Icons.Filled.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                )
                Text(if (isRoute) "Assign Patrol Route" else "Assign Patrol Area")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 48) name = it },
                    label = {
                        Text(
                            if (isRoute) "Route Name (e.g. Perimeter Rd)"
                            else "Zone / Sector Name (e.g. North Gate)"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("zone_name_input"),
                )

                Text("Assign to Team", style = MaterialTheme.typography.labelMedium)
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

                Text("Priority", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ZonePriority.entries.forEach { prio ->
                        FilterChip(
                            selected = selectedPriority == prio,
                            onClick = { selectedPriority = prio },
                            label = { Text(prio.displayName) },
                        )
                    }
                }

                if (shapeType == ZoneShapeType.CIRCLE) {
                    Text("Sector Radius: ${radius.roundToInt()} m", style = MonoReadoutSmall)
                    Slider(
                        value = radius,
                        onValueChange = { radius = it },
                        valueRange = 50f..2000f,
                    )
                }

                Text(
                    text = if (isRoute) "Route Color (${ZONE_COLOR_OPTIONS.size} options)" else "Sector Color (${ZONE_COLOR_OPTIONS.size} options)",
                    style = MaterialTheme.typography.labelMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ZONE_COLOR_OPTIONS.forEach { option ->
                        val swatchColor = Color(parseSafeColor(option.hex, AndroidColor.parseColor("#38BDF8")))
                        FilterChip(
                            selected = selectedColor == option.hex,
                            onClick = { selectedColor = option.hex },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), CircleShape)
                                )
                            },
                            label = { Text(option.label) },
                            modifier = Modifier.testTag("zone_color_${option.label.lowercase()}"),
                        )
                    }
                }

                OutlinedTextField(
                    value = instructions,
                    onValueChange = { if (it.length <= 300) instructions = it },
                    label = {
                        Text(
                            if (isRoute) "Route Instructions (optional)"
                            else "Patrol Instructions (optional)"
                        )
                    },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(name, selectedTeam, selectedPriority, selectedColor, instructions, radius.toDouble())
                },
                enabled = name.trim().length >= 2,
                modifier = Modifier.testTag("save_patrol_zone_button"),
            ) {
                Text(if (isRoute) "Assign Route" else "Assign Zone")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

fun statusColor(status: UnitStatus): Color = when (status) {
    UnitStatus.PATROLLING -> StatusPatrolling
    UnitStatus.RESPONDING -> StatusResponding
    UnitStatus.HOLDING -> StatusHolding
    UnitStatus.ALERT -> StatusAlert
    UnitStatus.OFF_DUTY -> StatusOffDuty
}

private fun parseSafeColor(hex: String, fallback: Int): Int {
    return try {
        AndroidColor.parseColor(hex)
    } catch (_: Exception) {
        fallback
    }
}

private fun isLightColor(colorInt: Int): Boolean {
    val luminance = (0.299 * AndroidColor.red(colorInt) +
        0.587 * AndroidColor.green(colorInt) +
        0.114 * AndroidColor.blue(colorInt)) / 255.0
    return luminance > 0.58
}

private fun createUnitMarkerDrawable(
    context: Context,
    callsign: String,
    isMe: Boolean,
    statusColorInt: Int,
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textSize = 11f * density
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val textWidth = textPaint.measureText(callsign)
    val pillW = (textWidth + 16f * density).coerceAtLeast(44f * density)
    val circleSize = (22f * density).coerceAtLeast(16f)
    val totalW = pillW.roundToInt().coerceAtLeast(48)
    val totalH = (circleSize + 24f * density).roundToInt().coerceAtLeast(32)

    val bitmap = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = totalW / 2f
    val cy = circleSize / 2f + 2f * density

    // Outer glow for current operator
    if (isMe) {
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.argb(95, 56, 189, 248)
        }
        canvas.drawCircle(cx, cy, circleSize / 2f + 4f * density, haloPaint)
    }

    // White border + status dot
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
    canvas.drawCircle(cx, cy, circleSize / 2f, borderPaint)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = statusColorInt }
    canvas.drawCircle(cx, cy, circleSize / 2f - 2.5f * density, fillPaint)

    // Callsign pill below dot
    val pillTop = circleSize + 4f * density
    val pillRect = RectF(0f, pillTop, totalW.toFloat(), totalH.toFloat())
    val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isMe) AndroidColor.parseColor("#0284C7") else AndroidColor.parseColor("#0F172A")
    }
    canvas.drawRoundRect(pillRect, 6f * density, 6f * density, pillBg)

    val pillBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = statusColorInt
    }
    canvas.drawRoundRect(pillRect, 6f * density, 6f * density, pillBorder)

    val textY = pillTop + (totalH - pillTop) / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(callsign, cx, textY, textPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createZoneLabelDrawable(
    context: Context,
    title: String,
    team: String,
    colorInt: Int,
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val label = "$title · $team"
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textSize = 10.5f * density
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val w = (paint.measureText(label) + 18f * density).roundToInt().coerceAtLeast(64)
    val h = (24f * density).roundToInt().coerceAtLeast(24)
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val rect = RectF(1f, 1f, w - 1f, h - 1f)
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(220, 15, 23, 42)
    }
    canvas.drawRoundRect(rect, 7f * density, 7f * density, bgPaint)

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = colorInt
    }
    canvas.drawRoundRect(rect, 7f * density, 7f * density, strokePaint)

    val textY = h / 2f - (paint.descent() + paint.ascent()) / 2f
    canvas.drawText(label, w / 2f, textY, paint)
    return BitmapDrawable(context.resources, bitmap)
}

private fun createVertexDrawable(
    context: Context,
    number: Int,
    colorInt: Int = AndroidColor.parseColor("#F59E0B"),
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val size = (22f * density).roundToInt().coerceAtLeast(18)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorInt }
    canvas.drawCircle(size / 2f, size / 2f, size / 2f, bg)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isLightColor(colorInt)) AndroidColor.BLACK else AndroidColor.WHITE
        textSize = 11f * density
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val textY = size / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(number.toString(), size / 2f, textY, textPaint)
    return BitmapDrawable(context.resources, bitmap)
}

private fun createRouteWaypointDrawable(
    context: Context,
    label: String,
    colorInt: Int,
    isEndpoint: Boolean,
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val size = ((if (isEndpoint) 22f else 14f) * density).roundToInt().coerceAtLeast(14)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.parseColor("#0F172A") }
    canvas.drawCircle(size / 2f, size / 2f, size / 2f, ring)

    val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorInt }
    canvas.drawCircle(size / 2f, size / 2f, (size / 2f) - 1.5f * density, bg)

    if (isEndpoint) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isLightColor(colorInt)) AndroidColor.BLACK else AndroidColor.WHITE
            textSize = 10f * density
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val textY = size / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, size / 2f, textY, textPaint)
    }
    return BitmapDrawable(context.resources, bitmap)
}

private fun createMidpointPlusDrawable(
    context: Context,
    accentColorInt: Int,
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val size = (18f * density).roundToInt().coerceAtLeast(16)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.parseColor("#0F172A") }
    canvas.drawCircle(size / 2f, size / 2f, size / 2f, bg)

    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = accentColorInt
    }
    canvas.drawCircle(size / 2f, size / 2f, (size / 2f) - 1f * density, border)

    val plusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        strokeWidth = 2f * density
        strokeCap = Paint.Cap.ROUND
    }
    val cx = size / 2f
    val cy = size / 2f
    val arm = 3.8f * density
    canvas.drawLine(cx - arm, cy, cx + arm, cy, plusPaint)
    canvas.drawLine(cx, cy - arm, cx, cy + arm, plusPaint)
    return BitmapDrawable(context.resources, bitmap)
}
