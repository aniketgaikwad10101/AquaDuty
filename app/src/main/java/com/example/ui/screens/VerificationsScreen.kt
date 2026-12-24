package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.Duty
import com.example.data.DutyStatus
import com.example.data.Room
import com.example.data.RoomMember
import com.example.ui.components.AquaAvatar
import com.example.ui.components.AquaEmptyState
import com.example.ui.components.DutyStatusBadge
import com.example.ui.components.RejectDutyDialog
import com.example.ui.components.TimeFormat
import com.example.ui.theme.AquaMint
import com.example.ui.theme.AquaPrimary
import com.example.ui.theme.OnStatusRejectedContainer
import com.example.ui.theme.StatusRejected
import com.example.ui.theme.StatusRejectedContainer

@Composable
fun VerificationsScreen(
    currentUserId: String,
    room: Room,
    duties: List<Duty>,
    members: List<RoomMember>,
    isBusy: Boolean,
    onAccept: (Duty) -> Unit,
    onReject: (Duty, String) -> Unit,
    onAdminResolve: (Duty, String) -> Unit
) {
    val isAdmin = room.adminUid == currentUserId
    val memberMap = remember(members) { members.associateBy { it.uid } }
    val pendingList = remember(duties) {
        duties.filter {
            it.parsedStatus == DutyStatus.PENDING_VERIFICATION || it.parsedStatus == DutyStatus.REJECTED
        }
    }
    var rejectTarget by remember { mutableStateOf<Duty?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                "Verification Requests",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "Rule: ${room.parsedApprovalRule.label()} • Roommates cannot approve their own duty.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (pendingList.isEmpty()) {
            item {
                AquaEmptyState(
                    title = "All caught up!",
                    subtitle = "No water duties are waiting for verification right now."
                )
            }
        } else {
            items(pendingList, key = { it.id }) { duty ->
                val isMine = duty.assignedUserId == currentUserId
                val alreadyApproved = currentUserId in duty.approvedByUids
                val alreadyRejected = currentUserId in duty.rejectedByUids
                val approverNames = duty.approvedByUids.mapNotNull { memberMap[it]?.displayName }
                val progress = (duty.approvalsCount.toFloat() / duty.requiredApprovals.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)

                Card(
                    modifier = Modifier.fillMaxWidth().testTag("verification_card_${duty.id}"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AquaAvatar(name = duty.assignedUserName, size = 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    duty.assignedUserName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${duty.dutyCode} • Submitted ${TimeFormat.relative(duty.submittedAt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DutyStatusBadge(duty.parsedStatus)
                        }

                        if (duty.remarks.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Note: ${duty.remarks}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (duty.rejectionReason.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                color = StatusRejectedContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Rejection reason: ${duty.rejectionReason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OnStatusRejectedContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Approvals: ${duty.approvalsCount} / ${duty.requiredApprovals}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (approverNames.isNotEmpty()) {
                                Text(
                                    "By ${approverNames.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(50)),
                            color = AquaMint,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        Spacer(Modifier.height(14.dp))

                        when {
                            isMine -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "You cannot verify your own water duty.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            alreadyApproved -> {
                                Text(
                                    "✓ You approved this duty. Waiting for remaining roommates.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AquaMint,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            alreadyRejected -> {
                                Text(
                                    "You rejected this duty. Awaiting resolution.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusRejected
                                )
                            }
                            duty.parsedStatus == DutyStatus.PENDING_VERIFICATION -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { onAccept(duty) },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AquaMint,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("accept_duty_button_${duty.id}")
                                    ) {
                                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("ACCEPT", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { rejectTarget = duty },
                                        enabled = !isBusy,
                                        border = BorderStroke(1.2.dp, StatusRejected),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("reject_duty_button_${duty.id}")
                                    ) {
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = null,
                                            tint = StatusRejected,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("REJECT", color = StatusRejected, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (isAdmin && duty.parsedStatus != DutyStatus.VERIFIED) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { onAdminResolve(duty, "Verified & resolved by Admin") },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_resolve_button_${duty.id}")
                            ) {
                                Icon(
                                    Icons.Outlined.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = AquaPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Admin Approve & Advance Turn")
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    rejectTarget?.let { target ->
        RejectDutyDialog(
            dutyCode = target.dutyCode,
            roommateName = target.assignedUserName,
            onDismiss = { rejectTarget = null },
            onConfirm = { reason ->
                rejectTarget = null
                onReject(target, reason)
            }
        )
    }
}
