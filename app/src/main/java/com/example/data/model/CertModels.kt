package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

val DEFAULT_ROLE_NAMES: List<String> = listOf(
    "Commander",
    "Team Lead",
    "Field Operator",
    "Tactical Medic",
    "K9 Unit",
)

const val DEFAULT_ALERT_BANNER_TITLE = "ACTIVE RESPONSE ALERT — ALL UNITS MONITOR MAP & COMMS"
const val DEFAULT_ALERT_BROADCAST_BODY = "ALL UNITS: Active Emergency Response Alert activated."
const val DEFAULT_ALERT_STAND_DOWN_BODY = "ALL UNITS: Emergency Response Alert stood down."

object RoleFormatter {
    private val legacyMap = mapOf(
        "COMMANDER" to ("Commander" to "CMD"),
        "TEAM_LEAD" to ("Team Lead" to "LEAD"),
        "OPERATOR" to ("Field Operator" to "OPS"),
        "MEDIC" to ("Tactical Medic" to "MED"),
        "K9" to ("K9 Unit" to "K9"),
    )

    fun displayName(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return "Field Operator"
        legacyMap[trimmed.uppercase()]?.let { return it.first }
        return trimmed.take(32)
    }

    fun badgeCode(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return "OPS"
        legacyMap[trimmed.uppercase()]?.let { return it.second }
        val normalized = displayName(trimmed)
        val words = normalized.split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            words.size >= 2 -> words.take(3).joinToString("") { it.first().uppercaseChar().toString() }
            else -> normalized.take(4).uppercase()
        }
    }
}

enum class UnitStatus(val displayName: String, val radioCode: String) {
    PATROLLING("On Patrol", "10-8"),
    RESPONDING("Responding", "CODE 3"),
    HOLDING("Holding", "10-6"),
    ALERT("Alert / Assist", "10-33"),
    OFF_DUTY("Standby", "10-7");

    companion object {
        fun fromRaw(raw: String?): UnitStatus =
            entries.firstOrNull { it.name == raw } ?: PATROLLING
    }
}

enum class ZonePriority(val displayName: String) {
    ROUTINE("Routine"),
    ELEVATED("Elevated"),
    CRITICAL("Critical");

    companion object {
        fun fromRaw(raw: String?): ZonePriority =
            entries.firstOrNull { it.name == raw } ?: ROUTINE
    }
}

enum class ZoneStatus(val displayName: String) {
    ACTIVE("Active"),
    CLEARED("Cleared"),
    STANDBY("Standby");

