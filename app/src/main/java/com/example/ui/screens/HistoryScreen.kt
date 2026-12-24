package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.Duty
import com.example.data.DutyStatus
import com.example.data.RoomMember
import com.example.ui.components.AquaEmptyState
import com.example.ui.components.DutyStatusBadge
import com.example.ui.components.TimeFormat
import com.example.ui.theme.OnStatusRejectedContainer
import com.example.ui.theme.StatusRejectedContainer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class PeriodFilter(val label: String) {
    ALL("All"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    CUSTOM("Custom")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    duties: List<Duty>,
    members: List<RoomMember>
) {
    var period by remember { mutableStateOf(PeriodFilter.ALL) }
    var statusFilter by remember { mutableStateOf<DutyStatus?>(null) }
    var selectedMemberUid by remember { mutableStateOf<String?>(null) }
    var showMemberMenu by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var customStart by remember { mutableStateOf<String?>(null) }
    var customEnd by remember { mutableStateOf<String?>(null) }

    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val todayStr = remember { dateFmt.format(Date()) }
    val monthPrefix = remember { todayStr.take(7) }
    val weekAgoStr = remember {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -6)
        dateFmt.format(cal.time)
    }

    val filtered = remember(duties, period, statusFilter, selectedMemberUid, customStart, customEnd) {
        duties.filter { duty ->
            val matchPeriod = when (period) {
                PeriodFilter.ALL -> true
                PeriodFilter.DAILY -> duty.dutyDate == todayStr
                PeriodFilter.WEEKLY -> duty.dutyDate >= weekAgoStr
                PeriodFilter.MONTHLY -> duty.dutyDate.startsWith(monthPrefix)
                PeriodFilter.CUSTOM -> {
                    val s = customStart
                    val e = customEnd
                    if (s == null || e == null) true else duty.dutyDate in s..e
                }
            }
            val matchStatus = statusFilter == null || duty.parsedStatus == statusFilter
            val matchMember = selectedMemberUid == null || duty.assignedUserId == selectedMemberUid
            matchPeriod && matchStatus && matchMember
        }
    }

    val selectedMemberName = members.firstOrNull { it.uid == selectedMemberUid }?.displayName ?: "All Roommates"

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                "Duty History",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "${filtered.size} record${if (filtered.size == 1) "" else "s"} matching filters",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            // Period chips
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PeriodFilter.entries.forEach { p ->
                    FilterChip(
                        selected = period == p,
                        onClick = {
                            period = p
                            if (p == PeriodFilter.CUSTOM) showDatePicker = true
                        },
                        label = {
                            Text(
                                if (p == PeriodFilter.CUSTOM && customStart != null && customEnd != null)
                                    "$customStart → $customEnd"
                                else p.label
                            )
                        },
                        leadingIcon = if (p == PeriodFilter.CUSTOM) {
                            { Icon(Icons.Outlined.DateRange, contentDescription = null) }
                        } else null,
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            // Status & Roommate chips
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box {
                    FilterChip(
                        selected = selectedMemberUid != null,
                        onClick = { showMemberMenu = true },
                        label = { Text(selectedMemberName) },
                        leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    DropdownMenu(
                        expanded = showMemberMenu,
                        onDismissRequest = { showMemberMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("All Roommates") },
                            onClick = { selectedMemberUid = null; showMemberMenu = false }
                        )
                        members.forEach { m ->
                            DropdownMenuItem(
                                text = { Text(m.displayName) },
                                onClick = { selectedMemberUid = m.uid; showMemberMenu = false }
                            )
                        }
                    }
                }
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { statusFilter = null },
                    label = { Text("Any Status") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                DutyStatus.entries.forEach { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = if (statusFilter == st) null else st },
                        label = { Text(st.label()) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                AquaEmptyState(
                    title = "No matching records",
                    subtitle = "Try broadening your date range, status, or roommate filter.",
                    showIllustration = true
                )
            }
        } else {
            items(filtered, key = { it.id }) { duty ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    duty.assignedUserName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${duty.dutyCode} • ${duty.dutyDate}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DutyStatusBadge(duty.parsedStatus)
                        }

                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetaCol("Submitted", if (duty.submittedAt != null) TimeFormat.formatTime(duty.submittedAt) else "—")
                            MetaCol("Approvals", "${duty.approvalsCount}/${duty.requiredApprovals}")
                            MetaCol("Verified By", duty.verifiedByName.ifBlank { "—" })
                        }

                        if (duty.remarks.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Note: ${duty.remarks}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (duty.rejectionReason.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                color = StatusRejectedContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Rejection reason: ${duty.rejectionReason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OnStatusRejectedContainer,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showDatePicker) {
        val state = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val s = state.selectedStartDateMillis
                        val e = state.selectedEndDateMillis
                        if (s != null && e != null) {
                            customStart = dateFmt.format(Date(s))
                            customEnd = dateFmt.format(Date(e))
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            }
        ) {
            DateRangePicker(state = state, modifier = Modifier.height(420.dp))
        }
    }
}

@Composable
private fun MetaCol(label: String, value: String) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
