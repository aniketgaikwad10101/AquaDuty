package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class AquaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")

    private fun todayDateStr(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun makeDutyCode(dateStr: String, sequence: Long): String {
        val compact = dateStr.replace("-", "")
        return "AD-$compact-${sequence.toString().padStart(3, '0')}"
    }

    private fun makeId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(12)}"

    private fun generateInviteCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString {
            append("AQ")
            repeat(4) { append(chars.random()) }
        }
    }

    private fun <T> Flow<T>.logAndRethrow(op: OperationType, path: String, expectedUid: String): Flow<T> =
        this.catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val ex = fsError ?: (error as? Exception)
            if (ex != null && auth.currentUser?.uid == expectedUid) {
                handleFirestoreError(ex, op, path)
            }
            throw error
        }

    // --- STREAMS ---

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logAndRethrow(OperationType.GET, path, uid)
        )
    }

    fun observeUserRooms(uid: String): Flow<List<Room>> = flow {
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Room::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    fun observeRoomMembers(roomId: String, uid: String): Flow<List<RoomMember>> = flow {
        val path = "rooms/$roomId/members"
        emitAll(
            db.collection("rooms").document(roomId).collection("members")
                .snapshots()
                .map { snap ->
                    snap.toObjects(RoomMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    fun observeDuties(roomId: String, uid: String): Flow<List<Duty>> = flow {
        val path = "rooms/$roomId/duties"
        emitAll(
            db.collection("rooms").document(roomId).collection("duties")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(250)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Duty::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    fun observeApprovals(roomId: String, uid: String): Flow<List<ApprovalRecord>> = flow {
        val path = "rooms/$roomId/approvals"
        emitAll(
            db.collection("rooms").document(roomId).collection("approvals")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(300)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ApprovalRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    fun observeNotifications(roomId: String, uid: String): Flow<List<AquaNotification>> = flow {
        val path = "rooms/$roomId/notifications"
        emitAll(
            db.collection("rooms").document(roomId).collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AquaNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    fun observeActivityLogs(roomId: String, uid: String): Flow<List<ActivityLog>> = flow {
        val path = "rooms/$roomId/activityLogs"
        emitAll(
            db.collection("rooms").document(roomId).collection("activityLogs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(120)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ActivityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    // --- USER PROFILE ---

    suspend fun ensureUserProfile(
        displayName: String,
        email: String,
        photoUrl: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val ref = db.collection("users").document(uid)
        return try {
            val snap = ref.get().await()
            if (!snap.exists()) {
                val cleanName = displayName.trim().take(80).ifBlank { "Roommate" }
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanName,
                        "email" to email.take(120),
                        "mobileNumber" to "",
                        "photoUrl" to photoUrl.take(500),
                        "activeRoomId" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String,
        mobileNumber: String,
        activeRoom: Room? = null
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Name cannot be empty." }
            val cleanMobile = mobileNumber.trim().take(25)

            val batch = db.batch()
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "displayName" to cleanName,
                    "mobileNumber" to cleanMobile,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (activeRoom != null && activeRoom.id.isNotBlank()) {
                batch.update(
                    db.collection("rooms").document(activeRoom.id).collection("members").document(uid),
                    mapOf(
                        "displayName" to cleanName,
                        "mobileNumber" to cleanMobile,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}")
            Result.failure(e)
        }
    }

    suspend fun setActiveRoomId(roomId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).update(
                mapOf(
                    "activeRoomId" to roomId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}")
            Result.failure(e)
        }
    }

    // --- ROOM CREATION & JOINING ---

    suspend fun createRoom(
        roomName: String,
        displayName: String,
        mobileNumber: String,
        email: String,
        photoUrl: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val cleanRoomName = roomName.trim().take(60)
            require(cleanRoomName.length >= 2) { "Room name must be at least 2 characters." }
            val cleanDisplayName = displayName.trim().take(80).ifBlank { "Roommate" }
            val cleanMobile = mobileNumber.trim().take(25)

            val roomId = makeId("room")
            val inviteCode = generateInviteCode()
            val dutyId = makeId("duty")
            val dateStr = todayDateStr()

            val roomRef = db.collection("rooms").document(roomId)
            val inviteRef = db.collection("inviteCodes").document(inviteCode)
            val memberRef = roomRef.collection("members").document(uid)
            val userRef = db.collection("users").document(uid)

            ensureUserProfile(cleanDisplayName, email, photoUrl)

            // Batch 1: Create room + invite lookup + ADMIN member doc + update user profile
            val batch1 = db.batch()
            batch1.set(
                roomRef,
                mapOf(
                    "roomName" to cleanRoomName,
                    "inviteCode" to inviteCode,
                    "adminUid" to uid,
                    "memberUids" to listOf(uid),
                    "rotationOrder" to listOf(uid),
                    "currentDutyUid" to uid,
                    "currentDutyName" to cleanDisplayName,
                    "currentDutyId" to "",
                    "nextDutyUid" to uid,
                    "nextDutyName" to cleanDisplayName,
                    "approvalRule" to ApprovalRule.ALL.name,
                    "requiredApprovals" to 1L,
                    "reminderHour" to 8L,
                    "totalVerifiedDuties" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch1.set(
                inviteRef,
                mapOf(
                    "roomId" to roomId,
                    "roomName" to cleanRoomName,
                    "adminUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch1.set(
                memberRef,
                mapOf(
                    "uid" to uid,
                    "roomId" to roomId,
                    "displayName" to cleanDisplayName,
                    "email" to email.take(120),
                    "mobileNumber" to cleanMobile,
                    "photoUrl" to photoUrl.take(500),
                    "role" to MemberRole.ADMIN.name,
                    "status" to MemberStatus.ACTIVE.name,
                    "rotationPosition" to 1L,
                    "completedDuties" to 0L,
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch1.update(
                userRef,
                mapOf(
                    "displayName" to cleanDisplayName,
                    "email" to email.take(120),
                    "mobileNumber" to cleanMobile,
                    "photoUrl" to photoUrl.take(500),
                    "activeRoomId" to roomId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch1.commit().await()

            // Batch 2: Create initial water duty + notification + activity log
            val batch2 = db.batch()
            batch2.set(
                roomRef.collection("duties").document(dutyId),
                mapOf(
                    "dutyCode" to makeDutyCode(dateStr, 1L),
                    "roomId" to roomId,
                    "assignedUserId" to uid,
                    "assignedUserName" to cleanDisplayName,
                    "assignedUserMobile" to cleanMobile,
                    "dutyDate" to dateStr,
                    "status" to DutyStatus.ASSIGNED.name,
                    "approvedByUids" to emptyList<String>(),
                    "rejectedByUids" to emptyList<String>(),
                    "approvalsCount" to 0L,
                    "rejectionsCount" to 0L,
                    "requiredApprovals" to 1L,
                    "rejectionReason" to "",
                    "remarks" to "",
                    "nextAssignedUserId" to uid,
                    "nextAssignedUserName" to cleanDisplayName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch2.update(
                roomRef,
                mapOf(
                    "currentDutyId" to dutyId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch2.set(
                roomRef.collection("notifications").document(makeId("notif")),
                mapOf(
                    "roomId" to roomId,
                    "targetUid" to uid,
                    "actorUid" to uid,
                    "actorName" to cleanDisplayName,
                    "type" to NotificationType.DUTY_TODAY.name,
                    "title" to "Room created! Your duty is first",
                    "body" to "Share invite code $inviteCode with your roommates. Today's water duty is assigned to you.",
                    "readByUids" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch2.set(
                roomRef.collection("activityLogs").document(makeId("log")),
                mapOf(
                    "roomId" to roomId,
                    "actorUid" to uid,
                    "actorName" to cleanDisplayName,
                    "action" to "Room Created",
                    "details" to "Created room \"$cleanRoomName\" with invite code $inviteCode.",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch2.commit().await()

            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "rooms")
            Result.failure(e)
        }
    }

    suspend fun joinRoomByCode(
        rawCode: String,
        displayName: String,
        mobileNumber: String,
        email: String,
        photoUrl: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val code = rawCode.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "")
            require(code.length in 4..12) { "Enter a valid invite code (e.g. AQ7K9P)." }
            val cleanName = displayName.trim().take(80).ifBlank { "Roommate" }
            val cleanMobile = mobileNumber.trim().take(25)

            val inviteSnap = db.collection("inviteCodes").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Room code \"$code\" was not found."))
            }
            val roomId = inviteSnap.getString("roomId").orEmpty()
            val roomName = inviteSnap.getString("roomName").orEmpty()
            if (roomId.isBlank()) {
                return Result.failure(IllegalStateException("Invite code is corrupted."))
            }

            val roomRef = db.collection("rooms").document(roomId)
            val memberRef = roomRef.collection("members").document(uid)
            val userRef = db.collection("users").document(uid)

            val batch = db.batch()
            batch.update(
                roomRef,
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "rotationOrder" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                memberRef,
                mapOf(
                    "uid" to uid,
                    "roomId" to roomId,
                    "displayName" to cleanName,
                    "email" to email.take(120),
                    "mobileNumber" to cleanMobile,
                    "photoUrl" to photoUrl.take(500),
                    "role" to MemberRole.ROOMMATE.name,
                    "status" to MemberStatus.ACTIVE.name,
                    "rotationPosition" to 0L,
                    "completedDuties" to 0L,
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userRef,
                mapOf(
                    "displayName" to cleanName,
                    "mobileNumber" to cleanMobile,
                    "activeRoomId" to roomId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            // Post-join notification & audit log (caller is now a verified room member)
            val notifyBatch = db.batch()
            notifyBatch.set(
                roomRef.collection("notifications").document(makeId("notif")),
                mapOf(
                    "roomId" to roomId,
                    "targetUid" to "ALL",
                    "actorUid" to uid,
                    "actorName" to cleanName,
                    "type" to NotificationType.ROOM_UPDATE.name,
                    "title" to "$cleanName joined $roomName",
                    "body" to "Welcome to the room! Rotation order updated automatically.",
                    "readByUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            notifyBatch.set(
                roomRef.collection("activityLogs").document(makeId("log")),
                mapOf(
                    "roomId" to roomId,
                    "actorUid" to uid,
                    "actorName" to cleanName,
                    "action" to "Roommate Joined",
                    "details" to "$cleanName joined using code $code.",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            notifyBatch.commit().await()

            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "inviteCodes/${rawCode.trim()}")
            Result.failure(e)
        }
    }

    // --- ROTATION HELPERS ---

    fun orderedActiveMembers(room: Room, members: List<RoomMember>): List<RoomMember> {
        val activeMap = members.filter { it.parsedStatus == MemberStatus.ACTIVE }.associateBy { it.uid }
        val ordered = mutableListOf<RoomMember>()
        room.rotationOrder.forEach { uid ->
            activeMap[uid]?.let { if (ordered.none { m -> m.uid == it.uid }) ordered.add(it) }
        }
        activeMap.values.forEach { m ->
            if (ordered.none { it.uid == m.uid }) ordered.add(m)
        }
        return ordered
    }

    private fun pickNextPair(
        currentUid: String,
        orderedActive: List<RoomMember>
    ): Pair<RoomMember?, RoomMember?> {
        if (orderedActive.isEmpty()) return null to null
        val curIdx = orderedActive.indexOfFirst { it.uid == currentUid }.takeIf { it >= 0 } ?: 0
        val next = orderedActive[(curIdx + 1) % orderedActive.size]
        val afterNext = orderedActive[(curIdx + 2) % orderedActive.size]
        return next to afterNext
    }

    // --- WATER DUTY WORKFLOW ---

    suspend fun submitDutyCompletion(
        room: Room,
        duty: Duty,
        actorName: String,
        remarks: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(duty.assignedUserId == uid) { "Only the assigned roommate can mark this duty done." }
            check(duty.parsedStatus == DutyStatus.ASSIGNED || duty.parsedStatus == DutyStatus.REJECTED) {
                "This duty has already been submitted or verified."
            }
            val cleanRemarks = remarks.trim().take(300)
            val roomRef = db.collection("rooms").document(room.id)
            val dutyRef = roomRef.collection("duties").document(duty.id)

            val batch = db.batch()
            batch.update(
                dutyRef,
                mapOf(
                    "status" to DutyStatus.PENDING_VERIFICATION.name,
                    "submittedAt" to FieldValue.serverTimestamp(),
                    "approvedByUids" to emptyList<String>(),
                    "rejectedByUids" to emptyList<String>(),
                    "approvalsCount" to 0L,
                    "rejectionsCount" to 0L,
                    "rejectionReason" to "",
                    "remarks" to cleanRemarks,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                roomRef.collection("notifications").document(makeId("notif")),
                mapOf(
                    "roomId" to room.id,
                    "targetUid" to "ALL",
                    "actorUid" to uid,
                    "actorName" to actorName,
                    "type" to NotificationType.DUTY_SUBMITTED.name,
                    "title" to "$actorName filled water! Please verify",
                    "body" to "$actorName has completed today's water duty (${duty.dutyCode}). Open Verification to Accept or Reject.",
                    "readByUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                roomRef.collection("activityLogs").document(makeId("log")),
                mapOf(
                    "roomId" to room.id,
                    "actorUid" to uid,
                    "actorName" to actorName,
                    "action" to "Duty Submitted",
                    "details" to "$actorName marked duty ${duty.dutyCode} as completed." +
                        if (cleanRemarks.isNotBlank()) " Note: $cleanRemarks" else "",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/${room.id}/duties/${duty.id}")
            Result.failure(e)
        }
    }

    suspend fun approveDuty(
        room: Room,
        duty: Duty,
        members: List<RoomMember>,
        reviewerName: String
    ): Result<Boolean> {
        return try {
            val uid = requireUserId()
            check(duty.assignedUserId != uid) { "You cannot verify your own water duty." }
            check(duty.parsedStatus == DutyStatus.PENDING_VERIFICATION) { "Duty is no longer awaiting verification." }
            check(uid !in duty.approvedByUids && uid !in duty.rejectedByUids) { "You have already voted on this duty." }

            val orderedActive = orderedActiveMembers(room, members)
            val needed = room.computeRequiredApprovals(orderedActive.size)
            val newApprovals = (duty.approvedByUids + uid).distinct()
            val becomesVerified = newApprovals.size >= needed

            val roomRef = db.collection("rooms").document(room.id)
            val dutyRef = roomRef.collection("duties").document(duty.id)
            val approvalRef = roomRef.collection("approvals").document("${duty.id}_$uid")

            val batch = db.batch()
            batch.set(
                approvalRef,
                mapOf(
                    "roomId" to room.id,
                    "dutyId" to duty.id,
                    "dutyCode" to duty.dutyCode,
                    "assignedUserId" to duty.assignedUserId,
                    "assignedUserName" to duty.assignedUserName,
                    "reviewerUid" to uid,
                    "reviewerName" to reviewerName,
                    "decision" to "APPROVED",
                    "reason" to "",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            if (becomesVerified) {
                val (nextMember, afterNext) = pickNextPair(duty.assignedUserId, orderedActive)
                val nextUid = nextMember?.uid ?: duty.assignedUserId
                val nextName = nextMember?.displayName ?: duty.assignedUserName
                val nextMobile = nextMember?.mobileNumber.orEmpty()
                val afterUid = afterNext?.uid ?: nextUid
                val afterName = afterNext?.displayName ?: nextName

                val nextDutyId = makeId("duty")
                val dateStr = todayDateStr()
                val nextSeq = room.totalVerifiedDuties + 2L
                val nextRequired = room.computeRequiredApprovals(orderedActive.size).toLong()

                val verifierLabel = if (newApprovals.size == 1) reviewerName else "${newApprovals.size} Roommates"
                batch.update(
                    dutyRef,
                    mapOf(
                        "status" to DutyStatus.VERIFIED.name,
                        "verifiedAt" to FieldValue.serverTimestamp(),
                        "verifiedByName" to verifierLabel,
                        "approvedByUids" to newApprovals,
                        "approvalsCount" to newApprovals.size.toLong(),
                        "nextAssignedUserId" to nextUid,
                        "nextAssignedUserName" to nextName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    roomRef.collection("members").document(duty.assignedUserId),
                    mapOf(
                        "completedDuties" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    roomRef.collection("duties").document(nextDutyId),
                    mapOf(
                        "dutyCode" to makeDutyCode(dateStr, nextSeq),
                        "roomId" to room.id,
                        "assignedUserId" to nextUid,
                        "assignedUserName" to nextName,
                        "assignedUserMobile" to nextMobile,
                        "dutyDate" to dateStr,
                        "status" to DutyStatus.ASSIGNED.name,
                        "approvedByUids" to emptyList<String>(),
                        "rejectedByUids" to emptyList<String>(),
                        "approvalsCount" to 0L,
                        "rejectionsCount" to 0L,
                        "requiredApprovals" to nextRequired,
                        "rejectionReason" to "",
                        "remarks" to "",
                        "nextAssignedUserId" to afterUid,
                        "nextAssignedUserName" to afterName,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    roomRef,
                    mapOf(
                        "currentDutyUid" to nextUid,
                        "currentDutyName" to nextName,
                        "currentDutyId" to nextDutyId,
                        "nextDutyUid" to afterUid,
                        "nextDutyName" to afterName,
                        "totalVerifiedDuties" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    roomRef.collection("notifications").document(makeId("notif")),
                    mapOf(
                        "roomId" to room.id,
                        "targetUid" to "ALL",
                        "actorUid" to uid,
                        "actorName" to reviewerName,
                        "type" to NotificationType.VERIFIED.name,
                        "title" to "${duty.assignedUserName}'s duty verified!",
                        "body" to "Next water duty is now assigned to $nextName.",
                        "readByUids" to listOf(uid),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    roomRef.collection("activityLogs").document(makeId("log")),
                    mapOf(
                        "roomId" to room.id,
                        "actorUid" to uid,
                        "actorName" to reviewerName,
                        "action" to "Duty Verified",
                        "details" to "${duty.dutyCode} verified by $verifierLabel. Next turn: $nextName.",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    dutyRef,
                    mapOf(
                        "approvedByUids" to newApprovals,
                        "approvalsCount" to newApprovals.size.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    roomRef.collection("notifications").document(makeId("notif")),
                    mapOf(
                        "roomId" to room.id,
                        "targetUid" to duty.assignedUserId,
                        "actorUid" to uid,
                        "actorName" to reviewerName,
                        "type" to NotificationType.APPROVAL.name,
                        "title" to "$reviewerName approved your duty",
                        "body" to "${newApprovals.size} of $needed approvals received for ${duty.dutyCode}.",
                        "readByUids" to listOf(uid),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    roomRef.collection("activityLogs").document(makeId("log")),
                    mapOf(
                        "roomId" to room.id,
                        "actorUid" to uid,
                        "actorName" to reviewerName,
                        "action" to "Duty Approved",
                        "details" to "$reviewerName approved ${duty.dutyCode} (${newApprovals.size}/$needed).",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(becomesVerified)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "rooms/${room.id}/duties/${duty.id}")
            Result.failure(e)
        }
    }

    suspend fun rejectDuty(
        room: Room,
        duty: Duty,
        reviewerName: String,
        reason: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(duty.assignedUserId != uid) { "You cannot reject your own duty." }
            check(duty.parsedStatus == DutyStatus.PENDING_VERIFICATION) { "Duty is no longer awaiting verification." }
            val cleanReason = reason.trim().take(300)
            require(cleanReason.length >= 3) { "Please provide a brief rejection reason." }

            val newRejected = (duty.rejectedByUids + uid).distinct()
            val roomRef = db.collection("rooms").document(room.id)
            val dutyRef = roomRef.collection("duties").document(duty.id)
            val approvalRef = roomRef.collection("approvals").document("${duty.id}_$uid")

            val batch = db.batch()
            batch.set(
                approvalRef,
                mapOf(
                    "roomId" to room.id,
                    "dutyId" to duty.id,
                    "dutyCode" to duty.dutyCode,
                    "assignedUserId" to duty.assignedUserId,
                    "assignedUserName" to duty.assignedUserName,
                    "reviewerUid" to uid,
                    "reviewerName" to reviewerName,
                    "decision" to "REJECTED",
                    "reason" to cleanReason,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                dutyRef,
                mapOf(
                    "status" to DutyStatus.REJECTED.name,
                    "rejectedByUids" to newRejected,
                    "rejectionsCount" to newRejected.size.toLong(),
                    "rejectionReason" to cleanReason,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                roomRef.collection("notifications").document(makeId("notif")),
                mapOf(
                    "roomId" to room.id,
                    "targetUid" to "ALL",
                    "actorUid" to uid,
                    "actorName" to reviewerName,
                    "type" to NotificationType.REJECTION.name,
                    "title" to "${duty.assignedUserName}'s duty rejected",
                    "body" to "$reviewerName: \"$cleanReason\". Duty remains pending until resolved.",
                    "readByUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                roomRef.collection("activityLogs").document(makeId("log")),
                mapOf(
                    "roomId" to room.id,
                    "actorUid" to uid,
                    "actorName" to reviewerName,
                    "action" to "Duty Rejected",
                    "details" to "$reviewerName rejected ${duty.dutyCode}: $cleanReason",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "rooms/${room.id}/duties/${duty.id}")
            Result.failure(e)
        }
    }

    // --- NOTIFICATIONS ---

    suspend fun markNotificationRead(roomId: String, notificationId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("rooms").document(roomId)
                .collection("notifications").document(notificationId)
                .update("readByUids", FieldValue.arrayUnion(uid))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/$roomId/notifications/$notificationId")
            Result.failure(e)
        }
    }

    // --- ADMIN CONTROLS (WITH AUDIT LOGS) ---

    suspend fun adminVerifyDuty(
        room: Room,
        duty: Duty,
        members: List<RoomMember>,
        adminName: String,
        note: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(room.adminUid == uid) { "Only room admin can override verification." }
            check(duty.parsedStatus != DutyStatus.VERIFIED) { "Duty is already verified." }

            val orderedActive = orderedActiveMembers(room, members)
            val (nextMember, afterNext) = pickNextPair(duty.assignedUserId, orderedActive)
            val nextUid = nextMember?.uid ?: duty.assignedUserId
            val nextName = nextMember?.displayName ?: duty.assignedUserName
            val nextMobile = nextMember?.mobileNumber.orEmpty()
            val afterUid = afterNext?.uid ?: nextUid
            val afterName = afterNext?.displayName ?: nextName

            val nextDutyId = makeId("duty")
            val dateStr = todayDateStr()
            val cleanNote = note.trim().take(300).ifBlank { "Approved by Admin" }

            val roomRef = db.collection("rooms").document(room.id)
            val batch = db.batch()
            batch.set(
                roomRef.collection("approvals").document("${duty.id}_$uid"),
                mapOf(
                    "roomId" to room.id,
                    "dutyId" to duty.id,
                    "dutyCode" to duty.dutyCode,
                    "assignedUserId" to duty.assignedUserId,
                    "assignedUserName" to duty.assignedUserName,
                    "reviewerUid" to uid,
                    "reviewerName" to adminName,
                    "decision" to "ADMIN_OVERRIDE",
                    "reason" to cleanNote,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                roomRef.collection("duties").document(duty.id),
                mapOf(
                    "status" to DutyStatus.VERIFIED.name,
                    "verifiedAt" to FieldValue.serverTimestamp(),
                    "verifiedByName" to "Admin: $adminName",
                    "remarks" to cleanNote,
                    "nextAssignedUserId" to nextUid,
                    "nextAssignedUserName" to nextName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                roomRef.collection("members").document(duty.assignedUserId),
                mapOf(
                    "completedDuties" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                roomRef.collection("duties").document(nextDutyId),
                mapOf(
                    "dutyCode" to makeDutyCode(dateStr, room.totalVerifiedDuties + 2L),
                    "roomId" to room.id,
                    "assignedUserId" to nextUid,
                    "assignedUserName" to nextName,
                    "assignedUserMobile" to nextMobile,
                    "dutyDate" to dateStr,
                    "status" to DutyStatus.ASSIGNED.name,
                    "approvedByUids" to emptyList<String>(),
                    "rejectedByUids" to emptyList<String>(),
                    "approvalsCount" to 0L,
                    "rejectionsCount" to 0L,
                    "requiredApprovals" to room.computeRequiredApprovals(orderedActive.size).toLong(),
                    "rejectionReason" to "",
                    "remarks" to "",
                    "nextAssignedUserId" to afterUid,
                    "nextAssignedUserName" to afterName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                roomRef,
                mapOf(
                    "currentDutyUid" to nextUid,
                    "currentDutyName" to nextName,
                    "currentDutyId" to nextDutyId,
                    "nextDutyUid" to afterUid,
                    "nextDutyName" to afterName,
                    "totalVerifiedDuties" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                roomRef.collection("notifications").document(makeId("notif")),
                mapOf(
                    "roomId" to room.id,
                    "targetUid" to "ALL",
                    "actorUid" to uid,
                    "actorName" to adminName,
                    "type" to NotificationType.VERIFIED.name,
                    "title" to "Admin resolved ${duty.dutyCode}",
                    "body" to "${duty.assignedUserName}'s duty was verified by $adminName. Next turn: $nextName.",
                    "readByUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                roomRef.collection("activityLogs").document(makeId("log")),
                mapOf(
                    "roomId" to room.id,
                    "actorUid" to uid,
                    "actorName" to adminName,
                    "action" to "Admin Override Verify",
                    "details" to "$adminName manually verified ${duty.dutyCode}. Reason: $cleanNote. Next: $nextName.",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "rooms/${room.id}/duties/${duty.id}")
            Result.failure(e)
        }
    }

    suspend fun adminUpdateSettings(
        room: Room,
        newRoomName: String,
        rule: ApprovalRule,
        customMinApprovals: Int,
        reminderHour: Int,
        activeCount: Int,
        adminName: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(room.adminUid == uid) { "Only room admin can update settings." }
            val cleanName = newRoomName.trim().take(60)
            require(cleanName.length >= 2) { "Room name must be at least 2 characters." }
            val boundedMin = customMinApprovals.coerceIn(1, (activeCount - 1).coerceAtLeast(1)).toLong()
            val boundedHour = reminderHour.coerceIn(0, 23).toLong()

            val roomRef = db.collection("rooms").document(room.id)
            val batch = db.batch()
            batch.update(
                roomRef,
                mapOf(
                    "roomName" to cleanName,
                    "approvalRule" to rule.name,
                    "requiredApprovals" to boundedMin,
                    "reminderHour" to boundedHour,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                roomRef.collection("activityLogs").document(makeId("log")),
                mapOf(
                    "roomId" to room.id,
                    "actorUid" to uid,
                    "actorName" to adminName,
                    "action" to "Settings Updated",
                    "details" to "Room: \"$cleanName\", Rule: ${rule.label()} (min $boundedMin), Reminder: ${boundedHour}:00.",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/${room.id}")
            Result.failure(e)
        }
    }

    suspend fun adminReorderRotation(
        room: Room,
        newOrder: List<RoomMember>,
        adminName: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(room.adminUid == uid) { "Only room admin can change rotation order." }
            val newUids = newOrder.map { it.uid }
            val (nextMember, _) = pickNextPair(room.currentDutyUid, newOrder)

            val roomRef = db.collection("rooms").document(room.id)
            val batch = db.batch()
            batch.update(
                roomRef,
                mapOf(
                    "rotationOrder" to newUids,
                    "nextDutyUid" to (nextMember?.uid ?: room.currentDutyUid),
                    "nextDutyName" to (nextMember?.displayName ?: room.currentDutyName),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            newOrder.forEachIndexed { idx, member ->
                batch.update(
                    roomRef.collection("members").document(member.uid),
                    mapOf(
                        "rotationPosition" to (idx + 1).toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                roomRef.collection("activityLogs").document(makeId("log")),
                mapOf(
                    "roomId" to room.id,
                    "actorUid" to uid,
                    "actorName" to adminName,
                    "action" to "Rotation Reordered",
                    "details" to "New order: ${newOrder.joinToString(" → ") { it.displayName }}",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/${room.id}")
            Result.failure(e)
        }
    }

    suspend fun adminAssignDutyPerson(
        room: Room,
        currentDuty: Duty?,
        newAssignee: RoomMember,
        members: List<RoomMember>,
        adminName: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(room.adminUid == uid) { "Only room admin can reassign duty." }
            val orderedActive = orderedActiveMembers(room, members)
            val (nextMember, _) = pickNextPair(newAssignee.uid, orderedActive)
            val roomRef = db.collection("rooms").document(room.id)
            val batch = db.batch()

            batch.update(
                roomRef,
                mapOf(
                    "currentDutyUid" to newAssignee.uid,
                    "currentDutyName" to newAssignee.displayName,
                    "nextDutyUid" to (nextMember?.uid ?: newAssignee.uid),
                    "nextDutyName" to (nextMember?.displayName ?: newAssignee.displayName),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (currentDuty != null && currentDuty.parsedStatus != DutyStatus.VERIFIED) {
                batch.update(
                    roomRef.collection("duties").document(currentDuty.id),
                    mapOf(
                        "assignedUserId" to newAssignee.uid,
                        "assignedUserName" to newAssignee.displayName,
                        "assignedUserMobile" to newAssignee.mobileNumber,
                        "nextAssignedUserId" to (nextMember?.uid ?: newAssignee.uid),
                        "nextAssignedUserName" to (nextMember?.displayName ?: newAssignee.displayName),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                roomRef.collection("notifications").document(makeId("notif")),
                mapOf(
                    "roomId" to room.id,
                    "targetUid" to newAssignee.uid,
                    "actorUid" to uid,
                    "actorName" to adminName,
                    "type" to NotificationType.NEXT_DUTY.name,
                    "title" to "Water duty assigned to you",
                    "body" to "Admin $adminName assigned the active water duty turn to you.",
                    "readByUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                roomRef.collection("activityLogs").document(makeId("log")),
                mapOf(
                    "roomId" to room.id,
                    "actorUid" to uid,
                    "actorName" to adminName,
                    "action" to "Duty Reassigned",
                    "details" to "$adminName reassigned active water duty to ${newAssignee.displayName}.",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/${room.id}")
            Result.failure(e)
        }
    }

    suspend fun adminRemoveRoommate(
        room: Room,
        target: RoomMember,
        remainingMembers: List<RoomMember>,
        adminName: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(room.adminUid == uid) { "Only room admin can remove roommates." }
            check(target.uid != room.adminUid) { "Admin cannot remove themselves." }

            val newMemberUids = room.memberUids.filterNot { it == target.uid }
            val newRotation = room.rotationOrder.filterNot { it == target.uid }
            val remainingActive = remainingMembers.filter { it.uid != target.uid && it.parsedStatus == MemberStatus.ACTIVE }
            val nextCur = if (room.currentDutyUid == target.uid) remainingActive.firstOrNull() else remainingActive.firstOrNull { it.uid == room.currentDutyUid }
            val (nextAfter, _) = pickNextPair(nextCur?.uid.orEmpty(), remainingActive)

            val roomRef = db.collection("rooms").document(room.id)
            val batch = db.batch()
            batch.update(
                roomRef,
                mapOf(
                    "memberUids" to newMemberUids,
                    "rotationOrder" to newRotation,
                    "currentDutyUid" to (nextCur?.uid ?: uid),
                    "currentDutyName" to (nextCur?.displayName ?: adminName),
                    "nextDutyUid" to (nextAfter?.uid ?: uid),
                    "nextDutyName" to (nextAfter?.displayName ?: adminName),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.delete(roomRef.collection("members").document(target.uid))
            batch.set(
                roomRef.collection("activityLogs").document(makeId("log")),
                mapOf(
                    "roomId" to room.id,
                    "actorUid" to uid,
                    "actorName" to adminName,
                    "action" to "Roommate Removed",
                    "details" to "$adminName removed ${target.displayName} from the room.",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "rooms/${room.id}/members/${target.uid}")
            Result.failure(e)
        }
    }
}