    companion object {
        fun fromRaw(raw: String?): ZoneStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class ZoneShapeType(val displayName: String) {
    CIRCLE("Radius Sector"),
    POLYGON("Custom Perimeter"),
    ROUTE("Patrol Route");

    companion object {
        fun fromRaw(raw: String?): ZoneShapeType =
            entries.firstOrNull { it.name == raw } ?: CIRCLE
    }
}

data class ZoneColorOption(
    val hex: String,
    val label: String,
)

val ZONE_COLOR_OPTIONS: List<ZoneColorOption> = listOf(
    ZoneColorOption("#38BDF8", "Cyan"),
    ZoneColorOption("#2563EB", "Cobalt"),
    ZoneColorOption("#14B8A6", "Teal"),
    ZoneColorOption("#10B981", "Emerald"),
    ZoneColorOption("#84CC16", "Lime"),
    ZoneColorOption("#EAB308", "Yellow"),
    ZoneColorOption("#F59E0B", "Amber"),
    ZoneColorOption("#F97316", "Orange"),
    ZoneColorOption("#EF4444", "Crimson"),
    ZoneColorOption("#EC4899", "Magenta"),
    ZoneColorOption("#A855F7", "Violet"),
    ZoneColorOption("#F8FAFC", "White"),
)

enum class MessageType(val displayName: String) {
    TEXT("Radio"),
    STATUS_UPDATE("Status"),
    ALERT("Priority Alert"),
    CHECK_IN("GPS Check-In");

    companion object {
        fun fromRaw(raw: String?): MessageType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

@Keep
@IgnoreExtraProperties
data class RadioCodePreset(
    val code: String = "",
    val label: String = "",
    val type: String = MessageType.TEXT.name,
) {
    val parsedType: MessageType get() = MessageType.fromRaw(type)

    fun chipLabel(): String = when {
        code.isBlank() -> label
        label.isBlank() -> code
        else -> "$code · $label"
    }

    fun transmitBody(): String = when {
        code.isBlank() -> label
        label.isBlank() -> code
        label.contains(code, ignoreCase = true) -> label
        else -> "$code — $label"
    }
}

@Keep
@IgnoreExtraProperties
data class AlertPreset(
    val code: String = "",
    val title: String = "",
    val message: String = "",
) {
    fun bannerText(): String = when {
        code.isBlank() -> title
        title.isBlank() -> code
        else -> "$code · $title"
    }
}

val DEFAULT_QUICK_RADIO_CODES: List<RadioCodePreset> = listOf(
    RadioCodePreset("10-4", "Copy / Acknowledged", MessageType.TEXT.name),
    RadioCodePreset("10-98", "Perimeter Clear", MessageType.STATUS_UPDATE.name),
    RadioCodePreset("10-97", "Arrived at Sector", MessageType.STATUS_UPDATE.name),
    RadioCodePreset("10-6", "Hold Position", MessageType.STATUS_UPDATE.name),
    RadioCodePreset("10-33", "Request Backup", MessageType.ALERT.name),
)

val DEFAULT_ALERT_PRESETS: List<AlertPreset> = listOf(
    AlertPreset(
        code = "10-33",
        title = "Officer Needs Assistance",
        message = "10-33: Officer needs immediate assistance — all units respond.",
    ),
    AlertPreset(
        code = "CODE-9",
        title = "Facility Lockdown",
        message = "CODE-9: Lockdown initiated — secure all gates and hold perimeters.",
    ),
    AlertPreset(
        code = "10-52",
        title = "Medical Emergency",
        message = "10-52: Tactical medic and support requested immediately.",
    ),
    AlertPreset(
        code = "BREACH",
        title = "Perimeter Breach",
        message = "ALERT: Perimeter breach reported — intercept and contain sector.",
    ),
)

data class TacticalCodesConfig(
    val statusCodes: Map<String, String> = UnitStatus.entries.associate { it.name to it.radioCode },
    val statusLabels: Map<String, String> = UnitStatus.entries.associate { it.name to it.displayName },
    val quickRadioCodes: List<RadioCodePreset> = DEFAULT_QUICK_RADIO_CODES,
    val alertBannerTitle: String = DEFAULT_ALERT_BANNER_TITLE,
    val alertBroadcastBody: String = DEFAULT_ALERT_BROADCAST_BODY,
    val alertStandDownBody: String = DEFAULT_ALERT_STAND_DOWN_BODY,
    val alertPresets: List<AlertPreset> = DEFAULT_ALERT_PRESETS,
) {
    fun codeFor(status: UnitStatus): String =
        statusCodes[status.name]?.trim()?.takeIf { it.isNotEmpty() } ?: status.radioCode

    fun labelFor(status: UnitStatus): String =
        statusLabels[status.name]?.trim()?.takeIf { it.isNotEmpty() } ?: status.displayName
}

@Keep
@IgnoreExtraProperties
data class OperatorProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "",
    val displayName: String = "",
    val role: String = "Field Operator",
    val customRoles: List<String> = emptyList(),
    val statusCodes: Map<String, String> = emptyMap(),
    val statusLabels: Map<String, String> = emptyMap(),
    val quickRadioCodes: List<RadioCodePreset> = emptyList(),
    val alertBannerTitle: String? = null,
    val alertBroadcastBody: String? = null,
    val alertStandDownBody: String? = null,
    val alertPresets: List<AlertPreset> = emptyList(),
    val activeOperationId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val roleDisplayName: String get() = RoleFormatter.displayName(role)
    val roleBadgeCode: String get() = RoleFormatter.badgeCode(role)
    val resolvedRolePresets: List<String>
        get() = customRoles
            .map { RoleFormatter.displayName(it) }
            .filter { it.length in 2..32 }
            .distinct()
            .ifEmpty { DEFAULT_ROLE_NAMES }

    fun toTacticalCodesConfig(): TacticalCodesConfig {
        val mergedCodes = UnitStatus.entries.associate { st ->
            st.name to (statusCodes[st.name]?.trim()?.takeIf { it.isNotEmpty() } ?: st.radioCode)
        }
        val mergedLabels = UnitStatus.entries.associate { st ->
            st.name to (statusLabels[st.name]?.trim()?.takeIf { it.isNotEmpty() } ?: st.displayName)
        }
        val validQuick = quickRadioCodes.filter { it.code.isNotBlank() && it.label.isNotBlank() }
            .ifEmpty { DEFAULT_QUICK_RADIO_CODES }
        val validAlerts = alertPresets.filter { it.code.isNotBlank() && it.title.length >= 2 && it.message.length >= 2 }
            .ifEmpty { DEFAULT_ALERT_PRESETS }
        return TacticalCodesConfig(
            statusCodes = mergedCodes,
            statusLabels = mergedLabels,
            quickRadioCodes = validQuick,
            alertBannerTitle = alertBannerTitle?.trim()?.takeIf { it.length >= 2 } ?: DEFAULT_ALERT_BANNER_TITLE,
            alertBroadcastBody = alertBroadcastBody?.trim()?.takeIf { it.length >= 2 } ?: DEFAULT_ALERT_BROADCAST_BODY,
            alertStandDownBody = alertStandDownBody?.trim()?.takeIf { it.length >= 2 } ?: DEFAULT_ALERT_STAND_DOWN_BODY,
            alertPresets = validAlerts,
        )
    }
}

@Keep
@IgnoreExtraProperties
data class MemberRights(
    val canManageZones: Boolean = true,
    val canTriggerAlerts: Boolean = true,
    val canSendComms: Boolean = true,
    val canEditCodes: Boolean = false,
    val canManageTeams: Boolean = false,
) {
    fun accessTierLabel(): String = when {
        canManageTeams && canEditCodes && canManageZones && canTriggerAlerts && canSendComms -> "Co-Admin"
        !canManageZones && !canTriggerAlerts && !canSendComms && !canEditCodes && !canManageTeams -> "Restricted"
        canManageZones && canTriggerAlerts && canSendComms && !canEditCodes && !canManageTeams -> "Standard"
        else -> "Custom"
    }

    fun toFirestoreMap(): Map<String, Boolean> = mapOf(
        "canManageZones" to canManageZones,
        "canTriggerAlerts" to canTriggerAlerts,
        "canSendComms" to canSendComms,
        "canEditCodes" to canEditCodes,
        "canManageTeams" to canManageTeams,
    )

    companion object {
        val COMMANDER_FULL = MemberRights(
            canManageZones = true,
            canTriggerAlerts = true,
            canSendComms = true,
            canEditCodes = true,
            canManageTeams = true,
        )
        val CO_ADMIN_PRESET = COMMANDER_FULL
        val STANDARD_PRESET = MemberRights()
        val RESTRICTED_PRESET = MemberRights(
            canManageZones = false,
            canTriggerAlerts = false,
            canSendComms = false,
            canEditCodes = false,
            canManageTeams = false,
        )
    }
}

@Keep
@IgnoreExtraProperties
data class Operation(
    @DocumentId val id: String = "",
    val name: String = "",
    val joinCode: String = "",
    val commanderUid: String = "",
    val memberUids: List<String> = emptyList(),
    val memberPermissions: Map<String, MemberRights> = emptyMap(),
    val squadNames: List<String> = listOf("Alpha Squad", "Bravo Squad", "Perimeter Unit"),
    val roleNames: List<String> = emptyList(),
    val statusCodes: Map<String, String> = emptyMap(),
    val statusLabels: Map<String, String> = emptyMap(),
    val quickRadioCodes: List<RadioCodePreset> = emptyList(),
    val alertBannerTitle: String? = null,
    val alertBroadcastBody: String? = null,
    val alertStandDownBody: String? = null,
    val alertPresets: List<AlertPreset> = emptyList(),
    val activeAlert: Boolean = false,
    val activeAlertLabel: String? = null,
    val centerLat: Double = 37.7749,
    val centerLng: Double = -122.4194,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun rightsFor(uid: String): MemberRights =
        if (uid == commanderUid) MemberRights.COMMANDER_FULL
        else memberPermissions[uid] ?: MemberRights.STANDARD_PRESET

    val resolvedRoleNames: List<String>
        get() = roleNames
            .map { RoleFormatter.displayName(it) }
            .filter { it.length in 2..32 }
            .distinct()
            .ifEmpty { DEFAULT_ROLE_NAMES }

    fun toTacticalCodesConfig(): TacticalCodesConfig {
        val mergedCodes = UnitStatus.entries.associate { st ->
            st.name to (statusCodes[st.name]?.trim()?.takeIf { it.isNotEmpty() } ?: st.radioCode)
        }
        val mergedLabels = UnitStatus.entries.associate { st ->
            st.name to (statusLabels[st.name]?.trim()?.takeIf { it.isNotEmpty() } ?: st.displayName)
        }
        val validQuick = quickRadioCodes.filter { it.code.isNotBlank() && it.label.isNotBlank() }
            .ifEmpty { DEFAULT_QUICK_RADIO_CODES }
        val validAlerts = alertPresets.filter { it.code.isNotBlank() && it.title.length >= 2 && it.message.length >= 2 }
            .ifEmpty { DEFAULT_ALERT_PRESETS }
        return TacticalCodesConfig(
            statusCodes = mergedCodes,
            statusLabels = mergedLabels,
            quickRadioCodes = validQuick,
            alertBannerTitle = alertBannerTitle?.trim()?.takeIf { it.length >= 2 } ?: DEFAULT_ALERT_BANNER_TITLE,
            alertBroadcastBody = alertBroadcastBody?.trim()?.takeIf { it.length >= 2 } ?: DEFAULT_ALERT_BROADCAST_BODY,
            alertStandDownBody = alertStandDownBody?.trim()?.takeIf { it.length >= 2 } ?: DEFAULT_ALERT_STAND_DOWN_BODY,
            alertPresets = validAlerts,
        )
    }
}

@Keep
@IgnoreExtraProperties
data class FieldUnit(
    @DocumentId val id: String = "",
    val userId: String = "",
    val operationId: String = "",
    val memberUids: List<String> = emptyList(),
    val callsign: String = "",
    val squadName: String = "Alpha Squad",
    val role: String = "Field Operator",
    val status: String = UnitStatus.PATROLLING.name,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val headingDegrees: Double = 0.0,
    val speedMps: Double = 0.0,
    val batteryPercent: Long = 100L,
    val assignedZoneId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val roleDisplayName: String get() = RoleFormatter.displayName(role)
    val roleBadgeCode: String get() = RoleFormatter.badgeCode(role)
    val parsedStatus: UnitStatus get() = UnitStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class PatrolZone(
    @DocumentId val id: String = "",
    val operationId: String = "",
    val createdByUid: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val assignedTeam: String = "Alpha Squad",
    val priority: String = ZonePriority.ROUTINE.name,
    val zoneStatus: String = ZoneStatus.ACTIVE.name,
    val shapeType: String = ZoneShapeType.CIRCLE.name,
    val centerLat: Double = 0.0,
    val centerLng: Double = 0.0,
    val radiusMeters: Double = 200.0,
    val polygonLats: List<Double> = emptyList(),
    val polygonLngs: List<Double> = emptyList(),
    val colorHex: String = "#38BDF8",
    val instructions: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedPriority: ZonePriority get() = ZonePriority.fromRaw(priority)
    val parsedZoneStatus: ZoneStatus get() = ZoneStatus.fromRaw(zoneStatus)
    val parsedShapeType: ZoneShapeType get() = ZoneShapeType.fromRaw(shapeType)
}

@Keep
@IgnoreExtraProperties
data class CommsMessage(
    @DocumentId val id: String = "",
    val operationId: String = "",
    val senderUid: String = "",
    val senderCallsign: String = "",
    val senderSquad: String = "",
    val targetChannel: String = "ALL HANDS",
    val messageType: String = MessageType.TEXT.name,
    val body: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val parsedType: MessageType get() = MessageType.fromRaw(messageType)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
