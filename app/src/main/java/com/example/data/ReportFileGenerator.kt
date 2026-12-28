package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ReportVehicleRow(
    val vehicleName: String,
    val plateNumber: String,
    val status: String,
    val distanceKm: Double,
    val topSpeedKmh: Int,
    val moveDuration: String,
    val stopDuration: String,
    val idleDuration: String,
    val address: String
)

object ReportFileGenerator {

    fun writeServerBytes(
        context: Context,
        bytes: ByteArray,
        fileName: String
    ): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, sanitizeFileName(fileName))
        FileOutputStream(file).use { it.write(bytes) }
        return file
    }

    fun generateLocalReportFile(
        context: Context,
        reportTitle: String,
        reportType: ReportTypeOption,
        format: ReportFileFormat,
        fromDate: String,
        toDate: String,
        rows: List<ReportVehicleRow>,
        unitSuffix: String,
        speedUnit: String,
        factor: Double
    ): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val baseName = sanitizeFileName("${reportType.title.replace(" ", "_")}_$timestamp.${format.extension}")
        val file = File(dir, baseName)

        when (format) {
            ReportFileFormat.HTML -> {
                val html = buildHtmlReport(reportTitle, reportType, fromDate, toDate, rows, unitSuffix, speedUnit, factor)
                file.writeText(html, Charsets.UTF_8)
            }
            ReportFileFormat.JSON -> {
                val json = buildJsonReport(reportTitle, reportType, fromDate, toDate, rows, unitSuffix, speedUnit, factor)
                file.writeText(json, Charsets.UTF_8)
            }
            ReportFileFormat.XLS -> {
                // Spreadsheet HTML saved as .xls opens cleanly in Excel & mobile office viewers
                val xlsHtml = buildHtmlReport(reportTitle, reportType, fromDate, toDate, rows, unitSuffix, speedUnit, factor)
                file.writeText(xlsHtml, Charsets.UTF_8)
            }
            ReportFileFormat.XLSX -> {
                val xlsxBytes = buildMinimalXlsx(reportTitle, reportType, fromDate, toDate, rows, unitSuffix, speedUnit, factor)
                FileOutputStream(file).use { it.write(xlsxBytes) }
            }
            ReportFileFormat.PDF -> {
                writePdfReport(
                    file = file,
                    landscape = false,
                    reportTitle = reportTitle,
                    reportType = reportType,
                    fromDate = fromDate,
                    toDate = toDate,
                    rows = rows,
                    unitSuffix = unitSuffix,
                    speedUnit = speedUnit,
                    factor = factor
                )
            }
            ReportFileFormat.PDF_LAND -> {
                writePdfReport(
                    file = file,
                    landscape = true,
                    reportTitle = reportTitle,
                    reportType = reportType,
                    fromDate = fromDate,
                    toDate = toDate,
                    rows = rows,
                    unitSuffix = unitSuffix,
                    speedUnit = speedUnit,
                    factor = factor
                )
            }
        }
        return file
    }

    fun openReportFile(context: Context, file: File, mimeType: String): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (viewIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(viewIntent)
                true
            } else {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, file.name)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(shareIntent, "Open / Share Report").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
                true
            }
        }.getOrDefault(false)
    }

    private fun buildHtmlReport(
        reportTitle: String,
        reportType: ReportTypeOption,
        fromDate: String,
        toDate: String,
        rows: List<ReportVehicleRow>,
        unitSuffix: String,
        speedUnit: String,
        factor: Double
    ): String {
        val dateLabel = if (fromDate == toDate) fromDate else "$fromDate to $toDate"
        val totalDist = rows.sumOf { it.distanceKm * factor }
        val sb = StringBuilder()
        sb.append("<!DOCTYPE html><html><head><meta charset=\"utf-8\">")
        sb.append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
        sb.append("<title>VIP GPS - ${escapeXml(reportTitle)}</title>")
        sb.append("<style>")
        sb.append("body{font-family:sans-serif;margin:20px;color:#111827;background:#f8fafc;}")
        sb.append(".hdr{background:#d91e2a;color:#fff;padding:16px 20px;border-radius:10px;margin-bottom:16px;}")
        sb.append(".hdr h1{margin:0;font-size:20px;} .hdr p{margin:6px 0 0 0;font-size:13px;opacity:0.95;}")
        sb.append("table{width:100%;border-collapse:collapse;background:#fff;border-radius:8px;overflow:hidden;}")
        sb.append("th,td{border:1px solid #e2e8f0;padding:10px 12px;text-align:left;font-size:13px;}")
        sb.append("th{background:#111827;color:#fff;font-weight:600;}")
        sb.append("tr:nth-child(even){background:#f8fafc;}")
        sb.append("</style></head><body>")
        sb.append("<div class=\"hdr\"><h1>VIP GPS • ${escapeXml(reportType.title)}</h1>")
        sb.append("<p>Date: ${escapeXml(dateLabel)} • Vehicles: ${rows.size} • Total Distance: ${String.format(Locale.US, "%.2f %s", totalDist, unitSuffix)}</p></div>")
        sb.append("<table><thead><tr>")
        sb.append("<th>#</th><th>Vehicle</th><th>Status</th><th>Distance ($unitSuffix)</th><th>Top Speed ($speedUnit)</th><th>Move</th><th>Stop</th><th>Idle</th><th>Location</th>")
        sb.append("</tr></thead><tbody>")
        rows.forEachIndexed { index, r ->
            sb.append("<tr>")
            sb.append("<td>${index + 1}</td>")
            sb.append("<td><b>${escapeXml(r.vehicleName)}</b></td>")
            sb.append("<td>${escapeXml(r.status)}</td>")
            sb.append("<td>${String.format(Locale.US, "%.2f", r.distanceKm * factor)}</td>")
            sb.append("<td>${(r.topSpeedKmh * factor).toInt()}</td>")
            sb.append("<td>${escapeXml(r.moveDuration)}</td>")
            sb.append("<td>${escapeXml(r.stopDuration)}</td>")
            sb.append("<td>${escapeXml(r.idleDuration)}</td>")
            sb.append("<td>${escapeXml(r.address)}</td>")
            sb.append("</tr>")
        }
        sb.append("</tbody></table></body></html>")
        return sb.toString()
    }

    private fun buildJsonReport(
        reportTitle: String,
        reportType: ReportTypeOption,
        fromDate: String,
        toDate: String,
        rows: List<ReportVehicleRow>,
        unitSuffix: String,
        speedUnit: String,
        factor: Double
    ): String {
        val root = JSONObject()
        root.put("brand", "VIP GPS")
        root.put("title", reportTitle)
        root.put("report_type", reportType.title)
        root.put("from_date", fromDate)
        root.put("to_date", toDate)
        root.put("distance_unit", unitSuffix)
        root.put("speed_unit", speedUnit)
        root.put("total_distance", String.format(Locale.US, "%.2f", rows.sumOf { it.distanceKm * factor }).toDouble())
        val items = JSONArray()
        rows.forEach { r ->
            items.put(
                JSONObject().apply {
                    put("vehicle_name", r.vehicleName)
                    put("plate_number", r.plateNumber)
                    put("status", r.status)
                    put("distance", String.format(Locale.US, "%.2f", r.distanceKm * factor).toDouble())
                    put("top_speed", (r.topSpeedKmh * factor).toInt())
                    put("move_duration", r.moveDuration)
                    put("stop_duration", r.stopDuration)
                    put("idle_duration", r.idleDuration)
                    put("address", r.address)
                }
            )
        }
        root.put("vehicles", items)
        return root.toString(2)
    }

    private fun buildMinimalXlsx(
        reportTitle: String,
        reportType: ReportTypeOption,
        fromDate: String,
        toDate: String,
        rows: List<ReportVehicleRow>,
        unitSuffix: String,
        speedUnit: String,
        factor: Double
    ): ByteArray {
        val dateLabel = if (fromDate == toDate) fromDate else "$fromDate to $toDate"
        val sheetRows = mutableListOf<List<String>>()
        sheetRows.add(listOf("VIP GPS - ${reportType.title}", "Date: $dateLabel", "Vehicles: ${rows.size}"))
        sheetRows.add(listOf("#", "Vehicle", "Status", "Distance ($unitSuffix)", "Top Speed ($speedUnit)", "Move", "Stop", "Idle", "Location"))
        rows.forEachIndexed { idx, r ->
            sheetRows.add(
                listOf(
                    (idx + 1).toString(),
                    r.vehicleName,
                    r.status,
                    String.format(Locale.US, "%.2f", r.distanceKm * factor),
                    ((r.topSpeedKmh * factor).toInt()).toString(),
                    r.moveDuration,
                    r.stopDuration,
                    r.idleDuration,
                    r.address
                )
            )
        }

        val sheetXml = StringBuilder()
        sheetXml.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sheetXml.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        sheetRows.forEachIndexed { rIdx, cols ->
            val rowNum = rIdx + 1
            sheetXml.append("""<row r="$rowNum">""")
            cols.forEachIndexed { cIdx, value ->
                val colRef = "${colLetter(cIdx)}$rowNum"
                sheetXml.append("""<c r="$colRef" t="inlineStr"><is><t>${escapeXml(value)}</t></is></c>""")
            }
            sheetXml.append("</row>")
        }
        sheetXml.append("</sheetData></worksheet>")

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>""".trimIndent()

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""".trimIndent()

        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="VIP GPS Report" sheetId="1" r:id="rId1"/></sheets>
</workbook>""".trimIndent()

        val wbRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>""".trimIndent()

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun put(entryName: String, content: String) {
                zos.putNextEntry(ZipEntry(entryName))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            put("[Content_Types].xml", contentTypes)
            put("_rels/.rels", rootRels)
            put("xl/workbook.xml", workbook)
            put("xl/_rels/workbook.xml.rels", wbRels)
            put("xl/worksheets/sheet1.xml", sheetXml.toString())
        }
        return baos.toByteArray()
    }

    private fun writePdfReport(
        file: File,
        landscape: Boolean,
        reportTitle: String,
        reportType: ReportTypeOption,
        fromDate: String,
        toDate: String,
        rows: List<ReportVehicleRow>,
        unitSuffix: String,
        speedUnit: String,
        factor: Double
    ) {
        val pageWidth = if (landscape) 842 else 595
        val pageHeight = if (landscape) 595 else 842
        val margin = 28f
        val doc = PdfDocument()

        val headerBgPaint = Paint().apply { color = Color.parseColor("#D91E2A") }
        val headerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 10.5f
        }
        val thBgPaint = Paint().apply { color = Color.parseColor("#111827") }
        val thTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 9.2f
        }
        val stripePaint = Paint().apply { color = Color.parseColor("#F4F7FC") }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 0.8f
        }

        val dateLabel = if (fromDate == toDate) fromDate else "$fromDate → $toDate"
        val totalDist = rows.sumOf { it.distanceKm * factor }

        var pageNum = 1
        var rowIndex = 0
        val rowHeight = 24f

        while (rowIndex < rows.size || pageNum == 1) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            val contentWidth = pageWidth - margin * 2f

            var y = margin
            if (pageNum == 1) {
                canvas.drawRoundRect(margin, y, margin + contentWidth, y + 54f, 8f, 8f, headerBgPaint)
                canvas.drawText("VIP GPS • ${reportType.title}", margin + 14f, y + 22f, headerTitlePaint)
                canvas.drawText(
                    "$reportTitle  |  Date: $dateLabel  |  Total: ${String.format(Locale.US, "%.2f %s", totalDist, unitSuffix)}",
                    margin + 14f,
                    y + 40f,
                    headerSubPaint
                )
                y += 66f
            }

            // Table Header
            val colX = if (landscape) {
                floatArrayOf(margin, margin + 28f, margin + 170f, margin + 240f, margin + 320f, margin + 395f, margin + 465f, margin + 535f, margin + 605f)
            } else {
                floatArrayOf(margin, margin + 24f, margin + 144f, margin + 206f, margin + 276f, margin + 340f, margin + 402f, margin + 462f)
            }

            canvas.drawRect(margin, y, margin + contentWidth, y + 22f, thBgPaint)
            canvas.drawText("#", colX[0] + 4f, y + 15f, thTextPaint)
            canvas.drawText("Vehicle", colX[1] + 4f, y + 15f, thTextPaint)
            canvas.drawText("Status", colX[2] + 4f, y + 15f, thTextPaint)
            canvas.drawText("Dist ($unitSuffix)", colX[3] + 4f, y + 15f, thTextPaint)
            canvas.drawText("Max ($speedUnit)", colX[4] + 4f, y + 15f, thTextPaint)
            canvas.drawText("Move", colX[5] + 4f, y + 15f, thTextPaint)
            canvas.drawText("Stop", colX[6] + 4f, y + 15f, thTextPaint)
            if (landscape) {
                canvas.drawText("Idle", colX[7] + 4f, y + 15f, thTextPaint)
                canvas.drawText("Location", colX[8] + 4f, y + 15f, thTextPaint)
            } else {
                canvas.drawText("Idle", colX[7] + 4f, y + 15f, thTextPaint)
            }
            y += 22f

            while (rowIndex < rows.size && y + rowHeight <= pageHeight - margin) {
                val r = rows[rowIndex]
                if (rowIndex % 2 == 1) {
                    canvas.drawRect(margin, y, margin + contentWidth, y + rowHeight, stripePaint)
                }
                canvas.drawLine(margin, y + rowHeight, margin + contentWidth, y + rowHeight, borderPaint)
                canvas.drawText((rowIndex + 1).toString(), colX[0] + 4f, y + 16f, cellTextPaint)
                canvas.drawText(r.vehicleName.take(20), colX[1] + 4f, y + 16f, cellTextPaint)
                canvas.drawText(r.status.take(10), colX[2] + 4f, y + 16f, cellTextPaint)
                canvas.drawText(String.format(Locale.US, "%.2f", r.distanceKm * factor), colX[3] + 4f, y + 16f, cellTextPaint)
                canvas.drawText(((r.topSpeedKmh * factor).toInt()).toString(), colX[4] + 4f, y + 16f, cellTextPaint)
                canvas.drawText(r.moveDuration.take(10), colX[5] + 4f, y + 16f, cellTextPaint)
                canvas.drawText(r.stopDuration.take(10), colX[6] + 4f, y + 16f, cellTextPaint)
                if (landscape) {
                    canvas.drawText(r.idleDuration.take(10), colX[7] + 4f, y + 16f, cellTextPaint)
                    canvas.drawText(r.address.take(36), colX[8] + 4f, y + 16f, cellTextPaint)
                } else {
                    canvas.drawText(r.idleDuration.take(10), colX[7] + 4f, y + 16f, cellTextPaint)
                }
                y += rowHeight
                rowIndex++
            }

            doc.finishPage(page)
            pageNum++
            if (rows.isEmpty()) break
        }

        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
    }

    private fun colLetter(idx: Int): String {
        return ('A' + idx).toString()
    }

    private fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("[^A-Za-z0-9._-]"), "_")
    }
}
