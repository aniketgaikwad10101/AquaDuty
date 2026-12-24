package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityLog
import com.example.data.ApprovalRecord
import com.example.data.ApprovalRule
import com.example.data.AquaNotification
import com.example.data.AquaRepository
import com.example.data.Duty
import com.example.data.DutyStatus
import com.example.data.ExportScope
import com.example.data.NotificationHelper
import com.example.data.Room
import com.example.data.RoomMember
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.XlsxExporter
import com.example.data.friendlyFirestoreMessage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ToastEvent(val message: String, val isError: Boolean = false)

enum class AppRoute(val title: String) {
    DASHBOARD("Home"),
    ROOMMATES("Roommates"),
    VERIFICATIONS("Verify"),
    HISTORY("History"),
    LEADERBOARD("Rankings"),
    NOTIFICATIONS("Alerts"),
    ADMIN_DASHBOARD("Admin"),
    ADMIN_SETTINGS("Settings"),
    EXCEL_REPORTS("Reports"),
    PROFILE("Profile"),
    CREATE_JOIN_ROOM("Room Setup")
}

@OptIn(ExperimentalCoroutinesApi::class)
class AquaViewModel(
    private val repository: AquaRepository,
    val currentUserId: String,
    private val userDisplayName: String,
    private val userEmail: String,
    private val userPhotoUrl: String,
    private val appContext: Context
) : ViewModel() {

    private val _toastEvents = MutableSharedFlow<ToastEvent>(extraBufferCapacity = 8)
    val toastEvents = _toastEvents.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _selectedRoomId = MutableStateFlow<String?>(null)
    private val seenNotificationIds = mutableSetOf<String>()
    private var notificationsHydrated = false

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .unwrapFirestoreErrors("Failed to load profile")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val roomsState: StateFlow<UiState<List<Room>>> = repository.observeUserRooms(currentUserId)
        .map<List<Room>, UiState<List<Room>>> { UiState.Success(it) }
        .unwrapFirestoreErrors("Failed to load rooms")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val activeRoomIdFlow: StateFlow<String?> = roomsState
        .map { state ->
            val rooms = (state as? UiState.Success)?.data.orEmpty()
            val explicit = _selectedRoomId.value
            val preferred = (profileState.value as? UiState.Success)?.data?.activeRoomId.orEmpty()
            when {
                explicit != null && rooms.any { it.id == explicit } -> explicit
                preferred.isNotBlank() && rooms.any { it.id == preferred } -> preferred
                else -> rooms.firstOrNull()?.id
            }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val activeRoom: StateFlow<Room?> = roomsState
        .map { state ->
            val rooms = (state as? UiState.Success)?.data.orEmpty()
            val targetId = activeRoomIdFlow.value
            rooms.firstOrNull { it.id == targetId } ?: rooms.firstOrNull()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private fun <T> kotlinx.coroutines.flow.Flow<List<T>>.catchSubcollectionErrors() =
        this.catch { e ->
            val hasFsError = generateSequence<Throwable>(e) { it.cause }
                .any { it is FirebaseFirestoreException }
            if (!hasFsError && e is CancellationException) throw e
            emit(emptyList())
        }

    val membersState: StateFlow<List<RoomMember>> = activeRoomIdFlow
        .flatMapLatest { roomId ->
            if (roomId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeRoomMembers(roomId, currentUserId)
        }
        .catchSubcollectionErrors()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val dutiesState: StateFlow<List<Duty>> = activeRoomIdFlow
        .flatMapLatest { roomId ->
            if (roomId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeDuties(roomId, currentUserId)
        }
        .catchSubcollectionErrors()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val approvalsState: StateFlow<List<ApprovalRecord>> = activeRoomIdFlow
        .flatMapLatest { roomId ->
            if (roomId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeApprovals(roomId, currentUserId)
        }
        .catchSubcollectionErrors()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notificationsState: StateFlow<List<AquaNotification>> = activeRoomIdFlow
        .flatMapLatest { roomId ->
            notificationsHydrated = false
            seenNotificationIds.clear()
            if (roomId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeNotifications(roomId, currentUserId)
        }
        .catchSubcollectionErrors()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activityLogsState: StateFlow<List<ActivityLog>> = activeRoomIdFlow
        .flatMapLatest { roomId ->
            if (roomId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeActivityLogs(roomId, currentUserId)
        }
        .catchSubcollectionErrors()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(
                displayName = userDisplayName.ifBlank { "Roommate" },
                email = userEmail,
                photoUrl = userPhotoUrl
            )
        }
        // Trigger local notification banner when a brand-new real-time alert arrives from another roommate
        viewModelScope.launch {
            notificationsState.collect { list ->
                if (!notificationsHydrated) {
                    if (list.isNotEmpty()) {
                        seenNotificationIds.addAll(list.map { it.id })
                        notificationsHydrated = true
                    }
                    return@collect
                }
                val newOnes = list.filter { it.id.isNotBlank() && it.id !in seenNotificationIds }
                newOnes.forEach { n ->
                    seenNotificationIds.add(n.id)
                    val targetsMe = n.targetUid == "ALL" || n.targetUid == currentUserId
                    val fromOther = n.actorUid != currentUserId
                    if (targetsMe && fromOther && currentUserId !in n.readByUids) {
                        NotificationHelper.showDutyNotification(
                            appContext,
                            n.title,
                            n.body,
                            n.id.hashCode()
                        )
                        _toastEvents.tryEmit(ToastEvent(n.title))
                    }
                }
            }
        }
    }

    private fun <T> kotlinx.coroutines.flow.Flow<UiState<T>>.unwrapFirestoreErrors(fallback: String) =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(UiState.Error(friendlyFirestoreMessage(firestoreError ?: error, fallback)))
        }

    fun currentDisplayName(): String {
        val member = membersState.value.firstOrNull { it.uid == currentUserId }
        val profile = (profileState.value as? UiState.Success)?.data
        return member?.displayName?.takeIf { it.isNotBlank() }
            ?: profile?.displayName?.takeIf { it.isNotBlank() }
            ?: userDisplayName.ifBlank { "Roommate" }
    }

    fun currentMobile(): String {
        val member = membersState.value.firstOrNull { it.uid == currentUserId }
        val profile = (profileState.value as? UiState.Success)?.data
        return member?.mobileNumber?.takeIf { it.isNotBlank() }
            ?: profile?.mobileNumber.orEmpty()
    }

    fun orderedActiveMembers(): List<RoomMember> {
        val room = activeRoom.value ?: return emptyList()
        return repository.orderedActiveMembers(room, membersState.value)
    }

    fun selectRoom(roomId: String) {
        _selectedRoomId.value = roomId
        viewModelScope.launch { repository.setActiveRoomId(roomId) }
    }

    fun createRoom(roomName: String, displayName: String, mobileNumber: String, onSuccess: () -> Unit) {
        runAction("Room created successfully!") {
            val res = repository.createRoom(
                roomName = roomName,
                displayName = displayName.ifBlank { currentDisplayName() },
                mobileNumber = mobileNumber,
                email = userEmail,
                photoUrl = userPhotoUrl
            )
            res.onSuccess { roomId ->
                _selectedRoomId.value = roomId
                onSuccess()
            }.map { }
        }
    }

    fun joinRoom(inviteCode: String, displayName: String, mobileNumber: String, onSuccess: () -> Unit) {
        runAction("Joined room!") {
            val res = repository.joinRoomByCode(
                rawCode = inviteCode,
                displayName = displayName.ifBlank { currentDisplayName() },
                mobileNumber = mobileNumber,
                email = userEmail,
                photoUrl = userPhotoUrl
            )
            res.onSuccess { roomId ->
                _selectedRoomId.value = roomId
                onSuccess()
            }.map { }
        }
    }

    fun submitWaterDone(duty: Duty, remarks: String) {
        val room = activeRoom.value ?: return
        runAction("Water duty submitted for roommate verification!") {
            repository.submitDutyCompletion(room, duty, currentDisplayName(), remarks)
        }
    }

    fun approveDuty(duty: Duty) {
        val room = activeRoom.value ?: return
        runAction("Approval saved!") {
            repository.approveDuty(room, duty, membersState.value, currentDisplayName())
                .onSuccess { verified ->
                    if (verified) {
                        _toastEvents.tryEmit(ToastEvent("${duty.assignedUserName}'s duty is now VERIFIED!"))
                    }
                }
                .map { }
        }
    }

    fun rejectDuty(duty: Duty, reason: String) {
        val room = activeRoom.value ?: return
        runAction("Duty rejected and sent for resolution.") {
            repository.rejectDuty(room, duty, currentDisplayName(), reason)
        }
    }

    fun markNotificationRead(notification: AquaNotification) {
        val room = activeRoom.value ?: return
        if (currentUserId in notification.readByUids) return
        viewModelScope.launch {
            repository.markNotificationRead(room.id, notification.id)
        }
    }

    fun updateProfile(name: String, mobile: String) {
        runAction("Profile updated!") {
            repository.updateProfile(name, mobile, activeRoom.value)
        }
    }

    fun adminVerifyDuty(duty: Duty, note: String) {
        val room = activeRoom.value ?: return
        runAction("Duty verified by admin.") {
            repository.adminVerifyDuty(room, duty, membersState.value, currentDisplayName(), note)
        }
    }

    fun adminUpdateSettings(newName: String, rule: ApprovalRule, minApprovals: Int, reminderHour: Int) {
        val room = activeRoom.value ?: return
        val activeCount = orderedActiveMembers().size.coerceAtLeast(1)
        runAction("Room settings saved!") {
            repository.adminUpdateSettings(
                room, newName, rule, minApprovals, reminderHour, activeCount, currentDisplayName()
            )
        }
    }

    fun adminMoveRotationItem(index: Int, direction: Int) {
        val room = activeRoom.value ?: return
        val ordered = orderedActiveMembers().toMutableList()
        val target = index + direction
        if (target !in ordered.indices) return
        val item = ordered.removeAt(index)
        ordered.add(target, item)
        runAction("Rotation order updated!") {
            repository.adminReorderRotation(room, ordered, currentDisplayName())
        }
    }

    fun adminAssignNext(member: RoomMember) {
        val room = activeRoom.value ?: return
        val currentDuty = dutiesState.value.firstOrNull { it.id == room.currentDutyId }
            ?: dutiesState.value.firstOrNull { it.parsedStatus != DutyStatus.VERIFIED }
        runAction("Active duty assigned to ${member.displayName}.") {
            repository.adminAssignDutyPerson(room, currentDuty, member, membersState.value, currentDisplayName())
        }
    }

    fun adminRemoveMember(member: RoomMember) {
        val room = activeRoom.value ?: return
        runAction("${member.displayName} removed from room.") {
            repository.adminRemoveRoommate(room, member, membersState.value, currentDisplayName())
        }
    }

    fun buildExcelReport(
        scope: ExportScope,
        targetMemberUid: String? = null,
        monthKey: String? = null
    ) = activeRoom.value?.let { room ->
        XlsxExporter.buildReportSheets(
            scope = scope,
            room = room,
            members = membersState.value,
            duties = dutiesState.value,
            approvals = approvalsState.value,
            targetMemberUid = targetMemberUid,
            monthKey = monthKey
        )
    }

    fun showToast(message: String, isError: Boolean = false) {
        _toastEvents.tryEmit(ToastEvent(message, isError))
    }

    private fun runAction(successMessage: String, block: suspend () -> Result<Unit>) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = block()
                result.onSuccess {
                    _toastEvents.tryEmit(ToastEvent(successMessage, isError = false))
                }.onFailure { err ->
                    _toastEvents.tryEmit(
                        ToastEvent(friendlyFirestoreMessage(err, "Operation failed."), isError = true)
                    )
                }
            } finally {
                _isBusy.value = false
            }
        }
    }
}
