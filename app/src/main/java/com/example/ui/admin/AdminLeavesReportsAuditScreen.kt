package com.example.ui.admin

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AttendanceStatus
import com.example.data.LeaveStatus
import com.example.data.LeaveType
import com.example.data.PermintaanCuti
import com.example.data.UiState
import com.example.data.WibTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HdTaniBrandHeader
import com.example.ui.components.LeaveStatusChip
import com.example.ui.components.PhotoPreviewDialog
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PaleMint
import com.example.ui.theme.StatusAbsentBg
import com.example.ui.theme.StatusAbsentFg
import com.example.ui.theme.StatusLateBg
import com.example.ui.theme.StatusLateFg
import com.example.ui.theme.StatusLeaveBg
import com.example.ui.theme.StatusLeaveFg
import com.example.ui.theme.StatusPresentBg
import com.example.ui.theme.StatusPresentFg
import com.example.util.ReportExporter
import kotlinx.coroutines.launch

@Composable
fun AdminLeavesReportsAuditScreen(
    viewModel: AdminViewModel,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        HdTaniBrandHeader(subtitle = "Persetujuan, Laporan & Audit")
        Spacer(Modifier.height(10.dp))
        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Izin/Cuti") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Laporan") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Log Audit") })
        }
        Spacer(Modifier.height(12.dp))
        when (selectedTab) {
            0 -> AdminLeavesTab(viewModel)
            1 -> AdminReportsTab(viewModel)
            else -> AdminAuditTab(viewModel)
        }
    }
}

