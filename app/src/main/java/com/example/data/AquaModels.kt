package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MemberRole {
    ADMIN,
    ROOMMATE;

    companion object {
        fun fromRaw(raw: String?): MemberRole =
            entries.firstOrNull { it.name == raw } ?: ROOMMATE
    }
}

enum class MemberStatus {
    ACTIVE,
    REMOVED;

    companion object {
        fun fromRaw(raw: String?): MemberStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class ApprovalRule {
    ALL,
    MAJORITY,
    MIN_COUNT;

    fun label(): String = when (this) {
        ALL -> "All Other Roommates"
        MAJORITY -> "Majority (> 50%)"
        MIN_COUNT -> "Custom Minimum"
    }

    companion object {
        fun fromRaw(raw: String?): ApprovalRule =
            entries.firstOrNull { it.name == raw } ?: ALL
    }
}

enum class DutyStatus {
    ASSIGNED,
    PENDING_VERIFICATION,
    VERIFIED,
    REJECTED;

    fun label(): String = when (this) {
        ASSIGNED -> "Your Turn"
        PENDING_VERIFICATION -> "Waiting Verification"
        VERIFIED -> "Verified"
        REJECTED -> "Rejected"
    }

    companion object {
        fun fromRaw(raw: String?): DutyStatus =
            entries.firstOrNull { it.name == raw } ?: ASSIGNED
    }
}

enum class NotificationType {
    DUTY_TODAY,
    DUTY_SUBMITTED,
    APPROVAL,
    REJECTION,
    VERIFIED,
    NEXT_DUTY,
    ROOM_UPDATE;

    companion object {
        fun fromRaw(raw: String?): NotificationType =
            entries.firstOrNull { it.name == raw } ?: ROOM_UPDATE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val mobileNumber: String = "",
    val photoUrl: String = "",
    val activeRoomId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InviteCode(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val roomName: String = "",
    val adminUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Room(
    @DocumentId val id: String = "",
    val roomName: String = "",
    val inviteCode: String = "",
    val adminUid: String = "",
    val memberUids: List<String> = emptyList(),
    val rotationOrder: List<String> = emptyList(),
    val currentDutyUid: String = "",
    val currentDutyName: String = "",
    val currentDutyId: String = "",
    val nextDutyUid: String = "",
    val nextDutyName: String = "",
    val approvalRule: String = ApprovalRule.ALL.name,
    val requiredApprovals: Long = 1L,
    val reminderHour: Long = 8L,
    val totalVerifiedDuties: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedApprovalRule: ApprovalRule get() = ApprovalRule.fromRaw(approvalRule)

    fun computeRequiredApprovals(activeMemberCount: Int): Int {
        val eligiblePeers = (activeMemberCount - 1).coerceAtLeast(1)
        return when (parsedApprovalRule) {
            ApprovalRule.ALL -> eligiblePeers
            ApprovalRule.MAJORITY -> ((eligiblePeers / 2) + 1).coerceAtLeast(1)
            ApprovalRule.MIN_COUNT -> requiredApprovals.toInt().coerceIn(1, eligiblePeers)
        }
    }
}

@Keep
@IgnoreExtraProperties
data class RoomMember(
    @DocumentId val id: String = "",
    val uid: String = "",
    val roomId: String = "",
    val displayName: String = "",
    val email: String = "",
    val mobileNumber: String = "",
    val photoUrl: String = "",
    val role: String = MemberRole.ROOMMATE.name,
    val status: String = MemberStatus.ACTIVE.name,
    val rotationPosition: Long = 1L,
    val completedDuties: Long = 0L,
    @ServerTimestamp val joinedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: MemberRole get() = MemberRole.fromRaw(role)
    val parsedStatus: MemberStatus get() = MemberStatus.fromRaw(status)
    val initials: String
        get() = displayName.trim().split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
            .ifBlank { "A" }
}

@Keep
@IgnoreExtraProperties
data class Duty(
    @DocumentId val id: String = "",
    val dutyCode: String = "",
    val roomId: String = "",
    val assignedUserId: String = "",
    val assignedUserName: String = "",
    val assignedUserMobile: String = "",
    val dutyDate: String = "",
    val status: String = DutyStatus.ASSIGNED.name,
    val submittedAt: Timestamp? = null,
    val verifiedAt: Timestamp? = null,
    val verifiedByName: String = "",
    val approvedByUids: List<String> = emptyList(),
    val rejectedByUids: List<String> = emptyList(),
    val approvalsCount: Long = 0L,
    val rejectionsCount: Long = 0L,
    val requiredApprovals: Long = 1L,
    val rejectionReason: String = "",
    val remarks: String = "",
    val nextAssignedUserId: String = "",
    val nextAssignedUserName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: DutyStatus get() = DutyStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class ApprovalRecord(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val dutyId: String = "",
    val dutyCode: String = "",
    val assignedUserId: String = "",
    val assignedUserName: String = "",
    val reviewerUid: String = "",
    val reviewerName: String = "",
    val decision: String = "APPROVED",
    val reason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AquaNotification(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val targetUid: String = "ALL",
    val actorUid: String = "",
    val actorName: String = "",
    val type: String = NotificationType.ROOM_UPDATE.name,
    val title: String = "",
    val body: String = "",
    val readByUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedType: NotificationType get() = NotificationType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
