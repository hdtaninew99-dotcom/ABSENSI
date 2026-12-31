package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.AttendanceStatus
import com.example.data.Kehadiran
import com.example.data.WibTimeUtils
import java.io.File
import java.io.FileOutputStream

object ReportExporter {

    private fun reportsDir(context: Context): File =
        File(context.cacheDir, "reports").apply { mkdirs() }

    fun exportExcelCsv(
        context: Context,
        title: String,
        periodLabel: String,
        records: List<Kehadiran>
    ): File {
        val safeName = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        val file = File(reportsDir(context), "${safeName}_${System.currentTimeMillis()}.csv")
        val sb = StringBuilder()
        // UTF-8 BOM for proper Indonesian Excel rendering
        sb.append('\uFEFF')
        sb.appendLine("HD TANI ABSENSI - $title")
        sb.appendLine("Periode: $periodLabel")
        sb.appendLine("Zona Waktu: Asia/Jakarta (WIB)")
        sb.appendLine()
        sb.appendLine("No,Tanggal,Nama Karyawan,Jam Masuk,Jam Pulang,Durasi Kerja,Terlambat (mnt),Status,Lokasi Masuk,Koordinat Masuk,Indikasi GPS Palsu,Alasan Koreksi")
        records.forEachIndexed { idx, r ->
            val row = listOf(
                (idx + 1).toString(),
                r.dateKey,
                r.employeeName,
                r.checkInTimeText ?: "-",
                r.checkOutTimeText ?: "-",
                WibTimeUtils.formatDuration(r.durationMinutes),
                r.lateMinutes.toString(),
                AttendanceStatus.fromRaw(r.status).label,
                r.checkInAddress ?: "-",
                if (r.checkInLat != null && r.checkInLng != null) "${r.checkInLat};${r.checkInLng}" else "-",
                if (r.checkInMockSuspected || r.checkOutMockSuspected == true) "Terindikasi" else "Normal",
                r.correctionReason ?: "-"
            ).joinToString(",") { cell -> "\"${cell.replace("\"", "\"\"")}\"" }
            sb.appendLine(row)
        }
        FileOutputStream(file).use { it.write(sb.toString().toByteArray(Charsets.UTF_8)) }
        return file
    }

    fun exportPdf(
        context: Context,
        title: String,
        periodLabel: String,
        records: List<Kehadiran>
    ): File {
        val safeName = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        val file = File(reportsDir(context), "${safeName}_${System.currentTimeMillis()}.pdf")
        val doc = PdfDocument()
        val pageWidth = 842 // A4 landscape
        val pageHeight = 595
        val margin = 36f
        val lineHeight = 20f

        val headerBg = Paint().apply { color = Color.rgb(27, 67, 50) }
        val tableHeaderBg = Paint().apply { color = Color.rgb(216, 243, 220) }
        val zebraPaint = Paint().apply { color = Color.rgb(245, 249, 246) }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(216, 243, 220)
            textSize = 11f
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 35, 26)
            textSize = 9.5f
        }
        val boldPaint = Paint(textPaint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val rowsPerPage = 18
        val chunks = if (records.isEmpty()) listOf(emptyList()) else records.chunked(rowsPerPage)

        chunks.forEachIndexed { pageIndex, pageRecords ->
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
            val page = doc.startPage(pageInfo)
            val c = page.canvas

            // Branded Header
            c.drawRect(0f, 0f, pageWidth.toFloat(), 66f, headerBg)
            c.drawText("HD TANI ABSENSI — $title", margin, 30f, titlePaint)
            c.drawText("Periode: $periodLabel  •  Zona Waktu: Asia/Jakarta (WIB)  •  Hal ${pageIndex + 1}/${chunks.size}", margin, 50f, subtitlePaint)

            var y = 92f
            if (pageIndex == 0) {
                val hadir = records.count { it.status == AttendanceStatus.HADIR.name }
                val terlambat = records.count { it.status == AttendanceStatus.TERLAMBAT.name }
                val izinSakit = records.count { it.status in listOf(AttendanceStatus.IZIN.name, AttendanceStatus.SAKIT.name, AttendanceStatus.CUTI.name) }
                val totalMin = records.sumOf { it.durationMinutes }
                c.drawText(
                    "Ringkasan: Total ${records.size} baris  |  Hadir: $hadir  |  Terlambat: $terlambat  |  Izin/Sakit/Cuti: $izinSakit  |  Total Jam Kerja: ${WibTimeUtils.formatDuration(totalMin)}",
                    margin,
                    y,
                    boldPaint
                )
                y += 22f
            }

            // Column headers
            val cols = floatArrayOf(margin, margin + 32f, margin + 102f, margin + 242f, margin + 298f, margin + 354f, margin + 416f, margin + 492f, margin + 620f)
            c.drawRect(margin, y - 13f, pageWidth - margin, y + 6f, tableHeaderBg)
            c.drawText("No", cols[0] + 2f, y, boldPaint)
            c.drawText("Tanggal", cols[1], y, boldPaint)
            c.drawText("Nama Karyawan", cols[2], y, boldPaint)
            c.drawText("Masuk", cols[3], y, boldPaint)
            c.drawText("Pulang", cols[4], y, boldPaint)
            c.drawText("Durasi", cols[5], y, boldPaint)
            c.drawText("Status", cols[6], y, boldPaint)
            c.drawText("Lokasi", cols[7], y, boldPaint)
            c.drawText("Catatan", cols[8], y, boldPaint)
            y += lineHeight

            if (pageRecords.isEmpty()) {
                c.drawText("Tidak ada data absensi untuk periode dan filter ini.", margin, y + 12f, textPaint)
            } else {
                pageRecords.forEachIndexed { i, r ->
                    val globalNo = pageIndex * rowsPerPage + i + 1
                    if (i % 2 == 1) {
                        c.drawRect(margin, y - 13f, pageWidth - margin, y + 6f, zebraPaint)
                    }
                    c.drawText(globalNo.toString(), cols[0] + 2f, y, textPaint)
                    c.drawText(r.dateKey, cols[1], y, textPaint)
                    c.drawText(r.employeeName.take(24), cols[2], y, textPaint)
                    c.drawText(r.checkInTimeText ?: "-", cols[3], y, textPaint)
                    c.drawText(r.checkOutTimeText ?: "-", cols[4], y, textPaint)
                    c.drawText(WibTimeUtils.formatDuration(r.durationMinutes), cols[5], y, textPaint)
                    c.drawText(AttendanceStatus.fromRaw(r.status).label, cols[6], y, textPaint)
                    c.drawText((r.checkInAddress ?: "-").take(22), cols[7], y, textPaint)
                    c.drawText(
                        (r.correctionReason ?: if (r.checkInMockSuspected) "GPS perlu cek" else "-").take(28),
                        cols[8],
                        y,
                        textPaint
                    )
                    y += lineHeight
                }
            }

            doc.finishPage(page)
        }

        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun printPdfFile(context: Context, file: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    file.inputStream().use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(
            jobName,
            adapter,
            PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape())
                .build()
        )
    }
}
