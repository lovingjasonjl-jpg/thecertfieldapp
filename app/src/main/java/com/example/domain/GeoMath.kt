package com.example.domain

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class GeoCoordinate(
    val latitude: Double,
    val longitude: Double,
)

object GeoMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun haversineMeters(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double,
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val a = (sin(dLat / 2) * sin(dLat / 2) +
            cos(rLat1) * cos(rLat2) * sin(dLng / 2) * sin(dLng / 2))
            .coerceIn(0.0, 1.0)
        val c = 2 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return EARTH_RADIUS_METERS * c
    }

    fun bearingDegrees(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double,
    ): Double {
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLng = Math.toRadians(lng2 - lng1)
        val y = sin(dLng) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLng)
        val deg = Math.toDegrees(atan2(y, x))
        return if (deg.isNaN() || deg.isInfinite()) 0.0 else (deg + 360.0) % 360.0
    }

    fun cardinalDirection(bearingDeg: Double): String {
        if (bearingDeg.isNaN() || bearingDeg.isInfinite()) return "N"
        val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val normalized = ((bearingDeg % 360.0) + 360.0) % 360.0
        val index = ((normalized / 45.0) + 0.5).toInt() % 8
        return dirs[index]
    }

    fun formatDistance(meters: Double): String {
        val safeMeters = if (meters.isNaN() || meters.isInfinite() || meters < 0.0) 0.0 else meters
        return if (safeMeters < 1000.0) {
            "${safeMeters.toInt()} m"
        } else {
            String.format("%.2f km", safeMeters / 1000.0)
        }
    }

    fun formatCoordinates(lat: Double, lng: Double): String {
        return String.format("%.5f, %.5f", lat, lng)
    }

    fun circlePolygonPoints(
        centerLat: Double,
        centerLng: Double,
        radiusMeters: Double,
        segments: Int = 40,
    ): List<GeoCoordinate> {
        val safeRadius = radiusMeters.coerceAtLeast(1.0)
        val safeSegments = segments.coerceAtLeast(3)
        val latRad = Math.toRadians(centerLat.coerceIn(-90.0, 90.0))
        val lngRad = Math.toRadians(centerLng.coerceIn(-180.0, 180.0))
        val angularDistance = safeRadius / EARTH_RADIUS_METERS
        return (0 until safeSegments).map { i ->
            val bearing = 2.0 * PI * i / safeSegments
            val destLat = Math.asin(
                (sin(latRad) * cos(angularDistance) +
                    cos(latRad) * sin(angularDistance) * cos(bearing)).coerceIn(-1.0, 1.0)
            )
            val destLng = lngRad + atan2(
                sin(bearing) * sin(angularDistance) * cos(latRad),
                cos(angularDistance) - sin(latRad) * sin(destLat)
            )
            GeoCoordinate(Math.toDegrees(destLat), Math.toDegrees(destLng))
        }
    }

    fun polygonCentroid(lats: List<Double>, lngs: List<Double>): GeoCoordinate? {
        if (lats.isEmpty() || lats.size != lngs.size) return null
        return GeoCoordinate(
            latitude = lats.average(),
            longitude = lngs.average(),
        )
    }

    fun polylineLengthMeters(lats: List<Double>, lngs: List<Double>): Double {
        val count = minOf(lats.size, lngs.size)
        if (count < 2) return 0.0
        var total = 0.0
        for (i in 0 until count - 1) {
            total += haversineMeters(lats[i], lngs[i], lats[i + 1], lngs[i + 1])
        }
        return total
    }

    fun polylineMidpoint(lats: List<Double>, lngs: List<Double>): GeoCoordinate? {
        val count = minOf(lats.size, lngs.size)
        if (count == 0) return null
        if (count == 1) return GeoCoordinate(lats[0], lngs[0])

        val segmentLengths = DoubleArray(count - 1) { i ->
            haversineMeters(lats[i], lngs[i], lats[i + 1], lngs[i + 1])
        }
        val total = segmentLengths.sum()
        if (total <= 0.0 || total.isNaN() || total.isInfinite()) {
            return GeoCoordinate(lats[0], lngs[0])
        }

        val half = total / 2.0
        var accumulated = 0.0
        for (i in segmentLengths.indices) {
            val seg = segmentLengths[i]
            if (accumulated + seg >= half && seg > 0.0) {
                val t = ((half - accumulated) / seg).coerceIn(0.0, 1.0)
                return GeoCoordinate(
                    latitude = lats[i] + (lats[i + 1] - lats[i]) * t,
                    longitude = lngs[i] + (lngs[i + 1] - lngs[i]) * t,
                )
            }
            accumulated += seg
        }
        return GeoCoordinate(lats[count - 1], lngs[count - 1])
    }
}
