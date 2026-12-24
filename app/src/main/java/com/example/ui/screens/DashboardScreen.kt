package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ActivityLog
import com.example.data.Duty
import com.example.data.DutyStatus
import com.example.data.Room
import com.example.data.RoomMember
import com.example.ui.AppRoute
import com.example.ui.components.AquaAvatar
import com.example.ui.components.DutyStatusBadge
import com.example.ui.components.StatTile
import com.example.ui.components.SubmitWaterDialog
import com.example.ui.components.TimeFormat
import com.example.ui.theme.AquaMint
import com.example.ui.theme.AquaPrimary
import com.example.ui.theme.AquaPrimaryDark
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingContainer
import com.example.ui.theme.OnStatusPendingContainer
import com.example.ui.theme.StatusRejected

@Composable
fun DashboardScreen(
    currentUserId: String,
    currentUserName: String,
    room: Room,
    members: List<RoomMember>,
    orderedMembers: List<RoomMember>,
    duties: List<Duty>,
    activities: List<ActivityLog>,
    unreadCount: Int,
    isBusy: Boolean,
    onSubmitWaterDone: (Duty, String) -> Unit,
    onNavigate: (AppRoute) -> Unit,
    onCopyToast: (String) -> Unit
) {
    val context = LocalContext.current
    var showSubmitDialog by remember { mutableStateOf(false) }

    val currentDuty = remember(duties, room.currentDutyId) {
        duties.firstOrNull { it.id == room.currentDutyId }
            ?: duties.firstOrNull { it.parsedStatus != DutyStatus.VERIFIED }
    }
    val myMember = remember(members, currentUserId) { members.firstOrNull { it.uid == currentUserId } }
    val isAdmin = room.adminUid == currentUserId
    val isMyTurn = currentDuty?.assignedUserId == currentUserId || (currentDuty == null && room.currentDutyUid == currentUserId)

    val nextMember = remember(orderedMembers, currentDuty, room) {
        val activeUid = currentDuty?.assignedUserId ?: room.currentDutyUid
        if (orderedMembers.size <= 1) orderedMembers.firstOrNull()
        else {
            val idx = orderedMembers.indexOfFirst { it.uid == activeUid }.takeIf { it >= 0 } ?: 0
            orderedMembers[(idx + 1) % orderedMembers.size]
        }
    }

    val pendingForMeCount = remember(duties, currentUserId) {
        duties.count {
            it.parsedStatus == DutyStatus.PENDING_VERIFICATION &&
                it.assignedUserId != currentUserId &&
                currentUserId !in it.approvedByUids &&
                currentUserId !in it.rejectedByUids
        }
    }
    val totalPendingCount = remember(duties) {
        duties.count {
            it.parsedStatus == DutyStatus.PENDING_VERIFICATION || it.parsedStatus == DutyStatus.REJECTED
        }
    }

    val heroPreview = if (LocalInspectionMode.current) painterResource(R.drawable.img_aqua_hero) else null

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Hi, ${currentUserName.substringBefore(' ')}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = room.roomName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("AquaDuty Code", room.inviteCode))
                                    onCopyToast("Invite code ${room.inviteCode} copied!")
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = room.inviteCode,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Icon(
                                    Icons.Outlined.ContentCopy,
                                    contentDescription = "Copy invite code",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isAdmin) {
                        IconButton(
                            onClick = { onNavigate(AppRoute.ADMIN_DASHBOARD) },
                            modifier = Modifier.testTag("nav_admin_button")
                        ) {
                            Icon(
                                Icons.Outlined.AdminPanelSettings,
                                contentDescription = "Admin Dashboard",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(
                        onClick = { onNavigate(AppRoute.NOTIFICATIONS) },
                        modifier = Modifier.testTag("nav_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadCount > 0) {
                                    Badge { Text(if (unreadCount > 9) "9+" else "$unreadCount") }
                                }
                            }
                        ) {
                            Icon(
                                Icons.Outlined.Notifications,
                                contentDescription = "Notifications",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }
        }

        // Hero Duty Card
        item {
            val dutyStatus = currentDuty?.parsedStatus ?: DutyStatus.ASSIGNED
            val statusBadgeLabel = when {
                isMyTurn && dutyStatus == DutyStatus.ASSIGNED -> "YOUR TURN"
                !isMyTurn && dutyStatus == DutyStatus.ASSIGNED -> "UPCOMING DUTY"
                dutyStatus == DutyStatus.PENDING_VERIFICATION -> "WAITING FOR VERIFICATION"
                dutyStatus == DutyStatus.REJECTED -> "REJECTED"
                dutyStatus == DutyStatus.VERIFIED -> "VERIFIED"
                else -> "UPCOMING DUTY"
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    AsyncImage(
                        model = R.drawable.img_aqua_hero,
                        contentDescription = "Water duty card background",
                        placeholder = heroPreview,
                        error = heroPreview,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        AquaPrimaryDark.copy(alpha = 0.90f),
                                        AquaPrimary.copy(alpha = 0.80f),
                                        Color(0xFF0E7490).copy(alpha = 0.86f)
                                    )
                                )
                            )
                    )
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DutyStatusBadge(status = dutyStatus, overrideLabel = statusBadgeLabel)
                            if (currentDuty != null) {
                                Text(
                                    text = currentDuty.dutyCode,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        Text(
                            text = when {
                                isMyTurn && dutyStatus == DutyStatus.ASSIGNED -> "Today Your Water Duty!"
                                isMyTurn && dutyStatus == DutyStatus.REJECTED -> "Duty Needs Attention"
                                isMyTurn && dutyStatus == DutyStatus.PENDING_VERIFICATION -> "Waiting for Approvals"
                                dutyStatus == DutyStatus.PENDING_VERIFICATION -> "${currentDuty?.assignedUserName ?: room.currentDutyName} Filled Water"
                                dutyStatus == DutyStatus.REJECTED -> "${currentDuty?.assignedUserName ?: room.currentDutyName}'s Duty Rejected"
                                else -> "${currentDuty?.assignedUserName ?: room.currentDutyName}'s Water Duty"
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )

                        Spacer(Modifier.height(4.dp))

                        Text(
                            text = when {
                                isMyTurn && dutyStatus == DutyStatus.ASSIGNED ->
                                    "Fill drinking water from the filter and tap below when done."
                                isMyTurn && dutyStatus == DutyStatus.PENDING_VERIFICATION ->
                                    "${currentDuty?.approvalsCount ?: 0} of ${currentDuty?.requiredApprovals ?: 1} roommates have verified."
                                isMyTurn && dutyStatus == DutyStatus.REJECTED ->
                                    "Reason: ${currentDuty?.rejectionReason?.ifBlank { "Needs refill check" }}. Resubmit once fixed."
                                dutyStatus == DutyStatus.PENDING_VERIFICATION ->
                                    "Please inspect and Accept or Reject in the Verify tab."
                                else ->
                                    "Next turn rotates automatically once today's duty is verified."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.90f)
                        )

                        Spacer(Modifier.height(16.dp))

                        // Assigned & Next pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AquaAvatar(
                                        name = currentDuty?.assignedUserName ?: room.currentDutyName,
                                        size = 34.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            "Today's Duty",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.78f)
                                        )
                                        Text(
                                            currentDuty?.assignedUserName ?: room.currentDutyName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                color = Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AquaAvatar(
                                        name = nextMember?.displayName ?: room.nextDutyName,
                                        size = 34.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            "Next Duty",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.78f)
                                        )
                                        Text(
                                            nextMember?.displayName ?: room.nextDutyName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        // Prominent Primary Action Button
                        when {
                            isMyTurn && currentDuty != null && (dutyStatus == DutyStatus.ASSIGNED || dutyStatus == DutyStatus.REJECTED) -> {
                                Button(
                                    onClick = { showSubmitDialog = true },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("filled_water_done_button"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = AquaPrimaryDark
                                    )
                                ) {
                                    Icon(Icons.Outlined.WaterDrop, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (dutyStatus == DutyStatus.REJECTED) "RESUBMIT — WATER FILLED" else "I HAVE FILLED WATER – DONE",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            !isMyTurn && dutyStatus == DutyStatus.PENDING_VERIFICATION -> {
                                Button(
                                    onClick = { onNavigate(AppRoute.VERIFICATIONS) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .testTag("review_pending_duty_button"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = AquaPrimaryDark
                                    )
                                ) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("REVIEW & VERIFY NOW", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                }
                            }
                            dutyStatus == DutyStatus.PENDING_VERIFICATION -> {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = Color.White.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Outlined.HourglassTop, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "Waiting for Roommates (${currentDuty?.approvalsCount ?: 0}/${currentDuty?.requiredApprovals ?: 1})",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Urgent Verification Banner
        if (pendingForMeCount > 0) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(AppRoute.VERIFICATIONS) }
                        .testTag("pending_verification_banner"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = StatusPendingContainer),
                    border = BorderStroke(1.dp, StatusPending.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.PendingActions,
                            contentDescription = null,
                            tint = OnStatusPendingContainer,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "$pendingForMeCount verification request${if (pendingForMeCount > 1) "s" else ""} waiting",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = OnStatusPendingContainer
                            )
                            Text(
                                "Tap to Accept or Reject roommate submissions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnStatusPendingContainer.copy(alpha = 0.85f)
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            tint = OnStatusPendingContainer
                        )
                    }
                }
            }
        }

        // 2x2 KPI Stats Grid
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatTile(
                    label = "My Completed",
                    value = "${myMember?.completedDuties ?: 0}",
                    icon = Icons.Outlined.Verified,
                    accent = AquaMint,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    label = "Roommates",
                    value = "${orderedMembers.size}",
                    icon = Icons.Outlined.Groups,
                    accent = AquaPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatTile(
                    label = "Pending Requests",
                    value = "$totalPendingCount",
                    icon = Icons.Outlined.PendingActions,
                    accent = if (totalPendingCount > 0) StatusPending else AquaPrimary,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    label = "Total Verified",
                    value = "${room.totalVerifiedDuties}",
                    icon = Icons.Outlined.History,
                    accent = Color(0xFF0891B2),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Solo room tip
        if (orderedMembers.size == 1) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Invite your roommates using code ${room.inviteCode} so they can verify each other's water duties automatically!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // Recent Activity Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Recent Activity",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = { onNavigate(AppRoute.HISTORY) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("View History")
                }
            }
        }

        if (activities.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        "No recent activities yet. Updates will appear here in real time.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(activities.take(8), key = { it.id }) { act ->
                ActivityRowCard(act)
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showSubmitDialog && currentDuty != null) {
        SubmitWaterDialog(
            dutyCode = currentDuty.dutyCode,
            onDismiss = { showSubmitDialog = false },
            onConfirm = { remarks ->
                showSubmitDialog = false
                onSubmitWaterDone(currentDuty, remarks)
            }
        )
    }
}

@Composable
private fun ActivityRowCard(log: ActivityLog) {
    val dotColor = when {
        log.action.contains("Verified", true) -> AquaMint
        log.action.contains("Rejected", true) -> StatusRejected
        log.action.contains("Submitted", true) -> StatusPending
        else -> AquaPrimary
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 5.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        log.action,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        TimeFormat.relative(log.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    log.details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
