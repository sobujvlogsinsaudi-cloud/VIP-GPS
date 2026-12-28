package com.example.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.VisibleForTesting
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PrintableReportDocument(
    val jobName: String,
    val title: String,
    val subtitle: String,
    val summaryPairs: List<Pair<String, String>>,
    val tableTitle: String,
    val tableHeaders: List<String>,
    val columnWeights: List<Float>,
    val tableRows: List<List<String>>,
    val footerNote: String? = null
)

object ReportPdfPrinter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 28f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2f

    fun printOrSharePdf(
        context: Context,
        document: PrintableReportDocument,
        onStatus: (startedPrintDialog: Boolean, message: String) -> Unit
    ) {
        val activity = findActivity(context)
        val printManager = activity?.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (activity != null && printManager != null) {
            val started = runCatching {
                val adapter = PdfReportPrintAdapter(document)
                val attributes = PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                    .build()
                printManager.print(document.jobName, adapter, attributes)
                true
            }.getOrDefault(false)
            if (started) {
                onStatus(true, document.title)
                return
            }
        }

        // Fallback for non-Activity / headless contexts: generate & open cached PDF via FileProvider
        val fallbackFile = generatePdfFile(context, document)
        val opened = ReportFileGenerator.openReportFile(context, fallbackFile, "application/pdf")
        onStatus(false, if (opened) fallbackFile.name else fallbackFile.absolutePath)
    }

    @VisibleForTesting
    fun generatePdfFile(context: Context, document: PrintableReportDocument): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeBase = document.jobName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val file = File(dir, "${safeBase}_$ts.pdf")
        FileOutputStream(file).use { out ->
            renderDocumentToStream(document, out)
        }
        return file
    }

    internal interface PageCanvasSink {
        fun startPage(width: Int, height: Int, pageNumber: Int): Canvas
        fun finishPage()
    }

    fun renderDocumentToStream(document: PrintableReportDocument, outputStream: OutputStream) {
        val pdf = PdfDocument()
        try {
            var currentPage: PdfDocument.Page? = null
            val sink = object : PageCanvasSink {
                override fun startPage(width: Int, height: Int, pageNumber: Int): Canvas {
                    val info = PdfDocument.PageInfo.Builder(width, height, pageNumber).create()
                    val page = pdf.startPage(info)
                    currentPage = page
                    return page.canvas
                }

                override fun finishPage() {
                    currentPage?.let { pdf.finishPage(it) }
                    currentPage = null
                }
            }
            val pages = renderPagesWithSink(document, sink)
            if (pages == 0) {
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
                val page = pdf.startPage(pageInfo)
                drawHeaderBanner(page.canvas, document, MARGIN)
                pdf.finishPage(page)
            }
            pdf.writeTo(outputStream)
        } finally {
            pdf.close()
        }
    }

    @VisibleForTesting
    internal fun renderPagesWithSink(document: PrintableReportDocument, sink: PageCanvasSink): Int {
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5A6577")
            textSize = 8.5f
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val thBgPaint = Paint().apply { color = Color.parseColor("#0F172A") }
        val thTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 8.5f
        }
        val stripePaint = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val cardBgPaint = Paint().apply { color = Color.parseColor("#F4F6FA") }
        val cardBorderPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 0.7f
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 8f
        }

        val colWidths = computeColumnWidths(document.columnWeights, document.tableHeaders.size)
        val totalRows = document.tableRows.size
        var rowIndex = 0
        var pageNumber = 1
        val bottomLimit = PAGE_HEIGHT - MARGIN - 24f

        while (pageNumber == 1 || rowIndex < totalRows) {
            val canvas = sink.startPage(PAGE_WIDTH, PAGE_HEIGHT, pageNumber)
            var y = MARGIN

            if (pageNumber == 1) {
                y = drawHeaderBanner(canvas, document, y) + 12f
                if (document.summaryPairs.isNotEmpty()) {
                    val colGap = 8f
                    val boxWidth = (CONTENT_WIDTH - colGap) / 2f
                    val boxHeight = 40f
                    var idx = 0
                    while (idx < document.summaryPairs.size) {
                        val leftPair = document.summaryPairs[idx]
                        val rightPair = document.summaryPairs.getOrNull(idx + 1)
                        if (y + boxHeight > bottomLimit) break

                        drawSummaryBox(canvas, MARGIN, y, boxWidth, boxHeight, leftPair.first, leftPair.second, cardBgPaint, cardBorderPaint, labelPaint, valuePaint)
                        if (rightPair != null) {
                            drawSummaryBox(canvas, MARGIN + boxWidth + colGap, y, boxWidth, boxHeight, rightPair.first, rightPair.second, cardBgPaint, cardBorderPaint, labelPaint, valuePaint)
                        }
                        y += boxHeight + 7f
                        idx += 2
                    }
                    y += 6f
                }
            } else {
                canvas.drawText(
                    "VIP GPS • ${document.title}",
                    MARGIN,
                    y + 10f,
                    sectionTitlePaint
                )
                y += 18f
            }

            if (document.tableHeaders.isNotEmpty()) {
                if (pageNumber == 1 && document.tableTitle.isNotBlank() && y + 18f < bottomLimit) {
                    canvas.drawText(document.tableTitle, MARGIN, y + 10f, sectionTitlePaint)
                    y += 16f
                }
                val headerHeight = 22f
                if (y + headerHeight <= bottomLimit) {
                    canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + headerHeight, thBgPaint)
                    var cx = MARGIN
                    document.tableHeaders.forEachIndexed { colIdx, header ->
                        val cw = colWidths[colIdx]
                        drawSingleLineTruncated(canvas, header, cx + 5f, y + 14.5f, cw - 10f, thTextPaint)
                        cx += cw
                    }
                    y += headerHeight
                }

                if (totalRows == 0 && pageNumber == 1) {
                    canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 24f, stripePaint)
                    canvas.drawText("No records for the selected period.", MARGIN + 8f, y + 15f, cellTextPaint)
                    y += 24f
                } else {
                    while (rowIndex < totalRows) {
                        val row = document.tableRows[rowIndex]
                        val layouts = row.mapIndexed { colIdx, text ->
                            val cw = (colWidths.getOrElse(colIdx) { 60f } - 10f).coerceAtLeast(16f).toInt()
                            StaticLayout.Builder.obtain(text, 0, text.length, cellTextPaint, cw)
                                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                                .setLineSpacing(1.5f, 1.0f)
                                .setMaxLines(3)
                                .build()
                        }
                        val rowHeight = (layouts.maxOfOrNull { it.height }?.toFloat() ?: 12f).coerceAtLeast(14f) + 10f
                        if (y + rowHeight > bottomLimit) {
                            break
                        }
                        if (rowIndex % 2 == 1) {
                            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + rowHeight, stripePaint)
                        }
                        canvas.drawLine(MARGIN, y + rowHeight, MARGIN + CONTENT_WIDTH, y + rowHeight, dividerPaint)

                        var cx = MARGIN
                        layouts.forEachIndexed { colIdx, layout ->
                            canvas.save()
                            canvas.translate(cx + 5f, y + 5f)
                            layout.draw(canvas)
                            canvas.restore()
                            cx += colWidths.getOrElse(colIdx) { 60f }
                        }
                        y += rowHeight
                        rowIndex++
                    }
                }
            }

            if (rowIndex >= totalRows && !document.footerNote.isNullOrBlank() && y + 20f <= bottomLimit) {
                y += 10f
                canvas.drawText(document.footerNote, MARGIN, y + 8f, footerPaint)
            }

            val stamp = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date())
            canvas.drawLine(MARGIN, PAGE_HEIGHT - MARGIN - 14f, MARGIN + CONTENT_WIDTH, PAGE_HEIGHT - MARGIN - 14f, dividerPaint)
            canvas.drawText("VIP GPS • Global Track Scrutiny ($stamp)", MARGIN, PAGE_HEIGHT - MARGIN - 3f, footerPaint)
            val pageStr = "Page $pageNumber"
            val pageStrWidth = footerPaint.measureText(pageStr)
            canvas.drawText(pageStr, MARGIN + CONTENT_WIDTH - pageStrWidth, PAGE_HEIGHT - MARGIN - 3f, footerPaint)

            sink.finishPage()
            pageNumber++
            if (totalRows == 0) break
        }

        return pageNumber - 1
    }

    private fun drawHeaderBanner(canvas: Canvas, document: PrintableReportDocument, startY: Float): Float {
        val bgPaint = Paint().apply { color = Color.parseColor("#D91E2A") }
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFE4E6")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 10f
        }
        val bannerHeight = 62f
        canvas.drawRoundRect(MARGIN, startY, MARGIN + CONTENT_WIDTH, startY + bannerHeight, 8f, 8f, bgPaint)
        canvas.drawText("VIP GPS  •  GLOBAL TRACK SCRUTINY", MARGIN + 14f, startY + 18f, brandPaint)
        drawSingleLineTruncated(canvas, document.title, MARGIN + 14f, startY + 37f, CONTENT_WIDTH - 28f, titlePaint)
        drawSingleLineTruncated(canvas, document.subtitle, MARGIN + 14f, startY + 52f, CONTENT_WIDTH - 28f, subPaint)
        return startY + bannerHeight
    }

    private fun drawSummaryBox(
        canvas: Canvas,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        label: String,
        value: String,
        bgPaint: Paint,
        borderPaint: Paint,
        labelPaint: TextPaint,
        valuePaint: TextPaint
    ) {
        canvas.drawRoundRect(x, y, x + width, y + height, 6f, 6f, bgPaint)
        canvas.drawRoundRect(x, y, x + width, y + height, 6f, 6f, borderPaint)
        drawSingleLineTruncated(canvas, label, x + 10f, y + 14f, width - 20f, labelPaint)
        drawSingleLineTruncated(canvas, value, x + 10f, y + 31f, width - 20f, valuePaint)
    }

    private fun drawSingleLineTruncated(
        canvas: Canvas,
        text: String,
        x: Float,
        baselineY: Float,
        maxWidth: Float,
        paint: TextPaint
    ) {
        if (maxWidth <= 4f) return
        val clipped = android.text.TextUtils.ellipsize(
            text,
            paint,
            maxWidth,
            android.text.TextUtils.TruncateAt.END
        ).toString()
        canvas.drawText(clipped, x, baselineY, paint)
    }

    private fun computeColumnWidths(weights: List<Float>, count: Int): List<Float> {
        if (count <= 0) return emptyList()
        val effective = if (weights.size == count) weights else List(count) { 1f }
        val sum = effective.sum().coerceAtLeast(1f)
        return effective.map { (it / sum) * CONTENT_WIDTH }
    }

    private fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    private class PdfReportPrintAdapter(
        private val document: PrintableReportDocument
    ) : PrintDocumentAdapter() {
        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback?,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onLayoutCancelled()
                return
            }
            val safeName = document.jobName.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".pdf"
            val info = PrintDocumentInfo.Builder(safeName)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .build()
            callback?.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor?,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onWriteCancelled()
                return
            }
            if (destination == null) {
                callback?.onWriteFailed("Print destination unavailable")
                return
            }
            runCatching {
                FileOutputStream(destination.fileDescriptor).use { out ->
                    renderDocumentToStream(document, out)
                }
            }.onSuccess {
                callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            }.onFailure { err ->
                callback?.onWriteFailed(err.message ?: "Unable to render PDF")
            }
        }
    }

    // Builders for each report option

    fun fromMileageReport(
        report: MileageReportResult,
        factor: Double,
        unitSuffix: String,
        speedUnit: String
    ): PrintableReportDocument {
        val dateRange = if (report.fromDate == report.toDate) report.fromDate else "${report.fromDate} to ${report.toDate}"
        val summaryPairs = buildList {
            add("Total distance" to String.format(Locale.US, "%.2f %s", report.totalDistanceKm * factor, unitSuffix))
            add("Top speed" to "${(report.topSpeedKmh * factor).toInt()} $speedUnit")
            add("Move duration" to report.moveDurationLabel)
            add("Stop / Idle" to "${report.stopDurationLabel} / ${report.idleDurationLabel}")
            add(
                "Estimated fuel cost" to (report.estimatedFuelCost?.let {
                    String.format(Locale.US, "%.2f %s", it, report.currencyCode)
                } ?: "—")
            )
            add(
                "Estimated fuel" to (report.estimatedFuelLitres?.let {
                    String.format(Locale.US, "%.2f L", it)
                } ?: "—")
            )
        }
        val (tableTitle, headers, weights, rows) = if (report.isAllVehicles && report.vehicleBreakdown.isNotEmpty()) {
            Quad(
                "By Vehicle Breakdown",
                listOf("#", "Vehicle", "Distance", "Top Speed", "Move", "Est. Fuel"),
                listOf(0.6f, 2.5f, 1.5f, 1.3f, 1.8f, 1.8f),
                report.vehicleBreakdown.mapIndexed { idx, row ->
                    val fuelStr = row.estimatedFuelCost?.let {
                        String.format(Locale.US, "%.0f %s", it, report.currencyCode)
                    } ?: "—"
                    listOf(
                        (idx + 1).toString(),
                        row.vehicleName,
                        String.format(Locale.US, "%.2f %s", row.distanceKm * factor, unitSuffix),
                        "${(row.topSpeedKmh * factor).toInt()} $speedUnit",
                        row.moveDurationLabel,
                        fuelStr
                    )
                }
            )
        } else {
            Quad(
                "Day-by-Day Mileage",
                listOf("Day", "Date", "Distance", "Top Speed", "Est. Fuel Cost"),
                listOf(1.4f, 1.8f, 1.8f, 1.5f, 1.8f),
                report.dailyBreakdown.map { day ->
                    listOf(
                        day.dayLabel,
                        day.dateIso,
                        String.format(Locale.US, "%.2f %s", day.distanceKm * factor, unitSuffix),
                        "${(day.topSpeedKmh * factor).toInt()} $speedUnit",
                        day.estimatedFuelCost?.let {
                            String.format(Locale.US, "%.2f %s", it, report.currencyCode)
                        } ?: "—"
                    )
                }
            )
        }
        return PrintableReportDocument(
            jobName = "VIP_GPS_Mileage_${report.vehicleName}",
            title = "Mileage Report",
            subtitle = "${report.vehicleName}  •  $dateRange",
            summaryPairs = summaryPairs,
            tableTitle = tableTitle,
            tableHeaders = headers,
            columnWeights = weights,
            tableRows = rows
        )
    }

    fun fromTripHistoryReport(
        report: TripHistoryReportResult,
        factor: Double,
        unitSuffix: String,
        speedUnit: String
    ): PrintableReportDocument {
        val dateRange = if (report.fromDate == report.toDate) report.fromDate else "${report.fromDate} to ${report.toDate}"
        val summaryPairs = listOf(
            "Total trips" to "${report.totalTrips}",
            "Avg trips / day" to String.format(Locale.US, "%.1f", report.averageTripsPerDay),
            "Total distance" to String.format(Locale.US, "%.2f %s", report.totalDistanceKm * factor, unitSuffix),
            "Move duration" to report.totalMoveLabel,
            "Active days" to "${report.activeDays} / ${report.dailyBreakdown.size}",
            "Top speed" to "${(report.topSpeedKmh * factor).toInt()} $speedUnit"
        )
        val allTrips = report.dailyBreakdown.flatMap { day ->
            if (day.trips.isEmpty()) {
                listOf(
                    listOf(day.dateIso, "0", "—", "No trips", "0.00 $unitSuffix", "—")
                )
            } else {
                day.trips.map { trip ->
                    val routeStr = listOfNotNull(
                        trip.startPlaceLabel?.takeIf { it.isNotBlank() },
                        trip.endPlaceLabel?.takeIf { it.isNotBlank() }
                    ).joinToString(" -> ").ifBlank {
                        String.format(Locale.US, "%.4f,%.4f", trip.startLat, trip.startLng)
                    }
                    listOf(
                        "${day.dayLabel} (${day.tripCount})",
                        if (report.isAllVehicles) "${trip.vehicleName} #${trip.tripNumber}" else "#${trip.tripNumber}",
                        "${trip.startTimeLabel} - ${trip.endTimeLabel}",
                        trip.durationLabel,
                        String.format(Locale.US, "%.2f %s", trip.distanceKm * factor, unitSuffix),
                        routeStr
                    )
                }
            }
        }
        return PrintableReportDocument(
            jobName = "VIP_GPS_Trip_History_${report.vehicleName}",
            title = "Trip History Report",
            subtitle = "${report.vehicleName}  •  $dateRange",
            summaryPairs = summaryPairs,
            tableTitle = "Daily Trips Breakdown",
            tableHeaders = listOf("Date (Count)", "Trip", "Time Window", "Duration", "Distance", "Route / Place"),
            columnWeights = listOf(1.6f, 1.3f, 2.0f, 1.3f, 1.2f, 2.6f),
            tableRows = allTrips
        )
    }

    fun fromEngineOnOffReport(
        report: EngineOnOffReport,
        factor: Double,
        unitSuffix: String,
        speedUnit: String
    ): PrintableReportDocument {
        val dateRange = if (report.fromDate == report.toDate) report.fromDate else "${report.fromDate} to ${report.toDate}"
        val summaryPairs = listOf(
            "Engine ON" to "${report.totalOnCount}x  •  ${report.totalOnDurationLabel}",
            "Engine OFF" to "${report.totalOffCount}x  •  ${report.totalOffDurationLabel}",
            "Total distance" to String.format(Locale.US, "%.2f %s", report.totalDistanceKm * factor, unitSuffix),
            "Move / Idle" to "${report.moveDurationLabel} / ${report.idleDurationLabel}"
        )
        val rows = report.sessions.map { s ->
            val stateLabel = if (s.isOn) "ON" else "OFF"
            val vehLabel = if (report.isAllVehicles && s.vehicleName.isNotBlank()) "${s.vehicleName} ($stateLabel)" else "#${s.index} $stateLabel"
            val place = s.placeLabel?.takeIf { it.isNotBlank() } ?: String.format(Locale.US, "%.4f, %.4f", s.startLat, s.startLng)
            listOf(
                vehLabel,
                "${s.startTimeLabel} -> ${s.endTimeLabel}",
                s.durationLabel,
                String.format(Locale.US, "%.2f %s", s.distanceKm * factor, unitSuffix),
                "${(s.maxSpeedKmh * factor).toInt()} $speedUnit",
                place
            )
        }
        return PrintableReportDocument(
            jobName = "VIP_GPS_Engine_OnOff_${report.vehicleName}",
            title = "Engine ON/OFF Report",
            subtitle = "${report.vehicleName}  •  $dateRange",
            summaryPairs = summaryPairs,
            tableTitle = "Engine ON / OFF Events",
            tableHeaders = listOf("Event", "Start -> End", "Duration", "Distance", "Max Spd", "Location"),
            columnWeights = listOf(1.6f, 2.2f, 1.3f, 1.2f, 1.1f, 2.4f),
            tableRows = rows
        )
    }

    fun fromEngineHoursReport(report: EngineHoursReportResult): PrintableReportDocument {
        val dateRange = if (report.fromDate == report.toDate) report.fromDate else "${report.fromDate} to ${report.toDate}"
        val summaryPairs = listOf(
            "Total engine hours" to report.totalEngineLabel,
            "Engine OFF" to report.stoppedLabel,
            "Driving time" to report.drivingLabel,
            "Idle time" to report.idleLabel
        )
        val (tableTitle, headers, weights, rows) = if (report.isAllVehicles && report.vehicleBreakdown.isNotEmpty()) {
            Quad(
                "Engine Hours by Vehicle",
                listOf("#", "Vehicle", "Total Engine", "Driving", "Idle", "Engine OFF"),
                listOf(0.6f, 2.6f, 1.6f, 1.6f, 1.5f, 1.6f),
                report.vehicleBreakdown.mapIndexed { idx, row ->
                    listOf(
                        (idx + 1).toString(),
                        row.vehicleName,
                        GpswoxApiClient.formatDurationHourMin(row.totalEngineMillis),
                        GpswoxApiClient.formatDurationHourMin(row.drivingMillis),
                        GpswoxApiClient.formatDurationHourMin(row.idleMillis),
                        GpswoxApiClient.formatDurationHourMin(row.stoppedMillis)
                    )
                }
            )
        } else {
            Quad(
                "Day-by-Day Engine Hours",
                listOf("Day", "Date", "Total Engine", "Driving", "Idle", "Engine OFF"),
                listOf(1.2f, 1.7f, 1.6f, 1.6f, 1.5f, 1.6f),
                report.dailyBreakdown.map { day ->
                    listOf(
                        day.dayLabel,
                        day.dateIso,
                        GpswoxApiClient.formatDurationHourMin(day.totalEngineMillis),
                        GpswoxApiClient.formatDurationHourMin(day.drivingMillis),
                        GpswoxApiClient.formatDurationHourMin(day.idleMillis),
                        GpswoxApiClient.formatDurationHourMin(day.stoppedMillis)
                    )
                }
            )
        }
        return PrintableReportDocument(
            jobName = "VIP_GPS_Engine_Hours_${report.vehicleName}",
            title = "Engine Hours Report",
            subtitle = "${report.vehicleName}  •  $dateRange",
            summaryPairs = summaryPairs,
            tableTitle = tableTitle,
            tableHeaders = headers,
            columnWeights = weights,
            tableRows = rows
        )
    }

    fun fromVehicleRows(
        reportTypeTitle: String,
        targetLabel: String,
        fromDate: String,
        toDate: String,
        rows: List<ReportVehicleRow>,
        factor: Double,
        unitSuffix: String,
        speedUnit: String
    ): PrintableReportDocument {
        val dateRange = if (fromDate == toDate) fromDate else "$fromDate to $toDate"
        val totalDist = rows.sumOf { it.distanceKm * factor }
        val maxSpeed = rows.maxOfOrNull { (it.topSpeedKmh * factor).toInt() } ?: 0
        val summaryPairs = listOf(
            "Vehicles included" to "${rows.size}",
            "Total distance" to String.format(Locale.US, "%.2f %s", totalDist, unitSuffix),
            "Top speed" to "$maxSpeed $speedUnit",
            "Date range" to dateRange
        )
        return PrintableReportDocument(
            jobName = "VIP_GPS_${reportTypeTitle}_${targetLabel}",
            title = reportTypeTitle,
            subtitle = "$targetLabel  •  $dateRange",
            summaryPairs = summaryPairs,
            tableTitle = "Fleet Report Table",
            tableHeaders = listOf("#", "Vehicle", "Status", "Distance", "Max Spd", "Move", "Stop", "Location"),
            columnWeights = listOf(0.5f, 2.0f, 1.1f, 1.3f, 1.0f, 1.2f, 1.2f, 2.2f),
            tableRows = rows.mapIndexed { idx, r ->
                listOf(
                    (idx + 1).toString(),
                    r.vehicleName,
                    r.status,
                    String.format(Locale.US, "%.2f %s", r.distanceKm * factor, unitSuffix),
                    "${(r.topSpeedKmh * factor).toInt()} $speedUnit",
                    r.moveDuration,
                    r.stopDuration,
                    r.address
                )
            }
        )
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
