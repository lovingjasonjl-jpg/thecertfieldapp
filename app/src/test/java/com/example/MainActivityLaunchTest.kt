package com.example

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.data.model.CommsMessage
import com.example.data.model.FieldUnit
import com.example.data.model.MemberRights
import com.example.data.model.Operation
import com.example.data.model.OperatorProfile
import com.example.data.model.PatrolZone
import com.example.data.model.TacticalCodesConfig
import com.example.data.model.UnitStatus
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityLaunchTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainActivityLaunchesAuthScreenCleanly() {
        composeRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun liveMapSwitchesBetweenDarkLightAndSatelliteModes() {
        val sampleOp = Operation(
            id = "op1",
            name = "West Wing Sector",
            joinCode = "CRT482",
            commanderUid = "uid1",
            memberUids = listOf("uid1"),
            squadNames = listOf("Alpha Squad"),
        )
        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    var mode by remember { mutableStateOf(MapStyleMode.DARK) }
                    LiveMapScreen(
                        operation = sampleOp,
                        currentUserId = "uid1",
                        units = emptyList(),
                        zones = emptyList(),
                        myLocation = null,
                        hasLocationPermission = false,
                        isLocationSharing = true,
                        selectedSquadFilter = null,
                        mapStyleMode = mode,
                        focusedCoordinate = null,
                        zoneDraft = ZoneDraftState(),
                        onRequestLocationPermission = {},
                        onToggleLocationSharing = {},
                        onSelectSquadFilter = {},
                        onSelectMapStyleMode = { mode = it },
                        onClearFocusedCoordinate = {},
                        onStartZoneDrawing = {},
                        onCancelZoneDrawing = {},
                        onMapTappedForZone = { _, _ -> },
                        onUndoPolygonPoint = {},
                        onUpdateDraftRadius = {},
                        onOpenZoneConfirm = {},
                        onDismissZoneConfirm = {},
                        onCommitPatrolZone = { _, _, _, _, _, _ -> },
                        onUpdateZoneAssignment = { _, _, _ -> },
                        onDeleteZone = {},
                        onUpdateMyStatus = {},
                    )
                }
            }
        }
        composeRule.onNodeWithText("0 unit(s) • 0 zone(s) • Dark").assertIsDisplayed()
        composeRule.onNodeWithTag("map_style_button").performClick()
        composeRule.onNodeWithTag("map_style_light").performClick()
        composeRule.onNodeWithText("0 unit(s) • 0 zone(s) • Light").assertIsDisplayed()

        composeRule.onNodeWithTag("map_style_button").performClick()
        composeRule.onNodeWithTag("map_style_satellite").performClick()
        composeRule.onNodeWithText("0 unit(s) • 0 zone(s) • Satellite").assertIsDisplayed()
    }

    @Test
    fun operationSetupAndFieldScreensRenderCleanly() {
        val sampleOp = Operation(
            id = "op1",
            name = "West Wing Sector",
            joinCode = "CRT482",
            commanderUid = "uid1",
            memberUids = listOf("uid1", "uid2"),
            squadNames = listOf("Alpha Squad", "Bravo Squad"),
        )
        val sampleZones = listOf(
            PatrolZone(
                id = "z1",
                operationId = "op1",
                createdByUid = "uid1",
                memberUids = listOf("uid1", "uid2"),
                name = "North Yard Gate",
                assignedTeam = "Alpha Squad",
                priority = "CRITICAL",
                zoneStatus = "ACTIVE",
                shapeType = "CIRCLE",
                centerLat = 37.7749,
                centerLng = -122.4194,
                radiusMeters = 250.0,
            )
        )
        val sampleUnits = listOf(
            FieldUnit(
                id = "uid1",
                userId = "uid1",
                operationId = "op1",
                memberUids = listOf("uid1", "uid2"),
                callsign = "ALPHA-1",
                squadName = "Alpha Squad",
                role = "COMMANDER",
                status = "PATROLLING",
                latitude = 37.7749,
                longitude = -122.4194,
            )
        )
        val sampleMsgs = listOf(
            CommsMessage(
                id = "m1",
                operationId = "op1",
                senderUid = "uid1",
                senderCallsign = "ALPHA-1",
                senderSquad = "Alpha Squad",
                targetChannel = "ALL HANDS",
                messageType = "TEXT",
                body = "Perimeter secure",
                memberUids = listOf("uid1", "uid2"),
            )
        )

        var deletedOpId: String? = null
        var savedRole: String? = null
        var updatedPresetRoles: List<String> = emptyList()
        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
                    OperationSetupScreen(
                        currentUserId = "uid1",
                        profile = OperatorProfile(userId = "uid1", callsign = "ALPHA-1"),
                        operations = listOf(sampleOp),
                        isBusy = false,
                        defaultDisplayName = "Commander",
                        snackbarHostState = snackbarHostState,
                        onSaveIdentity = { _, role -> savedRole = role },
                        onSaveCustomRoles = { _, _, roles -> updatedPresetRoles = roles },
                        onCreateOperation = { _, _, _, _ -> },
                        onJoinOperation = { _, _, _ -> },
                        onSelectOperation = {},
                        onDeleteOperation = { deletedOpId = it },
                        onLeaveOperation = {},
                        onOpenCodesAndAlerts = {},
                        onSignOut = {},
                    )
                }
            }
        }
        composeRule.onNodeWithTag("delete_op_op1").performScrollTo().performClick()
        composeRule.onNodeWithTag("confirm_remove_op_button").assertIsDisplayed().performClick()
        org.junit.Assert.assertEquals("op1", deletedOpId)

        // Customize role text field directly and save identity
        composeRule.onNodeWithTag("role_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("role_input").performTextInput("Entry Breacher")
        composeRule.onNodeWithTag("save_identity_button").performScrollTo().performClick()
        org.junit.Assert.assertEquals("Entry Breacher", savedRole)

        // Open role presets editor, rename a role, add a new role, and save
        composeRule.onNodeWithTag("customize_roles_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("role_preset_field_2").performTextClearance()
        composeRule.onNodeWithTag("role_preset_field_2").performTextInput("Shield Operator")
        composeRule.onNodeWithTag("new_role_name_input").performTextInput("Drone Scout")
        composeRule.onNodeWithTag("add_role_preset_button").performClick()
        composeRule.onNodeWithTag("save_role_presets_button").performClick()
        org.junit.Assert.assertTrue(updatedPresetRoles.contains("Shield Operator"))
        org.junit.Assert.assertTrue(updatedPresetRoles.contains("Drone Scout"))

        composeRule.onNodeWithTag("create_operation_button").performScrollTo().assertIsDisplayed()

        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    PatrolZonesScreen(
                        operation = sampleOp,
                        currentUserId = "uid1",
                        zones = sampleZones,
                        myLocation = null,
                        onPlotZoneOnMap = {},
                        onFocusZoneOnMap = { _, _ -> },
                        onUpdateZoneAssignment = { _, _, _ -> },
                        onDeleteZone = {},
                    )
                }
            }
        }
        composeRule.onNodeWithText("North Yard Gate").assertIsDisplayed()

        var assignedRole: String? = null
        var editedOpRoles: List<String> = emptyList()
        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    TeamsScreen(
                        operation = sampleOp,
                        currentUserId = "uid1",
                        units = sampleUnits,
                        zones = sampleZones,
                        myLocation = null,
                        onAddSquad = {},
                        onUpdateRoleNames = { editedOpRoles = it },
                        onAssignUnit = { _, _, role, _ -> assignedRole = role },
                        onLocateUnitOnMap = { _, _ -> },
                    )
                }
            }
        }
        composeRule.onNodeWithText("CRT482").assertIsDisplayed()
        composeRule.onNodeWithTag("manage_roles_button").performClick()
        composeRule.onNodeWithTag("role_preset_field_0").performTextClearance()
        composeRule.onNodeWithTag("role_preset_field_0").performTextInput("Incident Lead")
        composeRule.onNodeWithTag("save_role_presets_button").performClick()
        org.junit.Assert.assertTrue(editedOpRoles.contains("Incident Lead"))

        composeRule.onNodeWithTag("assign_unit_uid1").performClick()
        composeRule.onNodeWithTag("assign_unit_role_input").performTextClearance()
        composeRule.onNodeWithTag("assign_unit_role_input").performTextInput("Perimeter Lead")
        composeRule.onNodeWithTag("confirm_assign_unit_button").performClick()
        org.junit.Assert.assertEquals("Perimeter Lead", assignedRole)

        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    CommsScreen(
                        operation = sampleOp,
                        currentUserId = "uid1",
                        messages = sampleMsgs,
                        selectedChannel = "ALL HANDS",
                        onSelectChannel = {},
                        onSendMessage = { _, _, _, _ -> },
                        onCustomizeCodes = {},
                        onViewPinOnMap = { _, _ -> },
                    )
                }
            }
        }
        composeRule.onNodeWithText("Perimeter secure").assertIsDisplayed()
    }

    @Test
    fun codesAndAlertsScreenCustomizesStatusCodesRadioCodesAndAlerts() {
        var savedConfig: TacticalCodesConfig? = null
        var navigatedBack = false
        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    CodesAndAlertsScreen(
                        initialConfig = TacticalCodesConfig(),
                        initialTab = CodesAndAlertsTab.STATUS_CODES,
                        scopeSubtitle = "Shared across West Wing Sector",
                        isBusy = false,
                        onSave = { savedConfig = it },
                        onBack = { navigatedBack = true },
                    )
                }
            }
        }

        // Customize status 10-code
        composeRule.onNodeWithTag("status_code_input_PATROLLING").performTextClearance()
        composeRule.onNodeWithTag("status_code_input_PATROLLING").performTextInput("10-23")

        // Switch to Radio tab and add a new quick 10-code
        composeRule.onNodeWithTag("tab_radio_codes").performClick()
        composeRule.onNodeWithTag("new_radio_code_input").performScrollTo().performTextInput("10-20")
        composeRule.onNodeWithTag("new_radio_label_input").performScrollTo().performTextInput("Report Location")
        composeRule.onNodeWithTag("add_radio_code_button").performScrollTo().performClick()

        // Switch to Alerts tab, update banner title, and add a new alert preset
        composeRule.onNodeWithTag("tab_alerts").performClick()
        composeRule.onNodeWithTag("alert_banner_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("alert_banner_input").performScrollTo().performTextInput("CELL BLOCK LOCKDOWN")
        composeRule.onNodeWithTag("new_alert_code_input").performScrollTo().performTextInput("10-50")
        composeRule.onNodeWithTag("new_alert_title_input").performScrollTo().performTextInput("Yard Disturbance")
        composeRule.onNodeWithTag("new_alert_message_input").performScrollTo().performTextInput("Respond to Yard B immediately.")
        composeRule.onNodeWithTag("add_alert_preset_button").performScrollTo().performClick()

        composeRule.onNodeWithTag("save_codes_alerts_button").performClick()
        org.junit.Assert.assertTrue(navigatedBack)
        org.junit.Assert.assertEquals("10-23", savedConfig?.codeFor(UnitStatus.PATROLLING))
        org.junit.Assert.assertTrue(savedConfig?.quickRadioCodes?.any { it.code == "10-20" } == true)
        org.junit.Assert.assertEquals("CELL BLOCK LOCKDOWN", savedConfig?.alertBannerTitle)
        org.junit.Assert.assertTrue(savedConfig?.alertPresets?.any { it.code == "10-50" } == true)
    }

    @Test
    fun memberPermissionsScreenAndRestrictedMemberViewsWorkCorrectly() {
        var updatedRights: MemberRights? = null
        var removedUid: String? = null
        val sampleOp = Operation(
            id = "op1",
            name = "West Wing Sector",
            joinCode = "CRT482",
            commanderUid = "uid1",
            memberUids = listOf("uid1", "uid2"),
            squadNames = listOf("Alpha Squad"),
            memberPermissions = mapOf(
                "uid2" to MemberRights.RESTRICTED_PRESET,
            ),
        )
        val units = listOf(
            FieldUnit(id = "uid1", userId = "uid1", operationId = "op1", callsign = "ALPHA-1", squadName = "Alpha Squad"),
            FieldUnit(id = "uid2", userId = "uid2", operationId = "op1", callsign = "BRAVO-2", squadName = "Alpha Squad"),
        )

        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    MemberPermissionsScreen(
                        operation = sampleOp,
                        units = units,
                        isBusy = false,
                        onUpdateRights = { uid, rights, _ ->
                            if (uid == "uid2") updatedRights = rights
                        },
                        onRemoveMember = { uid, _ -> removedUid = uid },
                        onBack = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("BRAVO-2").assertIsDisplayed()
        composeRule.onNodeWithTag("preset_coadmin_uid2").performScrollTo().performClick()
        org.junit.Assert.assertEquals(MemberRights.CO_ADMIN_PRESET, updatedRights)

        composeRule.onNodeWithTag("switch_alerts_uid2").performScrollTo().performClick()
        org.junit.Assert.assertEquals(true, updatedRights?.canTriggerAlerts)

        composeRule.onNodeWithTag("remove_member_button_uid2").performScrollTo().performClick()
        composeRule.onNodeWithTag("confirm_remove_member_button").assertIsDisplayed().performClick()
        org.junit.Assert.assertEquals("uid2", removedUid)

        // Restricted operator views in Comms and Zones
        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    CommsScreen(
                        operation = sampleOp,
                        currentUserId = "uid2",
                        messages = emptyList(),
                        selectedChannel = "ALL HANDS",
                        onSelectChannel = {},
                        onSendMessage = { _, _, _, _ -> },
                        onCustomizeCodes = {},
                        onViewPinOnMap = { _, _ -> },
                    )
                }
            }
        }
        composeRule.onNodeWithTag("comms_restricted_banner").assertIsDisplayed()

        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                CertFieldTheme {
                    PatrolZonesScreen(
                        operation = sampleOp,
                        currentUserId = "uid2",
                        zones = emptyList(),
                        myLocation = null,
                        onPlotZoneOnMap = {},
                        onFocusZoneOnMap = { _, _ -> },
                        onUpdateZoneAssignment = { _, _, _ -> },
                        onDeleteZone = {},
                    )
                }
            }
        }
        composeRule.onNodeWithTag("zones_restricted_banner").assertIsDisplayed()
    }
}