@Composable
private fun AdminLeavesTab(viewModel: AdminViewModel) {
    val scope = rememberCoroutineScope()
    val state by viewModel.leavesState.collectAsStateWithLifecycle()
    val isBusy by viewModel.busy.collectAsStateWithLifecycle()
    var previewPhoto by remember { mutableStateOf<String?>(null) }

    when (val s = state) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> EmptyStateCard(Icons.Default.EventNote, "Gagal Memuat Pengajuan", s.message)
        is UiState.Success -> {
            if (s.data.isEmpty()) {
                EmptyStateCard(
                    Icons.Default.EventNote,
                    "Belum Ada Pengajuan Izin",
                    "Pengajuan izin pribadi, sakit, cuti, atau mendadak dari karyawan akan tampil di sini."
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(s.data, key = { it.id }) { req ->
                        LeaveReviewCard(
                            req = req,
                            isBusy = isBusy,
                            onViewProof = {
                                scope.launch { previewPhoto = viewModel.loadPhotoBase64(req.proofPhotoId) }
                            },
                            onApprove = { note -> viewModel.reviewLeave(req, true, note) {} },
                            onReject = { note -> viewModel.reviewLeave(req, false, note) {} }
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }

    if (previewPhoto != null) {
        PhotoPreviewDialog("Bukti Pengajuan Izin", previewPhoto) { previewPhoto = null }
    }
}

@Composable
private fun LeaveReviewCard(
    req: PermintaanCuti,
    isBusy: Boolean,
    onViewProof: () -> Unit,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit
) {
    var note by remember(req.id) { mutableStateOf(req.adminNote.orEmpty()) }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(req.employeeName, style = MaterialTheme.typography.titleSmall)
                    Text(LeaveType.fromRaw(req.type).label, style = MaterialTheme.typography.labelSmall, color = ForestGreen)
                }
                LeaveStatusChip(LeaveStatus.fromRaw(req.status))
            }
            Text(
                "${WibTimeUtils.formatDateShort(req.startDate)} – ${WibTimeUtils.formatDateShort(req.endDate)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono)
            )
            Text(req.reason, style = MaterialTheme.typography.bodySmall)
            if (!req.proofPhotoId.isNullOrBlank()) {
                OutlinedButton(onClick = onViewProof, shape = RoundedCornerShape(10.dp)) {
                    Text("Lihat Bukti Lampiran")
                }
            }
            if (req.status == LeaveStatus.MENUNGGU.name) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(400) },
                    label = { Text("Catatan Admin (opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onReject(note) },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tolak")
                    }
                    Button(
                        onClick = { onApprove(note) },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Setujui")
                    }
                }
            } else if (!req.adminNote.isNullOrBlank()) {
                Text("Catatan Admin: ${req.adminNote}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}

private enum class ReportPeriod(val label: String) {
    HARIAN("Harian"),
    MINGGUAN("Mingguan"),
    BULANAN("Bulanan"),
    SEMUA("Semua")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminReportsTab(viewModel: AdminViewModel) {
    val context = LocalContext.current
    val attendanceState by viewModel.attendanceState.collectAsStateWithLifecycle()
    val allRecords = (attendanceState as? UiState.Success)?.data ?: emptyList()

    var period by remember { mutableStateOf(ReportPeriod.BULANAN) }
    var nameFilter by remember { mutableStateOf("") }
    val todayKey = WibTimeUtils.formatDateKey()

    val (rangeStart, rangeEnd, periodLabel) = remember(period, todayKey) {
        when (period) {
            ReportPeriod.HARIAN -> Triple(todayKey, todayKey, WibTimeUtils.formatDateDisplay(todayKey))
            ReportPeriod.MINGGUAN -> {
                val (s, e) = WibTimeUtils.weekRangeOf(todayKey)
                Triple(s, e, "$s s/d $e")
            }
            ReportPeriod.BULANAN -> {
                val (s, e) = WibTimeUtils.monthRangeOf(todayKey)
                Triple(s, e, "$s s/d $e")
            }
            ReportPeriod.SEMUA -> Triple("2000-01-01", "2999-12-31", "Semua Periode")
        }
    }

    val filtered = remember(allRecords, rangeStart, rangeEnd, nameFilter) {
        val q = nameFilter.trim().lowercase()
        allRecords.filter { r ->
            r.dateKey in rangeStart..rangeEnd &&
                (q.isEmpty() || r.employeeName.lowercase().contains(q))
        }
    }

    val hadir = filtered.count { it.status == AttendanceStatus.HADIR.name }
    val terlambat = filtered.count { it.status == AttendanceStatus.TERLAMBAT.name }
    val izinSakitCuti = filtered.count {
        it.status in listOf(AttendanceStatus.IZIN.name, AttendanceStatus.SAKIT.name, AttendanceStatus.CUTI.name)
    }
    val totalMinutes = filtered.sumOf { it.durationMinutes }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Filter Laporan Otomatis", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReportPeriod.entries.forEach { p ->
                            FilterChip(
                                selected = period == p,
                                onClick = { period = p },
                                label = { Text(p.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = nameFilter,
                        onValueChange = { nameFilter = it },
                        label = { Text("Filter Nama Karyawan (opsional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Periode: $periodLabel", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = ForestGreen)
                }
            }
        }

        // Rekap Card
        item {
            Surface(
                color = PaleMint,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Rekap Kehadiran (${filtered.size} baris)", style = MaterialTheme.typography.titleSmall, color = ForestGreen)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniRekapBox("Hadir", "$hadir", StatusPresentBg, StatusPresentFg, Modifier.weight(1f))
                        MiniRekapBox("Terlambat", "$terlambat", StatusLateBg, StatusLateFg, Modifier.weight(1f))
                        MiniRekapBox("Izin/Skt", "$izinSakitCuti", StatusLeaveBg, StatusLeaveFg, Modifier.weight(1f))
                        MiniRekapBox("Jam Kerja", WibTimeUtils.formatDuration(totalMinutes), StatusAbsentBg.copy(alpha = 0.25f), ForestGreen, Modifier.weight(1.2f))
                    }
                }
            }
        }

        // Real Export Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        try {
                            val file = ReportExporter.exportExcelCsv(context, "Laporan_${period.label}", periodLabel, filtered)
                            ReportExporter.shareFile(context, file, "text/csv", "Bagikan Laporan Excel (CSV)")
                        } catch (e: Exception) {
                            Toast.makeText(context, "Gagal ekspor Excel: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("export_excel_button")
                ) {
                    Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Ekspor Excel (CSV UTF-8)")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            try {
                                val file = ReportExporter.exportPdf(context, "Laporan_${period.label}", periodLabel, filtered)
                                ReportExporter.shareFile(context, file, "application/pdf", "Bagikan Laporan PDF")
                            } catch (e: Exception) {
                                Toast.makeText(context, "Gagal ekspor PDF: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("export_pdf_button")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ekspor PDF")
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                val file = ReportExporter.exportPdf(context, "Laporan_${period.label}", periodLabel, filtered)
                                ReportExporter.printPdfFile(context, file, "HD TANI - Laporan ${period.label}")
                            } catch (e: Exception) {
                                Toast.makeText(context, "Gagal mencetak: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("print_report_button")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cetak")
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    Icons.Default.Description,
                    "Data Laporan Kosong",
                    "Belum ada data absensi pada rentang waktu atau nama karyawan yang dipilih."
                )
            }
        } else {
            items(filtered.take(30), key = { it.id }) { r ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(r.employeeName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${r.dateKey} • ${r.checkInTimeText ?: "-"} - ${r.checkOutTimeText ?: "-"}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            WibTimeUtils.formatDuration(r.durationMinutes),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                            color = ForestGreen
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun MiniRekapBox(
    label: String,
    value: String,
    bg: androidx.compose.ui.graphics.Color,
    fg: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(color = bg, shape = RoundedCornerShape(10.dp), modifier = modifier) {
        Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold), color = fg)
            Text(label, style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.85f))
        }
    }
}

@Composable
private fun AdminAuditTab(viewModel: AdminViewModel) {
    val state by viewModel.auditLogsState.collectAsStateWithLifecycle()
    when (val s = state) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> EmptyStateCard(Icons.Default.HistoryEdu, "Gagal Memuat Log Audit", s.message)
        is UiState.Success -> {
            if (s.data.isEmpty()) {
                EmptyStateCard(
                    Icons.Default.HistoryEdu,
                    "Belum Ada Aktivitas Audit",
                    "Semua koreksi absensi, perubahan jadwal, persetujuan izin, dan pengelolaan karyawan tercatat permanen di sini."
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(s.data, key = { it.id }) { log ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(log.action, style = MaterialTheme.typography.titleSmall, color = ForestGreen)
                                    Text(
                                        WibTimeUtils.formatTimestampWib(log.createdAt),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text("Oleh: ${log.actorName}", style = MaterialTheme.typography.labelSmall)
                                Text("Alasan: ${log.reason}", style = MaterialTheme.typography.bodySmall)
                                if (!log.beforeSummary.isNullOrBlank() || !log.afterSummary.isNullOrBlank()) {
                                    Text(
                                        "${log.beforeSummary ?: "-"} → ${log.afterSummary ?: "-"}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = StatusAbsentFg.copy(alpha = 0.8f)
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}
