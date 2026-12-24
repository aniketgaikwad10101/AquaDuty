package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.firebase.Timestamp
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExcelSheet(
    val name: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val colWidths: List<Int> = emptyList()
)

enum class ExportScope {
    ALL_RECORDS,
    MONTHLY_REPORT,
    INDIVIDUAL_ROOMMATE
}

/**
 * Pure Kotlin OOXML (.xlsx) workbook generator producing multi-sheet Excel files
 * with styled header rows, frozen panes, and custom column widths.
 * Zero external library bloat and 100% compatible with Excel, Google Sheets, and LibreOffice.
 */
object XlsxExporter {

    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val timeFmt = SimpleDateFormat("hh:mm a", Locale.US)
    private val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)
    private val monthLabelFmt = SimpleDateFormat("MMM yyyy", Locale.US)
    private val dateTimeFmt = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.US)

    private fun Timestamp?.fmtDate(): String = this?.toDate()?.let { dateFmt.format(it) } ?: "—"
    private fun Timestamp?.fmtTime(): String = this?.toDate()?.let { timeFmt.format(it) } ?: "—"
    private fun Timestamp?.fmtDateTime(): String = this?.toDate()?.let { dateTimeFmt.format(it) } ?: "—"

    fun buildReportSheets(
        scope: ExportScope,
        room: Room,
        members: List<RoomMember>,
        duties: List<Duty>,
        approvals: List<ApprovalRecord>,
        targetMemberUid: String? = null,
        monthKey: String? = null
    ): List<ExcelSheet> {
        val memberMap = members.associateBy { it.uid }
        val filteredDuties = when (scope) {
            ExportScope.ALL_RECORDS -> duties
            ExportScope.MONTHLY_REPORT -> {
                val targetMonth = monthKey ?: monthFmt.format(Date())
                duties.filter { it.dutyDate.startsWith(targetMonth) }
            }
            ExportScope.INDIVIDUAL_ROOMMATE -> duties.filter { it.assignedUserId == targetMemberUid }
        }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }

        val filteredApprovals = when (scope) {
            ExportScope.ALL_RECORDS -> approvals
            ExportScope.MONTHLY_REPORT -> {
                val dutyIds = filteredDuties.map { it.id }.toSet()
                approvals.filter { it.dutyId in dutyIds }
            }
            ExportScope.INDIVIDUAL_ROOMMATE -> {
                val dutyIds = filteredDuties.map { it.id }.toSet()
                approvals.filter { it.dutyId in dutyIds || it.reviewerUid == targetMemberUid }
            }
        }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }

        // Sheet 1: Complete Duty History (exact 12 requested columns)
        val sheet1 = ExcelSheet(
            name = "Complete Duty History",
            headers = listOf(
                "Duty ID",
                "Roommate Name",
                "Mobile Number",
                "Duty Date",
                "Submission Date",
                "Submission Time",
                "Verification Status",
                "Total Approvals",
                "Total Rejections",
                "Verified By",
                "Verification Date",
                "Remarks"
            ),
            colWidths = listOf(18, 20, 16, 14, 15, 13, 20, 14, 15, 20, 18, 30),
            rows = filteredDuties.map { duty ->
                val mobile = duty.assignedUserMobile.ifBlank {
                    memberMap[duty.assignedUserId]?.mobileNumber.orEmpty()
                }.ifBlank { "—" }
                val remarkText = listOfNotNull(
                    duty.remarks.takeIf { it.isNotBlank() },
                    duty.rejectionReason.takeIf { it.isNotBlank() }?.let { "Rejected: $it" }
                ).joinToString(" | ").ifBlank { "—" }
                listOf(
                    duty.dutyCode.ifBlank { duty.id },
                    duty.assignedUserName,
                    mobile,
                    duty.dutyDate,
                    duty.submittedAt.fmtDate(),
                    duty.submittedAt.fmtTime(),
                    duty.parsedStatus.label(),
                    duty.approvalsCount.toString(),
                    duty.rejectionsCount.toString(),
                    duty.verifiedByName.ifBlank { "—" },
                    duty.verifiedAt.fmtDateTime(),
                    remarkText
                )
            }
        )

        // Sheet 2: Roommate Statistics
        val relevantMembers = if (scope == ExportScope.INDIVIDUAL_ROOMMATE && targetMemberUid != null) {
            members.filter { it.uid == targetMemberUid }
        } else {
            members
        }.sortedByDescending { it.completedDuties }

        val sheet2 = ExcelSheet(
            name = "Roommate Statistics",
            headers = listOf(
                "Roommate Name",
                "Role",
                "Mobile Number",
                "Status",
                "Rotation Position",
                "Total Verified Duties",
                "Pending Duties",
                "Rejected Duties",
                "Last Verified Date"
            ),
            colWidths = listOf(22, 12, 16, 12, 16, 20, 14, 14, 20),
            rows = relevantMembers.map { m ->
                val memberDuties = filteredDuties.filter { it.assignedUserId == m.uid }
                val verifiedCount = if (scope == ExportScope.ALL_RECORDS) {
                    m.completedDuties.toInt()
                } else {
                    memberDuties.count { it.parsedStatus == DutyStatus.VERIFIED }
                }
                val pendingCount = memberDuties.count { it.parsedStatus == DutyStatus.PENDING_VERIFICATION }
                val rejectedCount = memberDuties.count { it.parsedStatus == DutyStatus.REJECTED }
                val lastVerified = memberDuties
                    .filter { it.parsedStatus == DutyStatus.VERIFIED }
                    .maxByOrNull { it.verifiedAt?.seconds ?: 0L }
                    ?.verifiedAt.fmtDateTime()
                listOf(
                    m.displayName,
                    m.role,
                    m.mobileNumber.ifBlank { "—" },
                    m.status,
                    m.rotationPosition.toString(),
                    verifiedCount.toString(),
                    pendingCount.toString(),
                    rejectedCount.toString(),
                    lastVerified
                )
            }
        )

        // Sheet 3: Monthly Report
        val byMonth = filteredDuties.groupBy {
            if (it.dutyDate.length >= 7) it.dutyDate.substring(0, 7) else monthFmt.format(Date())
        }.toSortedMap(reverseOrder())

        val sheet3 = ExcelSheet(
            name = "Monthly Report",
            headers = listOf(
                "Month",
                "Room Name",
                "Total Duties",
                "Verified",
                "Pending Verification",
                "Rejected",
                "Assigned",
                "Completion Rate %"
            ),
            colWidths = listOf(16, 22, 13, 12, 18, 12, 12, 18),
            rows = byMonth.map { (ym, list) ->
                val verified = list.count { it.parsedStatus == DutyStatus.VERIFIED }
                val pending = list.count { it.parsedStatus == DutyStatus.PENDING_VERIFICATION }
                val rejected = list.count { it.parsedStatus == DutyStatus.REJECTED }
                val assigned = list.count { it.parsedStatus == DutyStatus.ASSIGNED }
                val rate = if (list.isEmpty()) 0 else (verified * 100) / list.size
                val prettyMonth = try {
                    val d = monthFmt.parse(ym)
                    if (d != null) monthLabelFmt.format(d) else ym
                } catch (_: Exception) {
                    ym
                }
                listOf(
                    prettyMonth,
                    room.roomName,
                    list.size.toString(),
                    verified.toString(),
                    pending.toString(),
                    rejected.toString(),
                    assigned.toString(),
                    "$rate%"
                )
            }
        )

        // Sheet 4: Pending Requests
        val pendingDuties = filteredDuties.filter {
            it.parsedStatus == DutyStatus.PENDING_VERIFICATION || it.parsedStatus == DutyStatus.REJECTED
        }
        val sheet4 = ExcelSheet(
            name = "Pending Requests",
            headers = listOf(
                "Duty ID",
                "Roommate Name",
                "Duty Date",
                "Status",
                "Submitted At",
                "Approvals",
                "Required",
                "Rejections",
                "Rejection Reason"
            ),
            colWidths = listOf(18, 20, 14, 20, 20, 12, 12, 12, 32),
            rows = pendingDuties.map { d ->
                listOf(
                    d.dutyCode.ifBlank { d.id },
                    d.assignedUserName,
                    d.dutyDate,
                    d.parsedStatus.label(),
                    d.submittedAt.fmtDateTime(),
                    d.approvalsCount.toString(),
                    d.requiredApprovals.toString(),
                    d.rejectionsCount.toString(),
                    d.rejectionReason.ifBlank { "—" }
                )
            }
        )

        // Sheet 5: Approval History
        val sheet5 = ExcelSheet(
            name = "Approval History",
            headers = listOf(
                "Duty ID",
                "Assigned Roommate",
                "Reviewer Name",
                "Decision",
                "Reason / Note",
                "Timestamp"
            ),
            colWidths = listOf(18, 22, 22, 18, 32, 22),
            rows = filteredApprovals.map { a ->
                listOf(
                    a.dutyCode.ifBlank { a.dutyId },
                    a.assignedUserName,
                    a.reviewerName,
                    a.decision,
                    a.reason.ifBlank { "—" },
                    a.createdAt.fmtDateTime()
                )
            }
        )

        return listOf(sheet1, sheet2, sheet3, sheet4, sheet5)
    }

    fun generateXlsxBytes(sheets: List<ExcelSheet>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            fun putXml(entryName: String, content: String) {
                zip.putNextEntry(ZipEntry(entryName))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            putXml("[Content_Types].xml", contentTypesXml(sheets.size))
            putXml("_rels/.rels", rootRelsXml())
            putXml("xl/workbook.xml", workbookXml(sheets))
            putXml("xl/_rels/workbook.xml.rels", workbookRelsXml(sheets.size))
            putXml("xl/styles.xml", stylesXml())

            sheets.forEachIndexed { idx, sheet ->
                putXml("xl/worksheets/sheet${idx + 1}.xml", sheetXml(sheet))
            }
        }
        return baos.toByteArray()
    }

    fun writeToStream(sheets: List<ExcelSheet>, outputStream: OutputStream) {
        outputStream.use { it.write(generateXlsxBytes(sheets)) }
    }

    fun writeToCacheAndShare(context: Context, fileName: String, sheets: List<ExcelSheet>): Intent {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(generateXlsxBytes(sheets))
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName.removeSuffix(".xlsx"))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun suggestedFileName(roomName: String, scope: ExportScope, extra: String? = null): String {
        val cleanRoom = roomName.replace(Regex("[^a-zA-Z0-9]+"), "_").trim('_').ifBlank { "AquaDuty" }
        val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        return when (scope) {
            ExportScope.ALL_RECORDS -> "AquaDuty_${cleanRoom}_All_$stamp.xlsx"
            ExportScope.MONTHLY_REPORT -> "AquaDuty_${cleanRoom}_${extra ?: stamp}.xlsx"
            ExportScope.INDIVIDUAL_ROOMMATE -> {
                val cleanPerson = extra?.replace(Regex("[^a-zA-Z0-9]+"), "_")?.trim('_').orEmpty()
                "AquaDuty_${cleanRoom}_${cleanPerson}_$stamp.xlsx"
            }
        }
    }

    private fun xmlEscape(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\n', '\r', '\t' -> append(' ')
                else -> if (ch.code >= 0x20) append(ch)
            }
        }
    }

    private fun colLetter(zeroBasedIndex: Int): String {
        var n = zeroBasedIndex + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun contentTypesXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("""</Types>""")
    }

    private fun rootRelsXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    private fun workbookXml(sheets: List<ExcelSheet>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("<sheets>")
        sheets.forEachIndexed { i, s ->
            val safeName = xmlEscape(s.name.take(31))
            append("""<sheet name="$safeName" sheetId="${i + 1}" r:id="rId${i + 1}"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun workbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("""</Relationships>""")
    }

    private fun stylesXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
            """<fonts count="2">""" +
            """<font><sz val="11"/><color rgb="FF0F172A"/><name val="Calibri"/></font>""" +
            """<font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>""" +
            """</fonts>""" +
            """<fills count="4">""" +
            """<fill><patternFill patternType="none"/></fill>""" +
            """<fill><patternFill patternType="gray125"/></fill>""" +
            """<fill><patternFill patternType="solid"><fgColor rgb="FF0284C7"/></patternFill></fill>""" +
            """<fill><patternFill patternType="solid"><fgColor rgb="FFF0F9FF"/></patternFill></fill>""" +
            """</fills>""" +
            """<borders count="2">""" +
            """<border><left/><right/><top/><bottom/><diagonal/></border>""" +
            """<border><left style="thin"><color rgb="FFCBD5E1"/></left><right style="thin"><color rgb="FFCBD5E1"/></right><top style="thin"><color rgb="FFCBD5E1"/></top><bottom style="thin"><color rgb="FFCBD5E1"/></bottom><diagonal/></border>""" +
            """</borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="4">""" +
            """<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/>""" +
            """<xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"><alignment vertical="center" wrapText="1"/></xf>""" +
            """<xf numFmtId="0" fontId="0" fillId="3" borderId="1" xfId="0" applyFill="1" applyBorder="1"/>""" +
            """<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/>""" +
            """</cellXfs>""" +
            """</styleSheet>"""

    private fun sheetXml(sheet: ExcelSheet): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        if (sheet.colWidths.isNotEmpty() || sheet.headers.isNotEmpty()) {
            append("<cols>")
            sheet.headers.indices.forEach { i ->
                val width = sheet.colWidths.getOrNull(i) ?: 18
                append("""<col min="${i + 1}" max="${i + 1}" width="$width" customWidth="1"/>""")
            }
            append("</cols>")
        }
        append("<sheetData>")

        // Header row (style index 1 = Aqua blue bold white)
        append("""<row r="1" ht="24" customHeight="1">""")
        sheet.headers.forEachIndexed { colIdx, text ->
            val ref = "${colLetter(colIdx)}1"
            append("""<c r="$ref" t="inlineStr" s="1"><is><t>${xmlEscape(text)}</t></is></c>""")
        }
        append("</row>")

        // Data rows (zebra tint style 2 / plain style 3)
        sheet.rows.forEachIndexed { rIdx, row ->
            val excelRow = rIdx + 2
            val styleIdx = if (rIdx % 2 == 1) 2 else 3
            append("""<row r="$excelRow">""")
            row.forEachIndexed { colIdx, text ->
                val ref = "${colLetter(colIdx)}$excelRow"
                append("""<c r="$ref" t="inlineStr" s="$styleIdx"><is><t>${xmlEscape(text)}</t></is></c>""")
            }
            append("</row>")
        }

        append("</sheetData></worksheet>")
    }
}
