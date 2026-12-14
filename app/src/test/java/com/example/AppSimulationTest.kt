package com.example

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.setContent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.data.model.CommsMessage
import com.example.data.model.FieldUnit
import com.example.data.model.MemberRights
import com.example.data.model.MessageType
import com.example.data.model.Operation
import com.example.data.model.OperatorProfile
import com.example.data.model.PatrolZone
import com.example.data.model.UnitStatus
import com.example.data.model.ZonePriority
import com.example.data.model.ZoneShapeType
import com.example.data.model.ZoneStatus
import com.example.domain.GeoCoordinate
import com.example.domain.GeoMath
import com.example.location.LiveGpsReading
import com.example.service.ActiveAppTracker
import com.example.service.ActiveOperationService
import com.example.ui.comms.CommsScreen
import com.example.ui.map.LiveMapScreen
import com.example.ui.ops.CodesAndAlertsScreen
import com.example.ui.ops.CodesAndAlertsTab
import com.example.ui.ops.MapStyleMode
import com.example.ui.ops.MemberPermissionsScreen
import com.example.ui.ops.OperationSetupScreen
import com.example.ui.ops.ZoneDraftState
import com.example.ui.teams.TeamsScreen
import com.example.ui.theme.CertFieldTheme
import com.example.ui.zones.PatrolZonesScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppSimulationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun buildMultiTeamOperation(
        squads: List<String> = listOf("Alpha Squad", "Bravo Squad", "K9 Unit", "Perimeter Unit"),
    ): Operation = Operation(
        id = "op_sim_1",
        name = "Metro Facility Patrol",
        joinCode = "CRT774",
        commanderUid = "uid_cmd",
        memberUids = listOf("uid_cmd", "uid_coadmin", "uid_k9", "uid_watch", "uid_custom", "uid_custom"), // intentional duplicate to stress test
        memberPermissions = mapOf(
            "uid_coadmin" to MemberRights.CO_ADMIN_PRESET,
            "uid_k9" to MemberRights.STANDARD_PRESET,
            "uid_watch" to MemberRights.RESTRICTED_PRESET,
            "uid_custom" to MemberRights(
                canManageZones = true,
                canTriggerAlerts = false,
                canSendComms = false,
                canEditCodes = false,
                canManageTeams = false,
            ),
        ),
        squadNames = squads,
        roleNames = listOf("Commander", "Team Lead", "K9 Handler", "Entry Breacher", "Tower Watch"),
        statusCodes = mapOf("PATROLLING" to "10-8", "RESPONDING" to "CODE 3", "HOLDING" to "10-6", "ALERT" to "10-33"),
        activeAlert = true,
        activeAlertLabel = "CODE-9 · Perimeter Containment",
        centerLat = 35.4676,
        centerLng = -97.5164,
    )

    private fun buildInjectedUnits(): List<FieldUnit> = listOf(
        FieldUnit(
            id = "uid_cmd",
            userId = "uid_cmd",
            operationId = "op_sim_1",
            callsign = "ALPHA-1",
            squadName = "Alpha Squad",
            role = "Commander",
            status = UnitStatus.PATROLLING.name,
            latitude = 35.4676,
            longitude = -97.5164,
            batteryPercent = 98,
        ),
        FieldUnit(
            id = "uid_coadmin",
            userId = "uid_coadmin",
            operationId = "op_sim_1",
            callsign = "BRAVO-LEAD",
            squadName = "Bravo Squad",
            role = "Team Lead",
            status = UnitStatus.RESPONDING.name,
            latitude = 35.4685,
            longitude = -97.5150,
            batteryPercent = 81,
        ),
        FieldUnit(
            id = "uid_k9",
            userId = "uid_k9",
            operationId = "op_sim_1",
            callsign = "K9-REX",
            squadName = "K9 Unit",
            role = "K9 Handler",
            status = UnitStatus.HOLDING.name,
            latitude = 35.4692,
            longitude = -97.5179,
            batteryPercent = 64,
        ),
        FieldUnit(
            id = "uid_watch",
            userId = "uid_watch",
            operationId = "op_sim_1",
            callsign = "TOWER-4",
            squadName = "Perimeter Unit",
            role = "Tower Watch",
            status = UnitStatus.OFF_DUTY.name,
            latitude = 35.4662,
            longitude = -97.5188,
            batteryPercent = 47,
        ),
        FieldUnit(
            id = "uid_custom",
            userId = "uid_custom",
            operationId = "op_sim_1",
            callsign = "BREACH-1",
            squadName = "Alpha Squad",
            role = "Entry Breacher",
            status = UnitStatus.ALERT.name,
            latitude = 35.4670,
            longitude = -97.5145,
            batteryPercent = 55,
        ),
    )

    private fun buildInjectedZones(): List<PatrolZone> = listOf(
        PatrolZone(
            id = "zone_k9_circle",
            operationId = "op_sim_1",
            createdByUid = "uid_cmd",
            name = "West Fence Sweep",
            assignedTeam = "K9 Unit",
            priority = ZonePriority.CRITICAL.name,
            zoneStatus = ZoneStatus.ACTIVE.name,
            shapeType = ZoneShapeType.CIRCLE.name,
            centerLat = 35.4690,
            centerLng = -97.5180,
            radiusMeters = 300.0,
            colorHex = "#EF4444",
            instructions = "Sweep fence line every 15 minutes.",
        ),
        PatrolZone(
            id = "zone_bravo_poly",
            operationId = "op_sim_1",
            createdByUid = "uid_coadmin",
            name = "South Yard Quad",
            assignedTeam = "Bravo Squad",
            priority = ZonePriority.ELEVATED.name,
            zoneStatus = ZoneStatus.ACTIVE.name,
            shapeType = ZoneShapeType.POLYGON.name,
            centerLat = 35.4665,
            centerLng = -97.5158,
            polygonLats = listOf(35.4660, 35.4670, 35.4670, 35.4660),
            polygonLngs = listOf(-97.5165, -97.5165, -97.5150, -97.5150),
            colorHex = "#F59E0B",
        ),
        // Two blank-ID zones to test LazyColumn unique key resilience
        PatrolZone(
            id = "",
            operationId = "op_sim_1",
            createdByUid = "uid_cmd",
            name = "North Gate Checkpoint",
            assignedTeam = "Alpha Squad",
            priority = ZonePriority.ROUTINE.name,
            zoneStatus = ZoneStatus.CLEARED.name,
            shapeType = ZoneShapeType.CIRCLE.name,
            centerLat = 35.4700,
            centerLng = -97.5160,
            radiusMeters = 150.0,
        ),
        PatrolZone(
            id = "",
            operationId = "op_sim_1",
            createdByUid = "uid_cmd",
            name = "East Receiving Dock",
            assignedTeam = "Perimeter Unit",
            priority = ZonePriority.ROUTINE.name,
            zoneStatus = ZoneStatus.ACTIVE.name,
            shapeType = ZoneShapeType.CIRCLE.name,
            centerLat = 35.4678,
            centerLng = -97.5138,
            radiusMeters = 180.0,
        ),
    )

    @Test
    fun multiTeamCommsStressHandlesDuplicateUnsyncedMessagesChannelSwitchingAndOperationSwap() {
        val opA = buildMultiTeamOperation()
        val opB = Operation(
            id = "op_sim_2",
            name = "South Annex",
            joinCode = "ANX220",
            commanderUid = "uid_cmd",
            memberUids = listOf("uid_cmd"),
            squadNames = listOf("Annex Team"),
        )
        val messages = mutableStateListOf(
            // Rapid duplicate unsynced messages (blank IDs, same senderUid + same body) -> used to crash LazyColumn!
            CommsMessage(
                id = "",
                operationId = "op_sim_1",
                senderUid = "uid_k9",
                senderCallsign = "K9-REX",
                senderSquad = "K9 Unit",
                targetChannel = "K9 Unit",
                messageType = MessageType.TEXT.name,
                body = "10-4 — Copy / Acknowledged",
                latitude = 35.4692,
                longitude = -97.5179,
            ),
            CommsMessage(
                id = "",
                operationId = "op_sim_1",
                senderUid = "uid_k9",
                senderCallsign = "K9-REX",
                senderSquad = "K9 Unit",
                targetChannel = "K9 Unit",
                messageType = MessageType.TEXT.name,
                body = "10-4 — Copy / Acknowledged",
            ),
            CommsMessage(
                id = "m_bravo_1",
                operationId = "op_sim_1",
                senderUid = "uid_coadmin",
                senderCallsign = "BRAVO-LEAD",
                senderSquad = "Bravo Squad",
                targetChannel = "Bravo Squad",
                messageType = MessageType.ALERT.name,
                body = "Bravo moving to South Yard Quad",
                latitude = 35.4685,
                longitude = -97.5150,
            ),
        )

        var currentOpState by mutableStateOf(opA)
        var channelState by mutableStateOf("ALL HANDS")
        var focusedPin: GeoCoordinate? = null

        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    CommsScreen(
                        operation = currentOpState,
                        currentUserId = "uid_cmd",
                        messages = messages,
                        selectedChannel = channelState,
                        onSelectChannel = { channelState = it },
                        onSendMessage = { body, channel, type, attachGps ->
                            messages.add(
                                0,
                                CommsMessage(
                                    id = "",
                                    operationId = currentOpState.id,
                                    senderUid = "uid_cmd",
                                    senderCallsign = "ALPHA-1",
                                    senderSquad = "Alpha Squad",
                                    targetChannel = channel,
                                    messageType = type.name,
                                    body = body,
                                    latitude = if (attachGps) 35.4676 else null,
                                    longitude = if (attachGps) -97.5164 else null,
                                ),
                            )
                        },
                        onCustomizeCodes = {},
                        onViewPinOnMap = { lat, lng -> focusedPin = GeoCoordinate(lat, lng) },
                    )
                }
            }
        }

        // Verify duplicate unsynced messages render without crashing
        assertEquals(2, composeRule.onAllNodesWithText("10-4 — Copy / Acknowledged").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("comms_list")
            .performScrollToNode(hasText("Bravo moving to South Yard Quad"))
        composeRule.onNodeWithText("Bravo moving to South Yard Quad").assertIsDisplayed()

        // Switch to K9 Unit channel and send a dispatch
        composeRule.onNodeWithText("K9 Unit").performClick()
        assertEquals("K9 Unit", channelState)

        composeRule.onNodeWithTag("comms_message_input").performTextInput("Sweep fence line now")
        composeRule.onNodeWithTag("comms_send_button").performClick()
        composeRule.onNodeWithTag("comms_list")
            .performScrollToNode(hasText("Sweep fence line now"))
        composeRule.onNodeWithText("Sweep fence line now").assertIsDisplayed()

        // Tap GPS pin on a message to focus map
        composeRule.onNodeWithTag("comms_list")
            .performScrollToNode(hasText("GPS Pin: 35.46760, -97.51640"))
        composeRule.onAllNodesWithText("GPS Pin: 35.46760, -97.51640")[0].performClick()
        assertEquals(35.4676, focusedPin?.latitude ?: 0.0, 0.0001)

        // Switch to Op B (does NOT have "K9 Unit") -> CommsScreen must auto-reset channel to "ALL HANDS"
        composeRule.activity.runOnUiThread {
            currentOpState = opB
        }
        composeRule.waitForIdle()
        assertEquals("ALL HANDS", channelState)
    }

    @Test
    fun multiTeamTeamsAndZonesSimulationValidates12TeamCapDuplicatesAndPermissions() {
        val op = buildMultiTeamOperation()
        val units = buildInjectedUnits()
        val zones = buildInjectedZones()
        val gps = LiveGpsReading(35.4676, -97.5164, 5.0, 90.0, 1.2, 95, System.currentTimeMillis())

        var addedSquad: String? = null
        var assignedTuple: Triple<String, String, String>? = null
        var focusedCoord: GeoCoordinate? = null

        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    TeamsScreen(
                        operation = op,
                        currentUserId = "uid_cmd",
                        units = units,
                        zones = zones,
                        myLocation = gps,
                        onAddSquad = { addedSquad = it },
                        onUpdateRoleNames = {},
                        onAssignUnit = { uid, squad, role, _ -> assignedTuple = Triple(uid, squad, role) },
                        onOpenMemberRights = {},
                        onLocateUnitOnMap = { lat, lng -> focusedCoord = GeoCoordinate(lat, lng) },
                    )
                }
            }
        }

        // Verify all 4 squads and units render cleanly across LazyColumn scrolling
        composeRule.onNodeWithTag("teams_list").performScrollToNode(hasText("Alpha Squad"))
        composeRule.onNodeWithText("Alpha Squad").assertIsDisplayed()
        composeRule.onNodeWithTag("teams_list").performScrollToNode(hasText("Bravo Squad"))
        composeRule.onNodeWithText("Bravo Squad").assertIsDisplayed()
        composeRule.onNodeWithTag("teams_list").performScrollToNode(hasText("K9 Unit"))
        composeRule.onNodeWithText("K9 Unit").assertIsDisplayed()
        composeRule.onNodeWithTag("teams_list").performScrollToNode(hasText("Perimeter Unit"))
        composeRule.onNodeWithText("Perimeter Unit").assertIsDisplayed()
        composeRule.onNodeWithTag("teams_list").performScrollToNode(hasText("ALPHA-1"))
        composeRule.onNodeWithText("ALPHA-1").assertIsDisplayed()

        // Scroll back to header card and try adding duplicate team (case-insensitive)
        composeRule.onNodeWithTag("teams_list").performScrollToNode(hasTestTag("add_squad_button"))
        composeRule.onNodeWithTag("add_squad_button").performClick()
        composeRule.onNodeWithTag("add_squad_input").performTextInput("alpha squad")
        composeRule.onNodeWithTag("confirm_add_squad_button").assertIsNotEnabled()

        // Replace with new valid team -> confirm
        composeRule.onNodeWithTag("add_squad_input").performTextClearance()
        composeRule.onNodeWithTag("add_squad_input").performTextInput("Charlie Squad")
        composeRule.onNodeWithTag("confirm_add_squad_button").assertIsEnabled().performClick()
        assertEquals("Charlie Squad", addedSquad)

        // Assign K9 unit to Bravo Squad with custom role
        composeRule.onNodeWithTag("teams_list").performScrollToNode(hasTestTag("assign_unit_uid_k9"))
        composeRule.onNodeWithTag("assign_unit_uid_k9").performClick()
        composeRule.onNode(hasText("Bravo Squad") and hasAnyAncestor(isDialog())).performClick()
        composeRule.onNodeWithTag("assign_unit_role_input").performTextClearance()
        composeRule.onNodeWithTag("assign_unit_role_input").performTextInput("Tracker Lead")
        composeRule.onNodeWithTag("confirm_assign_unit_button").performClick()
        assertEquals(Triple("uid_k9", "Bravo Squad", "Tracker Lead"), assignedTuple)

        // Simulate 12-team cap reached -> Add Team button disabled & labeled "Max 12 Teams"
        val fullSquadsOp = buildMultiTeamOperation(squads = (1..12).map { "Team $it" })
        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    TeamsScreen(
                        operation = fullSquadsOp,
                        currentUserId = "uid_cmd",
                        units = units,
                        zones = zones,
                        myLocation = gps,
                        onAddSquad = {},
                        onUpdateRoleNames = {},
                        onAssignUnit = { _, _, _, _ -> },
                        onLocateUnitOnMap = { _, _ -> },
                    )
                }
            }
        }
        composeRule.onNodeWithTag("add_squad_button").assertIsNotEnabled()
        composeRule.onNodeWithText("Max 12 Teams").assertIsDisplayed()

        // Test PatrolZonesScreen with duplicate blank-ID zones + filtering + reassignment
        var reassignedTeam: String? = null
        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    PatrolZonesScreen(
                        operation = op,
                        currentUserId = "uid_coadmin",
                        zones = zones,
                        myLocation = gps,
                        onPlotZoneOnMap = {},
                        onFocusZoneOnMap = { lat, lng -> focusedCoord = GeoCoordinate(lat, lng) },
                        onUpdateZoneAssignment = { _, team, _ -> reassignedTeam = team },
                        onDeleteZone = {},
                    )
                }
            }
        }
        composeRule.onNodeWithTag("zones_list").performScrollToNode(hasText("West Fence Sweep"))
        composeRule.onNodeWithText("West Fence Sweep").assertIsDisplayed()
        composeRule.onNodeWithTag("zones_list").performScrollToNode(hasText("South Yard Quad"))
        composeRule.onNodeWithText("South Yard Quad").assertIsDisplayed()
        composeRule.onNodeWithTag("zones_list").performScrollToNode(hasText("K9 Unit (1)"))
        composeRule.onNodeWithText("K9 Unit (1)").performClick()
        composeRule.onNodeWithText("West Fence Sweep").assertIsDisplayed()
        composeRule.onNodeWithText("Assign").performClick()
        composeRule.onNode(hasText("Perimeter Unit") and hasAnyAncestor(isDialog())).performClick()
        composeRule.onNodeWithText("Save").performClick()
        assertEquals("Perimeter Unit", reassignedTeam)
        assertTrue(focusedCoord == null || focusedCoord.latitude != 0.0)
    }

    @Test
    fun liveMapPolygonDrawingAndPermissionsGateWorkAcrossRoles() {
        val op = buildMultiTeamOperation()
        val units = buildInjectedUnits()
        val zones = buildInjectedZones()
        val gps = LiveGpsReading(35.4676, -97.5164, 5.0, 90.0, 1.2, 95, System.currentTimeMillis())

        var draftState by mutableStateOf(ZoneDraftState())
        var currentUid by mutableStateOf("uid_cmd")
        var committedZone: Triple<String, String, ZonePriority>? = null

        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    LiveMapScreen(
                        operation = op,
                        currentUserId = currentUid,
                        units = units,
                        zones = zones,
                        myLocation = gps,
                        hasLocationPermission = true,
                        isLocationSharing = true,
                        selectedSquadFilter = null,
                        mapStyleMode = MapStyleMode.DARK,
                        focusedCoordinate = null,
                        zoneDraft = draftState,
                        onRequestLocationPermission = {},
                        onToggleLocationSharing = {},
                        onSelectSquadFilter = {},
                        onSelectMapStyleMode = {},
                        onClearFocusedCoordinate = {},
                        onStartZoneDrawing = { shape ->
                            draftState = ZoneDraftState(isDrawing = true, shapeType = shape)
                        },
                        onCancelZoneDrawing = { draftState = ZoneDraftState() },
                        onMapTappedForZone = { lat, lng ->
                            val pts = (draftState.polygonPoints + GeoCoordinate(lat, lng)).take(24)
                            draftState = draftState.copy(polygonPoints = pts)
                        },
                        onUndoPolygonPoint = {
                            draftState = draftState.copy(polygonPoints = draftState.polygonPoints.dropLast(1))
                        },
                        onUpdateDraftRadius = { draftState = draftState.copy(radiusMeters = it) },
                        onOpenZoneConfirm = { draftState = draftState.copy(showConfirmDialog = true) },
                        onDismissZoneConfirm = { draftState = draftState.copy(showConfirmDialog = false) },
                        onCommitPatrolZone = { name, team, prio, _, _, _ ->
                            committedZone = Triple(name, team, prio)
                            draftState = ZoneDraftState()
                        },
                        onUpdateZoneAssignment = { _, _, _ -> },
                        onDeleteZone = {},
                        onUpdateMyStatus = {},
                    )
                }
            }
        }

        // Start polygon drawing via FAB menu
        composeRule.onNodeWithTag("create_zone_fab").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Custom Polygon Perimeter").performClick()

        // Verify Confirm button disabled until >= 3 corners tapped
        composeRule.onNodeWithTag("confirm_zone_shape_button").assertIsNotEnabled()

        // Inject 3 polygon taps via state (simulating map taps), verify label and confirm dialog
        composeRule.activity.runOnUiThread {
            draftState = draftState.copy(
                polygonPoints = listOf(
                    GeoCoordinate(35.468, -97.517),
                    GeoCoordinate(35.469, -97.516),
                    GeoCoordinate(35.467, -97.515),
                )
            )
        }
        composeRule.onNodeWithText("Tap map corners (3/24 pts, min 3)").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_zone_shape_button").assertIsEnabled().performClick()

        composeRule.onNodeWithTag("zone_name_input").performTextInput("K9 North Loop")
        composeRule.onNode(hasText("K9 Unit") and hasAnyAncestor(isDialog())).performClick()
        composeRule.onNodeWithTag("save_patrol_zone_button").performClick()
        assertEquals(Triple("K9 North Loop", "K9 Unit", ZonePriority.ELEVATED), committedZone)

        // Switch to restricted watch-only user -> zone FAB must disappear
        composeRule.activity.runOnUiThread {
            currentUid = "uid_watch"
        }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithText("Set Patrol Zone").fetchSemanticsNodes().size)
    }

    @Test
    fun memberPermissionsAndOperationSetupSignOutFlowAndGeoMathEdgeCasesWork() {
        val op = buildMultiTeamOperation()
        val units = buildInjectedUnits()
        var signedOut = false

        // 1. MemberPermissionsScreen with duplicate UID in memberUids must not crash & shows unique cards
        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    MemberPermissionsScreen(
                        operation = op,
                        units = units,
                        isBusy = false,
                        onUpdateRights = { _, _, _ -> },
                        onRemoveMember = { _, _ -> },
                        onBack = {},
                    )
                }
            }
        }
        composeRule.onNodeWithTag("member_rights_list").performScrollToNode(hasText("BRAVO-LEAD"))
        composeRule.onNodeWithText("BRAVO-LEAD").assertIsDisplayed()
        composeRule.onNodeWithTag("member_rights_list").performScrollToNode(hasText("K9-REX"))
        composeRule.onNodeWithText("K9-REX").assertIsDisplayed()
        composeRule.onNodeWithTag("member_rights_list")
            .performScrollToNode(hasTestTag("member_rights_card_uid_custom"))
        composeRule.onNodeWithTag("member_rights_card_uid_custom").assertIsDisplayed()

        // 2. OperationSetupScreen Sign-Out confirmation safety dialog
        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    val snack = remember { SnackbarHostState() }
                    OperationSetupScreen(
                        currentUserId = "uid_cmd",
                        profile = OperatorProfile(userId = "uid_cmd", callsign = "ALPHA-1"),
                        operations = listOf(op),
                        isBusy = false,
                        defaultDisplayName = "Commander",
                        snackbarHostState = snack,
                        onSaveIdentity = { _, _ -> },
                        onSaveCustomRoles = { _, _, _ -> },
                        onCreateOperation = { _, _, _, _ -> },
                        onJoinOperation = { _, _, _ -> },
                        onSelectOperation = {},
                        onDeleteOperation = {},
                        onLeaveOperation = {},
                        onOpenCodesAndAlerts = {},
                        onSignOut = { signedOut = true },
                    )
                }
            }
        }

        // First tap Sign Out -> dialog opens, Cancel keeps user signed in
        composeRule.onNodeWithTag("sign_out_button").performClick()
        composeRule.onNodeWithText("Sign Out?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        assertFalse(signedOut)

        // Tap Sign Out again -> Confirm signs out
        composeRule.onNodeWithTag("sign_out_button").performClick()
        composeRule.onNodeWithTag("confirm_sign_out_button").performClick()
        assertTrue(signedOut)

        // 3. CodesAndAlertsScreen reset & back navigation
        var backCalled = false
        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    CodesAndAlertsScreen(
                        initialConfig = op.toTacticalCodesConfig(),
                        initialTab = CodesAndAlertsTab.STATUS_CODES,
                        scopeSubtitle = "Shared across ${op.name}",
                        isBusy = false,
                        onSave = {},
                        onBack = { backCalled = true },
                    )
                }
            }
        }
        composeRule.onNodeWithTag("codes_alerts_back_button").performClick()
        assertTrue(backCalled)

        // 4. GeoMath edge-case resilience (antipodal points, NaN, degenerate radius/segments)
        val antipodalDist = GeoMath.haversineMeters(0.0, 0.0, 0.0, 180.0)
        assertFalse(antipodalDist.isNaN())
        assertEquals("N", GeoMath.cardinalDirection(Double.NaN))
        assertEquals("0 m", GeoMath.formatDistance(-5.0))
        assertEquals("0 m", GeoMath.formatDistance(Double.NaN))
        assertEquals(3, GeoMath.circlePolygonPoints(35.0, -97.0, 0.0, segments = 1).size)
    }

    @Test
    fun patrolRouteDrawingWithTwoPointsAndExpandedColorOptionsWorks() {
        val op = buildMultiTeamOperation()
        val units = buildInjectedUnits()
        val gps = LiveGpsReading(35.4676, -97.5164, 5.0, 90.0, 1.0, 92, System.currentTimeMillis())

        var draftState by mutableStateOf(ZoneDraftState())
        var committedDetails: Pair<String, String>? = null
        val routeZones = mutableStateListOf(
            PatrolZone(
                id = "route_seed_1",
                operationId = op.id,
                createdByUid = "uid_cmd",
                memberUids = op.memberUids,
                name = "Gate 1 Shuttle",
                assignedTeam = "Bravo Squad",
                priority = ZonePriority.ELEVATED.name,
                zoneStatus = ZoneStatus.ACTIVE.name,
                shapeType = ZoneShapeType.ROUTE.name,
                centerLat = 35.4680,
                centerLng = -97.5160,
                radiusMeters = 100.0,
                polygonLats = listOf(35.4675, 35.4685),
                polygonLngs = listOf(-97.5165, -97.5155),
                colorHex = "#F97316",
            )
        )

        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    LiveMapScreen(
                        operation = op,
                        currentUserId = "uid_cmd",
                        units = units,
                        zones = routeZones,
                        myLocation = gps,
                        hasLocationPermission = true,
                        isLocationSharing = true,
                        selectedSquadFilter = null,
                        mapStyleMode = MapStyleMode.DARK,
                        focusedCoordinate = null,
                        zoneDraft = draftState,
                        onRequestLocationPermission = {},
                        onToggleLocationSharing = {},
                        onSelectSquadFilter = {},
                        onSelectMapStyleMode = {},
                        onClearFocusedCoordinate = {},
                        onStartZoneDrawing = { shape ->
                            draftState = ZoneDraftState(isDrawing = true, shapeType = shape)
                        },
                        onCancelZoneDrawing = { draftState = ZoneDraftState() },
                        onMapTappedForZone = { lat, lng ->
                            draftState = draftState.copy(
                                polygonPoints = (draftState.polygonPoints + GeoCoordinate(lat, lng)).take(24)
                            )
                        },
                        onUndoPolygonPoint = {
                            draftState = draftState.copy(polygonPoints = draftState.polygonPoints.dropLast(1))
                        },
                        onUpdateDraftRadius = {},
                        onOpenZoneConfirm = { draftState = draftState.copy(showConfirmDialog = true) },
                        onDismissZoneConfirm = { draftState = draftState.copy(showConfirmDialog = false) },
                        onCommitPatrolZone = { name, _, _, colorHex, _, _ ->
                            committedDetails = name to colorHex
                            draftState = ZoneDraftState()
                        },
                        onUpdateZoneAssignment = { _, _, _ -> },
                        onDeleteZone = {},
                        onUpdateMyStatus = {},
                    )
                }
            }
        }

        // Open FAB -> choose Patrol Route / Path
        composeRule.onNodeWithTag("create_zone_fab").performClick()
        composeRule.onNodeWithTag("start_route_drawing_option").performClick()

        // Needs at least 2 points for a route
        composeRule.onNodeWithTag("confirm_zone_shape_button").assertIsNotEnabled()

        // Tap 1 waypoint -> still disabled
        composeRule.activity.runOnUiThread {
            draftState = draftState.copy(polygonPoints = listOf(GeoCoordinate(35.4676, -97.5164)))
        }
        composeRule.onNodeWithText("Tap route waypoints (1/24 pts, min 2)").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_zone_shape_button").assertIsNotEnabled()

        // Tap 2nd waypoint -> enabled + shows live route distance + Assign Route
        composeRule.activity.runOnUiThread {
            draftState = draftState.copy(
                polygonPoints = listOf(
                    GeoCoordinate(35.4676, -97.5164),
                    GeoCoordinate(35.4696, -97.5164),
                )
            )
        }
        composeRule.onNodeWithText("Tap route waypoints (2/24 pts, min 2)").assertIsDisplayed()
        composeRule.onNodeWithText("Assign Route").assertIsEnabled().performClick()

        // Dialog shows "Assign Patrol Route" and expanded 12 colors (including Orange, Magenta, Violet, White)
        composeRule.onNodeWithText("Assign Patrol Route").assertIsDisplayed()
        composeRule.onNodeWithTag("zone_name_input").performTextInput("Perimeter Rd Patrol")
        composeRule.onNodeWithTag("zone_color_orange").performScrollTo().performClick()
        composeRule.onNodeWithTag("save_patrol_zone_button").performClick()

        assertEquals("Perimeter Rd Patrol" to "#F97316", committedDetails)

        // Verify PatrolZonesScreen renders route card with waypoint count & route menu
        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    PatrolZonesScreen(
                        operation = op,
                        currentUserId = "uid_cmd",
                        zones = routeZones,
                        myLocation = gps,
                        onPlotZoneOnMap = {},
                        onFocusZoneOnMap = { _, _ -> },
                        onUpdateZoneAssignment = { _, _, _ -> },
                        onDeleteZone = {},
                    )
                }
            }
        }
        composeRule.onNodeWithTag("zones_list").performScrollToNode(hasText("Gate 1 Shuttle"))
        composeRule.onNodeWithText("Gate 1 Shuttle").assertIsDisplayed()
        composeRule.onNode(hasText("Route (2 pts", substring = true)).assertIsDisplayed()
    }

    @Test
    fun routeLineManipulationEditPathAndSaveRouteWorkAndRespectRights() {
        val op = buildMultiTeamOperation()
        val units = buildInjectedUnits()
        val gps = LiveGpsReading(35.4676, -97.5164, 5.0, 90.0, 1.0, 92, System.currentTimeMillis())
        val routeZone = PatrolZone(
            id = "route_seed_1",
            operationId = op.id,
            createdByUid = "uid_cmd",
            memberUids = op.memberUids,
            name = "Gate 1 Shuttle",
            assignedTeam = "Bravo Squad",
            priority = ZonePriority.ELEVATED.name,
            zoneStatus = ZoneStatus.ACTIVE.name,
            shapeType = ZoneShapeType.ROUTE.name,
            centerLat = 35.4680,
            centerLng = -97.5160,
            radiusMeters = 100.0,
            polygonLats = listOf(35.4675, 35.4685),
            polygonLngs = listOf(-97.5165, -97.5155),
            colorHex = "#F97316",
        )

        var editStartedForZone: PatrolZone? = null
        var currentUid by mutableStateOf("uid_cmd")

        // 1. PatrolZonesScreen shows Edit Path only for authorized creator/commander
        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    PatrolZonesScreen(
                        operation = op,
                        currentUserId = currentUid,
                        zones = listOf(routeZone),
                        myLocation = gps,
                        onPlotZoneOnMap = {},
                        onFocusZoneOnMap = { _, _ -> },
                        onUpdateZoneAssignment = { _, _, _ -> },
                        onDeleteZone = {},
                        onEditZonePath = { editStartedForZone = it },
                    )
                }
            }
        }
        composeRule.onNodeWithTag("edit_path_route_seed_1").assertIsDisplayed().performClick()
        assertEquals("route_seed_1", editStartedForZone?.id)

        // Restricted user must NOT see Edit Path button
        composeRule.activity.runOnUiThread { currentUid = "uid_watch" }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithText("Edit Path").fetchSemanticsNodes().size)

        // 2. LiveMapScreen in edit mode allows bending curve / dragging points and saving
        var draftState by mutableStateOf(
            ZoneDraftState(
                isDrawing = true,
                editingZoneId = routeZone.id,
                editingZoneName = routeZone.name,
                shapeType = ZoneShapeType.ROUTE,
                centerPoint = GeoCoordinate(routeZone.centerLat, routeZone.centerLng),
                polygonPoints = listOf(
                    GeoCoordinate(35.4675, -97.5165),
                    GeoCoordinate(35.4685, -97.5155),
                ),
            )
        )
        var savedPointsCount = 0

        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    LiveMapScreen(
                        operation = op,
                        currentUserId = "uid_cmd",
                        units = units,
                        zones = listOf(routeZone),
                        myLocation = gps,
                        hasLocationPermission = true,
                        isLocationSharing = true,
                        selectedSquadFilter = null,
                        mapStyleMode = MapStyleMode.DARK,
                        focusedCoordinate = null,
                        zoneDraft = draftState,
                        onRequestLocationPermission = {},
                        onToggleLocationSharing = {},
                        onSelectSquadFilter = {},
                        onSelectMapStyleMode = {},
                        onClearFocusedCoordinate = {},
                        onStartZoneDrawing = {},
                        onCancelZoneDrawing = { draftState = ZoneDraftState() },
                        onMapTappedForZone = { _, _ -> },
                        onUndoPolygonPoint = {
                            draftState = draftState.copy(polygonPoints = draftState.polygonPoints.dropLast(1))
                        },
                        onUpdateDraftRadius = {},
                        onOpenZoneConfirm = {},
                        onDismissZoneConfirm = {},
                        onCommitPatrolZone = { _, _, _, _, _, _ -> },
                        onUpdateZoneAssignment = { _, _, _ -> },
                        onDeleteZone = {},
                        onUpdateMyStatus = {},
                        onStartEditingZonePath = {},
                        onMoveDraftPoint = { idx, lat, lng ->
                            val updated = draftState.polygonPoints.toMutableList()
                            updated[idx] = GeoCoordinate(lat, lng)
                            draftState = draftState.copy(polygonPoints = updated)
                        },
                        onInsertDraftPoint = { idx, lat, lng ->
                            val updated = draftState.polygonPoints.toMutableList()
                            updated.add(idx, GeoCoordinate(lat, lng))
                            draftState = draftState.copy(polygonPoints = updated)
                        },
                        onSaveEditedZonePath = {
                            savedPointsCount = draftState.polygonPoints.size
                            draftState = ZoneDraftState()
                        },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Editing: Gate 1 Shuttle").assertIsDisplayed()
        composeRule.onNodeWithText("Save Route").assertIsEnabled()

        // Simulate inserting curve point + dragging vertex -> 3 points -> Save Route
        composeRule.activity.runOnUiThread {
            val pts = draftState.polygonPoints.toMutableList()
            pts.add(1, GeoCoordinate(35.4682, -97.5162))
            pts[2] = GeoCoordinate(35.4689, -97.5150)
            draftState = draftState.copy(polygonPoints = pts)
        }
        composeRule.onNodeWithTag("confirm_zone_shape_button").assertIsEnabled().performClick()
        assertEquals(3, savedPointsCount)
    }

    @Test
    fun activeOperationNotificationChannelsTrackerAndManifestPermissionsArePlayCompliant() {
        val context = composeRule.activity
        ActiveOperationService.ensureChannels(context)

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ongoingChannel = nm.getNotificationChannel(ActiveOperationService.CHANNEL_ONGOING)
        val commsChannel = nm.getNotificationChannel(ActiveOperationService.CHANNEL_COMMS)
        val alertsChannel = nm.getNotificationChannel(ActiveOperationService.CHANNEL_ALERTS)

        assertTrue(ongoingChannel != null)
        assertEquals(NotificationManager.IMPORTANCE_LOW, ongoingChannel?.importance)
        assertTrue(commsChannel != null)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, commsChannel?.importance)
        assertTrue(alertsChannel != null)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, alertsChannel?.importance)

        // Foreground/background tracker transitions cleanly
        ActiveAppTracker.setForeground(true)
        assertTrue(ActiveAppTracker.isAppForeground.value)
        ActiveAppTracker.setForeground(false)
        assertFalse(ActiveAppTracker.isAppForeground.value)
        ActiveAppTracker.setForeground(true)

        // Service start/stop guard never crashes without granted permission or active component
        ActiveOperationService.startOrUpdate(context, "op_sim_1", "Metro Patrol", "CRT774", true)
        ActiveOperationService.stop(context)

        // Verify Play-compliant manifest permissions (FOREGROUND_SERVICE_LOCATION + POST_NOTIFICATIONS, no ACCESS_BACKGROUND_LOCATION)
        val pkgInfo = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        val permissions = pkgInfo.requestedPermissions?.toSet() ?: emptySet()
        assertTrue(Manifest.permission.FOREGROUND_SERVICE in permissions)
        assertTrue(Manifest.permission.FOREGROUND_SERVICE_LOCATION in permissions)
        assertTrue(Manifest.permission.POST_NOTIFICATIONS in permissions)
        assertFalse(Manifest.permission.ACCESS_BACKGROUND_LOCATION in permissions)
    }
}
