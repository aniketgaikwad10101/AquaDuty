package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ApprovalRecord
import com.example.data.ApprovalRule
import com.example.data.Duty
import com.example.data.DutyStatus
import com.example.data.ExcelSheet
import com.example.data.ExportScope
import com.example.data.Room
import com.example.data.RoomMember
import com.example.data.XlsxExporter
import com.example.ui.AppRoute
import com.example.ui.components.AquaAvatar
import com.example.ui.components.AquaPrimaryButton
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.DutyStatusBadge
import com.example.ui.components.StatTile
import com.example.ui.theme.AquaMint
import com.example.ui.theme.AquaPrimary
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusRejected
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    room: Room,
    orderedMembers: List<RoomMember>,
    duties: List<Duty>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onNavigate: (AppRoute) -> Unit,
    onMoveRotation: (index: Int, direction: Int) -> Unit,
    onAssignNow: (RoomMember) -> Unit,
    onRemoveMember: (RoomMember) -> Unit,
    onResolveDuty: (Duty, String) -> Unit
) {
    BackHandler { onBack() }
    var memberToRemove by remember { mutableStateOf<RoomMember?>(null) }

    val verifiedCount = remember(duties) { duties.count { it.parsedStatus == DutyStatus.VERIFIED } }
    val pendingDuties = remember(duties) {
        duties.filter { it.parsedStatus == DutyStatus.PENDING_VERIFICATION || it.parsedStatus == DutyStatus.REJECTED }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Admin Dashboard") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile("Verified", "$verifiedCount", Icons.Outlined.CheckCircle, AquaMint, Modifier.weight(1f))
                    StatTile("Pending", "${pendingDuties.size}", Icons.Outlined.PendingActions, StatusPending, Modifier.weight(1f))
                    StatTile("Members", "${orderedMembers.size}", Icons.Outlined.Groups, AquaPrimary, Modifier.weight(1f))
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AquaPrimaryButton(
                        text = "Excel Reports",
                        onClick = { onNavigate(AppRoute.EXCEL_REPORTS) },
                        icon = Icons.Outlined.Assessment,
                        containerColor = AquaMint,
                        modifier = Modifier.weight(1f),
                        testTag = "open_excel_reports_button"
                    )
                    OutlinedButton(
                        onClick = { onNavigate(AppRoute.ADMIN_SETTINGS) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("open_admin_settings_button")
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Settings", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Disputed / Pending Duty Resolution
            if (pendingDuties.isNotEmpty()) {
                item {
                    Text(
                        "Needs Resolution (${pendingDuties.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                itemsIndexed(pendingDuties, key = { _, d -> "adm_${d.id}" }) { _, duty ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${duty.assignedUserName} • ${duty.dutyCode}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                DutyStatusBadge(duty.parsedStatus)
                            }
                            if (duty.rejectionReason.isNotBlank()) {
                                Text(
                                    "Reason: ${duty.rejectionReason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusRejected
                                )
                            }
                            Button(
                                onClick = { onResolveDuty(duty, "Resolved by Admin") },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Approve & Advance Turn (Audit Logged)")
                            }
                        }
                    }
                }
            }

            // Rotation Order Control
            item {
                Text(
                    "Duty Rotation Order",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Reorder roommates or immediately assign the active water duty turn.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            itemsIndexed(orderedMembers, key = { _, m -> "rot_${m.uid}" }) { idx, member ->
                val isCurrent = member.uid == room.currentDutyUid
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, if (isCurrent) AquaPrimary else MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "#${idx + 1}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = AquaPrimary,
                            modifier = Modifier.width(28.dp)
                        )
                        AquaAvatar(name = member.displayName, size = 38.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                member.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (isCurrent) "Active duty • ${member.completedDuties} verified"
                                else "${member.completedDuties} verified",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isCurrent) AquaPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onMoveRotation(idx, -1) },
                            enabled = idx > 0 && !isBusy
                        ) {
                            Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up")
                        }
                        IconButton(
                            onClick = { onMoveRotation(idx, 1) },
                            enabled = idx < orderedMembers.lastIndex && !isBusy
                        ) {
                            Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down")
                        }
                        IconButton(
                            onClick = { onAssignNow(member) },
                            enabled = !isCurrent && !isBusy
                        ) {
                            Icon(Icons.Outlined.SwapHoriz, contentDescription = "Assign active turn")
                        }
                        if (member.uid != room.adminUid) {
                            IconButton(
                                onClick = { memberToRemove = member },
                                enabled = !isBusy
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Remove roommate",
                                    tint = StatusRejected
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    memberToRemove?.let { target ->
        ConfirmActionDialog(
            title = "Remove ${target.displayName}?",
            message = "They will lose access to \"${room.roomName}\" and be removed from the rotation order. Past duty history remains preserved.",
            confirmLabel = "Remove",
            destructive = true,
            onDismiss = { memberToRemove = null },
            onConfirm = {
                memberToRemove = null
                onRemoveMember(target)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminSettingsScreen(
    room: Room,
    activeMemberCount: Int,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSave: (name: String, rule: ApprovalRule, minApprovals: Int, reminderHour: Int) -> Unit
) {
    BackHandler { onBack() }
    var roomName by remember(room.roomName) { mutableStateOf(room.roomName) }
    var selectedRule by remember(room.approvalRule) { mutableStateOf(room.parsedApprovalRule) }
    val maxPeers = (activeMemberCount - 1).coerceAtLeast(1)
    var minApprovals by remember(room.requiredApprovals) {
        mutableIntStateOf(room.requiredApprovals.toInt().coerceIn(1, maxPeers))
    }
    var reminderHour by remember(room.reminderHour) {
        mutableIntStateOf(room.reminderHour.toInt().coerceIn(0, 23))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Room & Verification Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("General", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = roomName,
                        onValueChange = { if (it.length <= 60) roomName = it },
                        label = { Text("Room Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Daily Reminder Hour: ${reminderHour.toString().padStart(2, '0')}:00",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = reminderHour.toFloat(),
                        onValueChange = { reminderHour = it.roundToInt() },
                        valueRange = 0f..23f,
                        steps = 22
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Verification Rule", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Choose how many roommate approvals are required before a water duty is marked VERIFIED.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ApprovalRule.entries.forEach { rule ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedRule == rule,
                                onClick = { selectedRule = rule }
                            )
                            Column {
                                Text(rule.label(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    when (rule) {
                                        ApprovalRule.ALL -> "Every other active roommate must approve (default)."
                                        ApprovalRule.MAJORITY -> "More than half of other active roommates."
                                        ApprovalRule.MIN_COUNT -> "Fixed minimum number of peer approvals."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (selectedRule == ApprovalRule.MIN_COUNT) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Minimum approvals: $minApprovals (max $maxPeers)",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { if (minApprovals > 1) minApprovals-- },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("−") }
                            OutlinedButton(
                                onClick = { if (minApprovals < maxPeers) minApprovals++ },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("+") }
                        }
                    }
                }
            }

            AquaPrimaryButton(
                text = "Save Settings (Audit Logged)",
                onClick = { onSave(roomName, selectedRule, minApprovals, reminderHour) },
                enabled = !isBusy && roomName.trim().length >= 2,
                modifier = Modifier.fillMaxWidth(),
                testTag = "save_admin_settings_button"
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExcelReportsScreen(
    room: Room,
    members: List<RoomMember>,
    duties: List<Duty>,
    approvals: List<ApprovalRecord>,
    onBack: () -> Unit,
    onBuildReport: (ExportScope, String?, String?) -> List<ExcelSheet>?,
    onToast: (String, Boolean) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val currentMonth = remember { SimpleDateFormat("yyyy-MM", Locale.US).format(Date()) }
    var selectedMonth by remember { mutableStateOf(currentMonth) }
    var selectedMemberUid by remember(members) { mutableStateOf(members.firstOrNull()?.uid) }
    var showMemberMenu by remember { mutableStateOf(false) }
    var pendingSaveSheets by remember { mutableStateOf<List<ExcelSheet>?>(null) }

    val availableMonths = remember(duties) {
        (duties.mapNotNull { it.dutyDate.takeIf { d -> d.length >= 7 }?.substring(0, 7) } + currentMonth)
            .distinct().sortedDescending()
    }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        val sheets = pendingSaveSheets
        pendingSaveSheets = null
        if (uri != null && sheets != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    XlsxExporter.writeToStream(sheets, out)
                }
                onToast("Excel report (.xlsx) saved!", false)
            } catch (e: Exception) {
                onToast("Failed to save file: ${e.localizedMessage}", true)
            }
        }
    }

    fun shareExport(scope: ExportScope, extra: String? = null) {
        val sheets = onBuildReport(scope, selectedMemberUid, selectedMonth) ?: return
        try {
            val fileName = XlsxExporter.suggestedFileName(room.roomName, scope, extra)
            val intent = XlsxExporter.writeToCacheAndShare(context, fileName, sheets)
            context.startActivity(android.content.Intent.createChooser(intent, "Export Excel Report"))
            onToast("Generated $fileName", false)
        } catch (e: Exception) {
            onToast("Failed to export report: ${e.localizedMessage}", true)
        }
    }

    fun saveExport(scope: ExportScope, extra: String? = null) {
        val sheets = onBuildReport(scope, selectedMemberUid, selectedMonth) ?: return
        pendingSaveSheets = sheets
        saveLauncher.launch(XlsxExporter.suggestedFileName(room.roomName, scope, extra))
    }

    val selectedMemberName = members.firstOrNull { it.uid == selectedMemberUid }?.displayName ?: "Select Roommate"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Admin Excel Reports") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Workbook contents overview
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                border = BorderStroke(1.dp, AquaPrimary.copy(alpha = 0.25f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.TableChart, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "5-Sheet Excel Workbook (.xlsx)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Text(
                        "Live Firestore data: ${duties.size} duties • ${members.size} roommates • ${approvals.size} approval logs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                    Spacer(Modifier.height(4.dp))
                    listOf(
                        "1. Complete Duty History (12 columns)",
                        "2. Roommate Statistics",
                        "3. Monthly Report & Completion Rate",
                        "4. Pending & Rejected Requests",
                        "5. Approval & Override Audit History"
                    ).forEach { s ->
                        Text("• $s", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }

            // 1. Export All Records
            ExportOptionCard(
                title = "Export All Records",
                subtitle = "Complete room history, all roommates, stats, pending items, and approval logs.",
                accent = AquaMint,
                onShare = { shareExport(ExportScope.ALL_RECORDS) },
                onSave = { saveExport(ExportScope.ALL_RECORDS) },
                shareTag = "export_all_share_button"
            )

            // 2. Export Monthly Report
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Export Monthly Report", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Select month to generate a monthly breakdown workbook.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        availableMonths.take(3).forEach { m ->
                            FilterChip(
                                selected = selectedMonth == m,
                                onClick = { selectedMonth = m },
                                label = { Text(m) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { shareExport(ExportScope.MONTHLY_REPORT, selectedMonth) },
                            colors = ButtonDefaults.buttonColors(containerColor = AquaPrimary),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                        OutlinedButton(
                            onClick = { saveExport(ExportScope.MONTHLY_REPORT, selectedMonth) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save")
                        }
                    }
                }
            }

            // 3. Export Individual Roommate Report
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Export Individual Roommate Report", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Box {
                        OutlinedButton(
                            onClick = { showMemberMenu = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(selectedMemberName)
                        }
                        DropdownMenu(expanded = showMemberMenu, onDismissRequest = { showMemberMenu = false }) {
                            members.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text(m.displayName) },
                                    onClick = { selectedMemberUid = m.uid; showMemberMenu = false }
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { shareExport(ExportScope.INDIVIDUAL_ROOMMATE, selectedMemberName) },
                            enabled = selectedMemberUid != null,
                            colors = ButtonDefaults.buttonColors(containerColor = AquaPrimary),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                        OutlinedButton(
                            onClick = { saveExport(ExportScope.INDIVIDUAL_ROOMMATE, selectedMemberName) },
                            enabled = selectedMemberUid != null,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportOptionCard(
    title: String,
    subtitle: String,
    accent: Color,
    onShare: () -> Unit,
    onSave: () -> Unit,
    shareTag: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onShare,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(shareTag)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share .xlsx")
                }
                OutlinedButton(
                    onClick = onSave,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save File")
                }
            }
        }
    }
}
