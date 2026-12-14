package com.example

import com.example.data.model.AlertPreset
import com.example.data.model.MemberRights
import com.example.data.model.Operation
import com.example.data.model.RadioCodePreset
import com.example.data.model.RoleFormatter
import com.example.data.model.UnitStatus
import com.example.data.model.ZONE_COLOR_OPTIONS
import com.example.data.model.ZonePriority
import com.example.data.model.ZoneShapeType
import com.example.domain.GeoMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoMathTest {
    @Test
    fun `haversine distance computes accurate meter distance`() {
        // ~111.19 km per degree of latitude
        val meters = GeoMath.haversineMeters(37.0, -122.0, 38.0, -122.0)
        assertEquals(111_195.0, meters, 500.0)
    }

    @Test
    fun `bearing and cardinal direction point due east`() {
        val bearing = GeoMath.bearingDegrees(37.0, -122.0, 37.0, -121.0)
        assertEquals(90.0, bearing, 1.0)
        assertEquals("E", GeoMath.cardinalDirection(bearing))
    }

    @Test
    fun `circle polygon points generate closed perimeter at requested radius`() {
        val centerLat = 37.7749
        val centerLng = -122.4194
        val points = GeoMath.circlePolygonPoints(centerLat, centerLng, 250.0, segments = 32)
        assertEquals(32, points.size)
        points.forEach { pt ->
            val dist = GeoMath.haversineMeters(centerLat, centerLng, pt.latitude, pt.longitude)
            assertEquals(250.0, dist, 2.0)
        }
    }

    @Test
    fun `role formatter preserves custom roles and maps legacy enum names`() {
        assertEquals("Commander", RoleFormatter.displayName("COMMANDER"))
        assertEquals("CMD", RoleFormatter.badgeCode("COMMANDER"))
        assertEquals("Entry Breacher", RoleFormatter.displayName("  Entry Breacher  "))
        assertEquals("EB", RoleFormatter.badgeCode("Entry Breacher"))
        assertEquals("SHIE", RoleFormatter.badgeCode("Shield"))
        assertEquals("Field Operator", RoleFormatter.displayName(null))
        assertEquals(UnitStatus.PATROLLING, UnitStatus.fromRaw(null))
        assertEquals(ZonePriority.ROUTINE, ZonePriority.fromRaw("bad"))
        assertTrue(GeoMath.formatDistance(1500.0).contains("km"))
    }

    @Test
    fun `operation tactical codes config resolves custom codes and falls back cleanly`() {
        val op = Operation(
            statusCodes = mapOf("PATROLLING" to "10-23"),
            statusLabels = mapOf("PATROLLING" to "Yard Sweep"),
            quickRadioCodes = listOf(RadioCodePreset("10-97", "On Scene", "STATUS_UPDATE")),
            alertBannerTitle = "LOCKDOWN ACTIVE",
            alertPresets = listOf(AlertPreset("CODE-9", "Lockdown", "Lock all wings")),
        )
        val cfg = op.toTacticalCodesConfig()
        assertEquals("10-23", cfg.codeFor(UnitStatus.PATROLLING))
        assertEquals("Yard Sweep", cfg.labelFor(UnitStatus.PATROLLING))
        assertEquals("10-33", cfg.codeFor(UnitStatus.ALERT))
        assertEquals("10-97 · On Scene", cfg.quickRadioCodes.first().chipLabel())
        assertEquals("LOCKDOWN ACTIVE", cfg.alertBannerTitle)
        assertEquals("CODE-9 · Lockdown", cfg.alertPresets.first().bannerText())
    }

    @Test
    fun `operation rightsFor resolves commander override, defaults, and custom tiers`() {
        val op = Operation(
            commanderUid = "cmd_1",
            memberUids = listOf("cmd_1", "op_default", "op_coadmin", "op_restricted"),
            memberPermissions = mapOf(
                "cmd_1" to MemberRights.RESTRICTED_PRESET, // Commander retains full control regardless
                "op_coadmin" to MemberRights.CO_ADMIN_PRESET,
                "op_restricted" to MemberRights.RESTRICTED_PRESET,
            ),
        )

        val cmdRights = op.rightsFor("cmd_1")
        assertTrue(cmdRights.canManageZones && cmdRights.canTriggerAlerts && cmdRights.canSendComms && cmdRights.canEditCodes && cmdRights.canManageTeams)

        val defaultRights = op.rightsFor("op_default")
        assertEquals("Standard", defaultRights.accessTierLabel())
        assertTrue(defaultRights.canManageZones && defaultRights.canTriggerAlerts && defaultRights.canSendComms)
        assertFalse(defaultRights.canEditCodes || defaultRights.canManageTeams)

        assertEquals("Co-Admin", op.rightsFor("op_coadmin").accessTierLabel())
        assertEquals("Restricted", op.rightsFor("op_restricted").accessTierLabel())
        assertEquals("Custom", MemberRights(canManageZones = true, canSendComms = false).accessTierLabel())
    }

    @Test
    fun `route polyline length and midpoint handle two-point and multi-waypoint paths`() {
        val twoPointLength = GeoMath.polylineLengthMeters(
            lats = listOf(35.0, 35.01),
            lngs = listOf(-97.0, -97.0),
        )
        assertEquals(1111.9, twoPointLength, 25.0)

        val twoPointMid = GeoMath.polylineMidpoint(
            lats = listOf(35.0, 35.01),
            lngs = listOf(-97.0, -97.0),
        )!!
        assertEquals(35.005, twoPointMid.latitude, 0.0005)
        assertEquals(-97.0, twoPointMid.longitude, 0.0005)

        assertEquals(0.0, GeoMath.polylineLengthMeters(listOf(35.0), listOf(-97.0)), 0.001)
        assertEquals(ZoneShapeType.ROUTE, ZoneShapeType.fromRaw("ROUTE"))
        assertEquals(12, ZONE_COLOR_OPTIONS.size)
        val hexRegex = Regex("^#[0-9A-Fa-f]{6}$")
        ZONE_COLOR_OPTIONS.forEach { option ->
            assertTrue("Invalid hex ${option.hex}", hexRegex.matches(option.hex))
        }
    }
}
