package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.CommsMessage
import com.example.data.model.DEFAULT_ALERT_BANNER_TITLE
import com.example.data.model.DEFAULT_ALERT_BROADCAST_BODY
import com.example.data.model.DEFAULT_ALERT_PRESETS
import com.example.data.model.DEFAULT_ALERT_STAND_DOWN_BODY
import com.example.data.model.DEFAULT_QUICK_RADIO_CODES
import com.example.data.model.DEFAULT_ROLE_NAMES
import com.example.data.model.FieldUnit
import com.example.data.model.MemberRights
import com.example.data.model.MessageType
import com.example.data.model.Operation
import com.example.data.model.OperatorProfile
import com.example.data.model.PatrolZone
import com.example.data.model.RoleFormatter
import com.example.data.model.TacticalCodesConfig
import com.example.data.model.UnitStatus
import com.example.data.model.ZonePriority
import com.example.data.model.ZoneShapeType
import com.example.data.model.ZoneStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class CertRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in with Google before accessing Firestore." }
        return uid
    }

    private fun <T> Flow<T>.wrapSnapshotErrors(
        operationType: OperationType,
        path: String,
        expectedUid: String,
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- OPERATOR PROFILE ---

    fun observeOperatorProfile(userId: String): Flow<OperatorProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile observation." }
        val docPath = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            OperatorProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .wrapSnapshotErrors(OperationType.GET, docPath, uid)
        )
    }

    private fun sanitizeRoleList(roles: List<String>): List<String> {
        return roles
            .map { RoleFormatter.displayName(it).trim().take(32) }
            .filter { it.length in 2..32 }
            .distinct()
            .take(16)
            .ifEmpty { DEFAULT_ROLE_NAMES }
    }

    private fun sanitizeTacticalConfigPayload(config: TacticalCodesConfig): Map<String, Any> {
        val statusCodes = UnitStatus.entries.associate { st ->
            st.name to (config.statusCodes[st.name]?.trim()?.take(20)?.ifEmpty { st.radioCode } ?: st.radioCode)
        }
        val statusLabels = UnitStatus.entries.associate { st ->
            st.name to (config.statusLabels[st.name]?.trim()?.take(28)?.ifEmpty { st.displayName } ?: st.displayName)
        }
        val quickRadio = config.quickRadioCodes
            .mapNotNull { item ->
                val code = item.code.trim().take(20)
                val label = item.label.trim().take(48)
                if (code.isEmpty() || label.isEmpty()) null
                else mapOf(
                    "code" to code,
                    "label" to label,
                    "type" to MessageType.fromRaw(item.type).name,
                )
            }
            .take(24)
            .ifEmpty {
                DEFAULT_QUICK_RADIO_CODES.map {
                    mapOf("code" to it.code, "label" to it.label, "type" to it.type)
                }
            }
        val alerts = config.alertPresets
            .mapNotNull { preset ->
                val code = preset.code.trim().take(20)
                val title = preset.title.trim().take(48)
                val message = preset.message.trim().take(300)
                if (code.isEmpty() || title.length < 2 || message.length < 2) null
                else mapOf(
                    "code" to code,
                    "title" to title,
                    "message" to message,
                )
            }
            .take(16)
            .ifEmpty {
                DEFAULT_ALERT_PRESETS.map {
                    mapOf("code" to it.code, "title" to it.title, "message" to it.message)
                }
            }
        val banner = config.alertBannerTitle.trim().take(120)
            .let { if (it.length >= 2) it else DEFAULT_ALERT_BANNER_TITLE }
        val broadcast = config.alertBroadcastBody.trim().take(300)
            .let { if (it.length >= 2) it else DEFAULT_ALERT_BROADCAST_BODY }
        val standDown = config.alertStandDownBody.trim().take(300)
            .let { if (it.length >= 2) it else DEFAULT_ALERT_STAND_DOWN_BODY }

        return mapOf(
            "statusCodes" to statusCodes,
            "statusLabels" to statusLabels,
            "quickRadioCodes" to quickRadio,
            "alertBannerTitle" to banner,
            "alertBroadcastBody" to broadcast,
            "alertStandDownBody" to standDown,
            "alertPresets" to alerts,
        )
    }

    suspend fun saveProfileTacticalCodes(
        callsign: String,
        displayName: String,
        role: String,
        customRoles: List<String>,
        config: TacticalCodesConfig,
    ): Result<Unit> {
        val cleanCallsign = callsign.trim().take(24).let { if (it.length >= 2) it else "UNIT-1" }
        val cleanName = displayName.trim().take(40).ifEmpty { "Operator" }
        val cleanRole = role.trim().take(32).let { if (it.length >= 2) it else "Field Operator" }
        val cleanCustomRoles = sanitizeRoleList(customRoles)
        val configPayload = sanitizeTacticalConfigPayload(config)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                updates.putAll(configPayload)
                docRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "callsign" to cleanCallsign,
                    "displayName" to cleanName,
                    "role" to cleanRole,
                    "customRoles" to cleanCustomRoles,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                payload.putAll(configPayload)
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertOperatorProfile(
        callsign: String,
        displayName: String,
        role: String,
        customRoles: List<String>? = null,
        activeOperationId: String? = null,
    ): Result<Unit> {
        val cleanCallsign = callsign.trim().take(24)
        val cleanName = displayName.trim().take(40).ifEmpty { "Operator" }
        val cleanRole = role.trim().take(32)
        val cleanCustomRoles = customRoles?.let(::sanitizeRoleList)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            require(cleanCallsign.length in 2..24) { "Callsign must be between 2 and 24 characters." }
            require(cleanRole.length in 2..32) { "Role name must be between 2 and 32 characters." }
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "callsign" to cleanCallsign,
                    "displayName" to cleanName,
                    "role" to cleanRole,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (cleanCustomRoles != null) {
                    updates["customRoles"] = cleanCustomRoles
                }
                if (!activeOperationId.isNullOrBlank()) {
                    updates["activeOperationId"] = activeOperationId
                }
                docRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "callsign" to cleanCallsign,
                    "displayName" to cleanName,
                    "role" to cleanRole,
                    "customRoles" to cleanCustomRoles,
                    "activeOperationId" to activeOperationId?.takeIf { it.isNotBlank() },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setActiveOperationId(operationId: String?): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            if (operationId.isNullOrBlank()) {
                docRef.update(
                    mapOf(
                        "activeOperationId" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "activeOperationId" to operationId,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- OPERATIONS ---

    fun observeOperations(userId: String): Flow<List<Operation>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user operations query." }
        val path = "operations"
        emitAll(
            db.collection("operations")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Operation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .wrapSnapshotErrors(OperationType.LIST, path, uid)
        )
    }

    fun observeOperation(operationId: String): Flow<Operation?> = flow {
        val uid = requireUserId()
        require(operationId.isNotBlank()) { "Operation ID cannot be blank" }
        val path = "operations/$operationId"
        emitAll(
            db.collection("operations").document(operationId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            Operation::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .wrapSnapshotErrors(OperationType.GET, path, uid)
        )
    }

    suspend fun createOperation(
        name: String,
        squadNames: List<String>,
        centerLat: Double,
        centerLng: Double,
        profile: OperatorProfile,
        initialLat: Double,
        initialLng: Double,
    ): Result<String> {
        val cleanName = name.trim().take(60)
        val cleanSquads = squadNames
            .map { it.trim().take(32) }
            .filter { it.length >= 2 }
            .distinct()
            .take(12)
            .ifEmpty { listOf("Alpha Squad", "Bravo Squad", "Perimeter Unit") }

        var opPath = "operations"
        return try {
            val uid = requireUserId()
            require(cleanName.length in 3..60) { "Operation name must be 3 to 60 characters." }

            val opRef = db.collection("operations").document()
            opPath = opRef.path
            val joinCode = generateJoinCode()

            val cleanRoles = sanitizeRoleList(profile.resolvedRolePresets)
            val cleanUnitRole = profile.role.trim().take(32).let {
                if (it.length >= 2) it else "Field Operator"
            }
            val tacticalPayload = sanitizeTacticalConfigPayload(profile.toTacticalCodesConfig())

            val opPayload = mutableMapOf<String, Any>(
                "name" to cleanName,
                "joinCode" to joinCode,
                "commanderUid" to uid,
                "memberUids" to listOf(uid),
                "squadNames" to cleanSquads,
                "roleNames" to cleanRoles,
                "activeAlert" to false,
                "centerLat" to centerLat.coerceIn(-90.0, 90.0),
                "centerLng" to centerLng.coerceIn(-180.0, 180.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).apply {
                putAll(tacticalPayload)
            }
            opRef.set(opPayload).await()

            val invitePayload = mapOf(
                "joinCode" to joinCode,
                "operationId" to opRef.id,
                "operationName" to cleanName,
                "commanderUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            db.collection("operation_invites").document(joinCode).set(invitePayload).await()

            // Create initial field unit entry for the commander
            val cleanCallsign = profile.callsign.trim().take(24).let { if (it.length >= 2) it else "CMD-1" }
            val unitPayload = mapOf(
                "userId" to uid,
                "operationId" to opRef.id,
                "memberUids" to listOf(uid),
                "callsign" to cleanCallsign,
                "squadName" to cleanSquads.first(),
                "role" to cleanUnitRole,
                "status" to UnitStatus.PATROLLING.name,
                "latitude" to initialLat.coerceIn(-90.0, 90.0),
                "longitude" to initialLng.coerceIn(-180.0, 180.0),
                "accuracyMeters" to 10.0,
                "headingDegrees" to 0.0,
                "speedMps" to 0.0,
                "batteryPercent" to 100L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            opRef.collection("units").document(uid).set(unitPayload).await()

            setActiveOperationId(opRef.id)
            Result.success(opRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, opPath)
            Result.failure(e)
        }
    }

    suspend fun joinOperationByCode(
        rawCode: String,
        profile: OperatorProfile,
        initialLat: Double,
        initialLng: Double,
    ): Result<String> {
        val joinCode = rawCode.trim().uppercase()
        var path = "operation_invites/$joinCode"
        return try {
            val uid = requireUserId()
            require(joinCode.matches(Regex("^[A-Z0-9]{6}$"))) {
                "Join code must be 6 uppercase letters or digits."
            }

            val inviteDoc = db.collection("operation_invites").document(joinCode).get().await()
            if (!inviteDoc.exists()) {
                return Result.failure(IllegalArgumentException("No operation found for code $joinCode."))
            }
            val operationId = inviteDoc.getString("operationId")
                ?: return Result.failure(IllegalStateException("Invite missing operation ID."))

            path = "operations/$operationId"
            val opRef = db.collection("operations").document(operationId)

            val alreadyJoined = db.collection("operations")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
                .documents
                .any { it.id == operationId }

            if (!alreadyJoined) {
                opRef.update(
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            val opSnap = opRef.get().await()
            val op = opSnap.toObject(Operation::class.java)
                ?: return Result.failure(IllegalStateException("Failed to load operation."))

            val unitRef = opRef.collection("units").document(uid)
            val existingUnit = unitRef.get().await()
            val squad = op.squadNames.firstOrNull()?.trim()?.take(32)?.let {
                if (it.length >= 2) it else "Alpha Squad"
            } ?: "Alpha Squad"
            val cleanUnitRole = profile.role.trim().take(32).let {
                if (it.length >= 2) it else "Field Operator"
            }
            val cleanCallsign = profile.callsign.trim().take(24).let {
                if (it.length >= 2) it else "UNIT-1"
            }
            if (!existingUnit.exists()) {
                unitRef.set(
                    mapOf(
                        "userId" to uid,
                        "operationId" to operationId,
                        "memberUids" to op.memberUids,
                        "callsign" to cleanCallsign,
                        "squadName" to squad,
                        "role" to cleanUnitRole,
                        "status" to UnitStatus.PATROLLING.name,
                        "latitude" to initialLat.coerceIn(-90.0, 90.0),
                        "longitude" to initialLng.coerceIn(-180.0, 180.0),
                        "accuracyMeters" to 10.0,
                        "headingDegrees" to 0.0,
                        "speedMps" to 0.0,
                        "batteryPercent" to 100L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                unitRef.update(
                    mapOf(
                        "memberUids" to op.memberUids,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            setActiveOperationId(operationId)
            Result.success(operationId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleOperationAlert(
        operationId: String,
        activeAlert: Boolean,
        activeAlertLabel: String? = null,
    ): Result<Unit> {
        val path = "operations/$operationId"
        return try {
            requireUserId()
            val cleanLabel = activeAlertLabel?.trim()?.take(120)?.ifBlank { null }
            val updates = mutableMapOf<String, Any>(
                "activeAlert" to activeAlert,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (activeAlert && cleanLabel != null) {
                updates["activeAlertLabel"] = cleanLabel
            } else {
                updates["activeAlertLabel"] = FieldValue.delete()
            }
            db.collection("operations").document(operationId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOperationTacticalCodes(
        operationId: String,
        config: TacticalCodesConfig,
    ): Result<Unit> {
        val path = "operations/$operationId"
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            updates.putAll(sanitizeTacticalConfigPayload(config))
            db.collection("operations").document(operationId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addSquadToOperation(operationId: String, squadName: String): Result<Unit> {
        val cleanSquad = squadName.trim().take(32)
        val path = "operations/$operationId"
        return try {
            requireUserId()
            require(cleanSquad.length in 2..32) { "Team name must be 2 to 32 characters." }
            val opRef = db.collection("operations").document(operationId)
            val op = opRef.get().await().toObject(Operation::class.java)
                ?: return Result.failure(IllegalStateException("Operation not found."))
            if (op.squadNames.any { it.equals(cleanSquad, ignoreCase = true) }) {
                return Result.failure(IllegalArgumentException("Team '$cleanSquad' already exists."))
            }
            if (op.squadNames.size >= 12) {
                return Result.failure(IllegalStateException("Maximum of 12 teams per operation reached."))
            }
            opRef.update(
                mapOf(
                    "squadNames" to (op.squadNames + cleanSquad).take(12),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOperationRoleNames(
        operationId: String,
        roleNames: List<String>,
    ): Result<Unit> {
        val cleanRoles = sanitizeRoleList(roleNames)
        val path = "operations/$operationId"
        return try {
            requireUserId()
            db.collection("operations").document(operationId).update(
                mapOf(
                    "roleNames" to cleanRoles,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemberRights(
        operationId: String,
        targetUid: String,
        rights: MemberRights,
    ): Result<Unit> {
        val path = "operations/$operationId"
        return try {
            val uid = requireUserId()
            require(targetUid.isNotBlank()) { "Member ID cannot be blank." }
            require(targetUid != uid) { "Operation commander always holds full rights." }
            db.collection("operations").document(operationId).update(
                mapOf(
                    "memberPermissions.$targetUid" to rights.toFirestoreMap(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeMemberFromOperation(
        operationId: String,
        targetUid: String,
    ): Result<Unit> {
        val path = "operations/$operationId"
        return try {
            val uid = requireUserId()
            require(targetUid.isNotBlank()) { "Member ID cannot be blank." }
            require(targetUid != uid) { "Commander cannot remove themselves; delete the operation instead." }
            val opRef = db.collection("operations").document(operationId)
            val opSnap = opRef.get().await()
            val op = opSnap.toObject(Operation::class.java)
                ?: return Result.failure(IllegalStateException("Operation not found."))
            require(op.commanderUid == uid) { "Only the operation commander can remove members." }

            val unitRef = opRef.collection("units").document(targetUid)
            val unitSnap = unitRef.get().await()
            if (unitSnap.exists()) {
                unitRef.delete().await()
            }

            val updatedMembers = op.memberUids.filter { it != targetUid }
                .ifEmpty { listOf(op.commanderUid) }
            val updatedPerms = op.memberPermissions
                .filterKeys { it != targetUid && it in updatedMembers }
                .mapValues { (_, memberRights) -> memberRights.toFirestoreMap() }

            opRef.update(
                mapOf(
                    "memberUids" to updatedMembers,
                    "memberPermissions" to updatedPerms,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveOperation(operationId: String): Result<Unit> {
        val path = "operations/$operationId"
        return try {
            val uid = requireUserId()
            val profileSnap = db.collection("users").document(uid).get().await()
            if (profileSnap.getString("activeOperationId") == operationId) {
                setActiveOperationId(null)
            }
            val opRef = db.collection("operations").document(operationId)
            val unitRef = opRef.collection("units").document(uid)
            val unitSnap = unitRef.get().await()
            if (unitSnap.exists()) {
                unitRef.delete().await()
            }
            opRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteOperation(operationId: String): Result<Unit> {
        val path = "operations/$operationId"
        return try {
            val uid = requireUserId()
            val opRef = db.collection("operations").document(operationId)
            val opSnap = opRef.get().await()
            if (!opSnap.exists()) {
                val profileSnap = db.collection("users").document(uid).get().await()
                if (profileSnap.getString("activeOperationId") == operationId) {
                    setActiveOperationId(null)
                }
                return Result.success(Unit)
            }

            val op = opSnap.toObject(Operation::class.java)
                ?: return Result.failure(IllegalStateException("Failed to read operation metadata."))
            require(op.commanderUid == uid) {
                "Only the operation commander can permanently delete this operation."
            }

            // Clear activeOperationId BEFORE deleting so active operation/subcollection listeners detach cleanly
            val profileSnap = db.collection("users").document(uid).get().await()
            if (profileSnap.getString("activeOperationId") == operationId) {
                setActiveOperationId(null)
            }

            // Delete subcollections BEFORE deleting the parent operation so isOperationCommander(operationId) holds
            val unitRefs = opRef.collection("units")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
                .documents
                .map { it.reference }
            val zoneRefs = opRef.collection("zones")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
                .documents
                .map { it.reference }
            val messageRefs = opRef.collection("messages")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
                .documents
                .map { it.reference }

            val childRefs = unitRefs + zoneRefs + messageRefs
            for (chunk in childRefs.chunked(450)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }

            if (op.joinCode.isNotBlank()) {
                val inviteRef = db.collection("operation_invites").document(op.joinCode)
                val inviteSnap = inviteRef.get().await()
                if (inviteSnap.exists()) {
                    inviteRef.delete().await()
                }
            }

            opRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- LIVE FIELD UNITS ---

    fun observeUnits(operationId: String, userId: String): Flow<List<FieldUnit>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user units observation." }
        val path = "operations/$operationId/units"
        emitAll(
            db.collection("operations").document(operationId)
                .collection("units")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FieldUnit::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.callsign }
                }
                .wrapSnapshotErrors(OperationType.LIST, path, uid)
        )
    }

    suspend fun upsertMyUnitTelemetry(
        operationId: String,
        memberUids: List<String>,
        callsign: String,
        squadName: String,
        role: String,
        status: UnitStatus,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        headingDegrees: Double,
        speedMps: Double,
        batteryPercent: Int,
        assignedZoneId: String?,
    ): Result<Unit> {
        var path = "operations/$operationId/units"
        return try {
            val uid = requireUserId()
            val cleanCallsign = callsign.trim().take(24).let { if (it.length >= 2) it else "UNIT-1" }
            val cleanSquad = squadName.trim().take(32).let { if (it.length >= 2) it else "Alpha Squad" }
            val cleanRole = role.trim().take(32).let {
                if (it.length >= 2) it else "Field Operator"
            }
            val safeMembers = if (uid in memberUids) memberUids else (memberUids + uid).distinct()
            val docRef = db.collection("operations").document(operationId)
                .collection("units").document(uid)
            path = docRef.path

            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "memberUids" to safeMembers,
                    "callsign" to cleanCallsign,
                    "squadName" to cleanSquad,
                    "role" to cleanRole,
                    "status" to status.name,
                    "latitude" to latitude.coerceIn(-90.0, 90.0),
                    "longitude" to longitude.coerceIn(-180.0, 180.0),
                    "accuracyMeters" to accuracyMeters.coerceIn(0.0, 10000.0),
                    "headingDegrees" to headingDegrees.coerceIn(0.0, 360.0),
                    "speedMps" to speedMps.coerceIn(0.0, 200.0),
                    "batteryPercent" to batteryPercent.coerceIn(0, 100).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (!assignedZoneId.isNullOrBlank()) {
                    updates["assignedZoneId"] = assignedZoneId
                }
                docRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "operationId" to operationId,
                    "memberUids" to safeMembers,
                    "callsign" to cleanCallsign,
                    "squadName" to cleanSquad,
                    "role" to cleanRole,
                    "status" to status.name,
                    "latitude" to latitude.coerceIn(-90.0, 90.0),
                    "longitude" to longitude.coerceIn(-180.0, 180.0),
                    "accuracyMeters" to accuracyMeters.coerceIn(0.0, 10000.0),
                    "headingDegrees" to headingDegrees.coerceIn(0.0, 360.0),
                    "speedMps" to speedMps.coerceIn(0.0, 200.0),
                    "batteryPercent" to batteryPercent.coerceIn(0, 100).toLong(),
                    "assignedZoneId" to assignedZoneId?.takeIf { it.isNotBlank() },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun assignUnitDetails(
        operationId: String,
        targetUid: String,
        squadName: String,
        role: String,
        assignedZoneId: String?,
    ): Result<Unit> {
        val path = "operations/$operationId/units/$targetUid"
        return try {
            requireUserId()
            val cleanSquad = squadName.trim().take(32)
            val cleanRole = role.trim().take(32)
            require(cleanSquad.length in 2..32) { "Squad name must be 2 to 32 characters." }
            require(cleanRole.length in 2..32) { "Role name must be 2 to 32 characters." }
            val updates = mutableMapOf<String, Any>(
                "squadName" to cleanSquad,
                "role" to cleanRole,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (assignedZoneId.isNullOrBlank()) {
                updates["assignedZoneId"] = FieldValue.delete()
            } else {
                updates["assignedZoneId"] = assignedZoneId
            }
            db.document(path).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- PATROL ZONES ---

    fun observeZones(operationId: String, userId: String): Flow<List<PatrolZone>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user zones observation." }
        val path = "operations/$operationId/zones"
        emitAll(
            db.collection("operations").document(operationId)
                .collection("zones")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PatrolZone::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .wrapSnapshotErrors(OperationType.LIST, path, uid)
        )
    }

    suspend fun createPatrolZone(
        operationId: String,
        memberUids: List<String>,
        name: String,
        assignedTeam: String,
        priority: ZonePriority,
        shapeType: ZoneShapeType,
        centerLat: Double,
        centerLng: Double,
        radiusMeters: Double,
        polygonLats: List<Double>,
        polygonLngs: List<Double>,
        colorHex: String,
        instructions: String?,
    ): Result<Unit> {
        val cleanName = name.trim().take(48)
        val cleanTeam = assignedTeam.trim().take(32).ifBlank { "Alpha Squad" }
        val cleanInstr = instructions?.trim()?.take(300)?.ifBlank { null }
        var path = "operations/$operationId/zones"
        return try {
            val uid = requireUserId()
            require(cleanName.length in 2..48) { "Zone name must be 2 to 48 characters." }
            val safeMembers = if (uid in memberUids) memberUids else (memberUids + uid).distinct()
            val docRef = db.collection("operations").document(operationId)
                .collection("zones").document()
            path = docRef.path

            val safeLats = polygonLats.take(24).map { it.coerceIn(-90.0, 90.0) }
            val safeLngs = polygonLngs.take(safeLats.size).map { it.coerceIn(-180.0, 180.0) }
            when (shapeType) {
                ZoneShapeType.POLYGON -> require(safeLats.size >= 3) { "Polygon perimeter requires at least 3 corners." }
                ZoneShapeType.ROUTE -> require(safeLats.size >= 2) { "Patrol route requires at least 2 waypoints." }
                ZoneShapeType.CIRCLE -> Unit
            }
            val cleanColor = colorHex.trim().take(7).takeIf {
                Regex("^#[0-9A-Fa-f]{6}$").matches(it)
            } ?: "#38BDF8"

            val payload = mutableMapOf<String, Any?>(
                "operationId" to operationId,
                "createdByUid" to uid,
                "memberUids" to safeMembers,
                "name" to cleanName,
                "assignedTeam" to cleanTeam,
                "priority" to priority.name,
                "zoneStatus" to ZoneStatus.ACTIVE.name,
                "shapeType" to shapeType.name,
                "centerLat" to centerLat.coerceIn(-90.0, 90.0),
                "centerLng" to centerLng.coerceIn(-180.0, 180.0),
                "radiusMeters" to radiusMeters.coerceIn(10.0, 25000.0),
                "polygonLats" to safeLats,
                "polygonLngs" to safeLngs,
                "colorHex" to cleanColor,
                "instructions" to cleanInstr,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePatrolZoneAssignment(
        operationId: String,
        zoneId: String,
        assignedTeam: String,
        zoneStatus: ZoneStatus,
    ): Result<Unit> {
        val path = "operations/$operationId/zones/$zoneId"
        return try {
            requireUserId()
            val cleanTeam = assignedTeam.trim().take(32)
            require(cleanTeam.length in 2..32) { "Assigned team must be 2 to 32 characters." }
            db.document(path).update(
                mapOf(
                    "assignedTeam" to cleanTeam,
                    "zoneStatus" to zoneStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePatrolZoneGeometry(
        operationId: String,
        zoneId: String,
        shapeType: ZoneShapeType,
        centerLat: Double,
        centerLng: Double,
        radiusMeters: Double,
        polygonLats: List<Double>,
        polygonLngs: List<Double>,
    ): Result<Unit> {
        val path = "operations/$operationId/zones/$zoneId"
        return try {
            requireUserId()
            val safeLats = polygonLats.take(24).map { it.coerceIn(-90.0, 90.0) }
            val safeLngs = polygonLngs.take(safeLats.size).map { it.coerceIn(-180.0, 180.0) }
            when (shapeType) {
                ZoneShapeType.POLYGON -> require(safeLats.size >= 3) { "Polygon perimeter requires at least 3 corners." }
                ZoneShapeType.ROUTE -> require(safeLats.size >= 2) { "Patrol route requires at least 2 waypoints." }
                ZoneShapeType.CIRCLE -> Unit
            }
            db.document(path).update(
                mapOf(
                    "centerLat" to centerLat.coerceIn(-90.0, 90.0),
                    "centerLng" to centerLng.coerceIn(-180.0, 180.0),
                    "radiusMeters" to radiusMeters.coerceIn(10.0, 25000.0),
                    "polygonLats" to safeLats,
                    "polygonLngs" to safeLngs,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePatrolZone(operationId: String, zoneId: String): Result<Unit> {
        val path = "operations/$operationId/zones/$zoneId"
        return try {
            requireUserId()
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- TEAM COMMS MESSAGES ---

    fun observeMessages(operationId: String, userId: String): Flow<List<CommsMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user messages observation." }
        val path = "operations/$operationId/messages"
        emitAll(
            db.collection("operations").document(operationId)
                .collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CommsMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .wrapSnapshotErrors(OperationType.LIST, path, uid)
        )
    }

    suspend fun sendCommsMessage(
        operationId: String,
        memberUids: List<String>,
        senderCallsign: String,
        senderSquad: String,
        targetChannel: String,
        messageType: MessageType,
        body: String,
        latitude: Double? = null,
        longitude: Double? = null,
    ): Result<Unit> {
        val cleanBody = body.trim().take(500)
        var path = "operations/$operationId/messages"
        return try {
            val uid = requireUserId()
            require(cleanBody.isNotEmpty()) { "Message body cannot be empty." }
            val safeMembers = if (uid in memberUids) memberUids else (memberUids + uid).distinct()
            val docRef = db.collection("operations").document(operationId)
                .collection("messages").document()
            path = docRef.path

            val payload = mutableMapOf<String, Any?>(
                "operationId" to operationId,
                "senderUid" to uid,
                "senderCallsign" to senderCallsign.trim().take(24).let { if (it.length >= 2) it else "UNIT" },
                "senderSquad" to senderSquad.trim().take(32).let { if (it.length >= 2) it else "Alpha Squad" },
                "targetChannel" to targetChannel.trim().take(32).let { if (it.length >= 2) it else "ALL HANDS" },
                "messageType" to messageType.name,
                "body" to cleanBody,
                "latitude" to latitude?.coerceIn(-90.0, 90.0),
                "longitude" to longitude?.coerceIn(-180.0, 180.0),
                "memberUids" to safeMembers,
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- DENORMALIZED MEMBER SYNC ---

    suspend fun syncMemberUidsAcrossSubcollections(
        operationId: String,
        targetMemberUids: List<String>,
        units: List<FieldUnit>,
        zones: List<PatrolZone>,
        messages: List<CommsMessage>,
    ) {
        val uid = auth.currentUser?.uid ?: return
        if (uid !in targetMemberUids) return
        val opRef = db.collection("operations").document(operationId)
        val targetSet = targetMemberUids.toSet()

        try {
            val pendingRefs = buildList {
                units.forEach { unit ->
                    if (unit.id.isNotBlank() && unit.userId in targetSet && unit.memberUids.toSet() != targetSet) {
                        add(opRef.collection("units").document(unit.id))
                    }
                }
                zones.forEach { zone ->
                    if (zone.id.isNotBlank() && zone.memberUids.toSet() != targetSet) {
                        add(opRef.collection("zones").document(zone.id))
                    }
                }
                messages.take(100).forEach { msg ->
                    if (msg.id.isNotBlank() && msg.memberUids.toSet() != targetSet) {
                        add(opRef.collection("messages").document(msg.id))
                    }
                }
            }
            for (chunk in pendingRefs.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { ref -> batch.update(ref, "memberUids", targetMemberUids) }
                batch.commit().await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code != FirebaseFirestoreException.Code.NOT_FOUND) {
                handleFirestoreError(e, OperationType.UPDATE, "operations/$operationId/sync")
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "operations/$operationId/sync")
        }
    }

    private fun generateJoinCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString {
            repeat(6) {
                append(chars[Random.nextInt(chars.length)])
            }
        }
    }
}
