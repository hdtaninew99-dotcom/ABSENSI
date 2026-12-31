package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WorkOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AttendanceStatus
import com.example.data.Kehadiran
import com.example.data.UiState
import com.example.data.WibTimeUtils
import com.example.ui.components.AttendanceStatusChip
import com.example.ui.components.Base64PhotoBox
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HdTaniBrandHeader
import com.example.ui.components.MockLocationBadge
import com.example.ui.components.OpenMapButton
import com.example.ui.components.StatMetricCard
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
import com.example.ui.theme.StatusSickBg
import com.example.ui.theme.StatusSickFg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    viewModel: AdminViewModel,
    onSwitchToEmployee: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val employeesState by viewModel.employeesState.collectAsStateWithLifecycle()
    val attendanceState by viewModel.attendanceState.collectAsStateWithLifecycle()
    val isBusy by viewModel.busy.collectAsStateWithLifecycle()

    var selectedDate by remember { mutableStateOf(WibTimeUtils.formatDateKey()) }
    var searchQuery by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var selectedDetail by remember { mutableStateOf<Kehadiran?>(null) }

    val employees = (employeesState as? UiState.Success)?.data ?: emptyList()
    val allAttendance = (attendanceState as? UiState.Success)?.data ?: emptyList()

    val dateRecords = remember(allAttendance, selectedDate) {
        allAttendance.filter { it.dateKey == selectedDate }
    }
    val filteredRecords = remember(dateRecords, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) dateRecords else dateRecords.filter { it.employeeName.lowercase().contains(q) }
    }

    val totalEmployees = employees.count { it.active }.takeIf { it > 0 } ?: employees.size
    val presentCount = dateRecords.count { it.status == AttendanceStatus.HADIR.name }
    val lateCount = dateRecords.count { it.status == AttendanceStatus.TERLAMBAT.name }
    val izinCount = dateRecords.count { it.status == AttendanceStatus.IZIN.name }
    val sakitCount = dateRecords.count { it.status == AttendanceStatus.SAKIT.name }
    val cutiCount = dateRecords.count { it.status == AttendanceStatus.CUTI.name }
    val recordedTotal = presentCount + lateCount + izinCount + sakitCount + cutiCount
    val notYetPresent = (totalEmployees - recordedTotal).coerceAtLeast(0)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            HdTaniBrandHeader(
                subtitle = "Dashboard Pemilik / Admin",
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = onSwitchToEmployee,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("switch_to_employee_button")
                        ) {
                            Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Absen", style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = onSignOut, modifier = Modifier.testTag("admin_sign_out_button")) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Keluar akun")
                        }
                    }
                }
            )
        }

        // KPI Grid Row 1
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatMetricCard("Total", "$totalEmployees", Icons.Default.Groups, PaleMint, ForestGreen, Modifier.weight(1f))
                StatMetricCard("Hadir", "${presentCount + lateCount}", Icons.Default.CheckCircle, StatusPresentBg, StatusPresentFg, Modifier.weight(1f))
                StatMetricCard("Blm Hadir", "$notYetPresent", Icons.Default.HourglassEmpty, StatusAbsentBg, StatusAbsentFg, Modifier.weight(1f))
                StatMetricCard("Terlambat", "$lateCount", Icons.Default.Schedule, StatusLateBg, StatusLateFg, Modifier.weight(1f))
            }
        }

        // KPI Grid Row 2
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatMetricCard("Izin", "$izinCount", Icons.Default.EventBusy, StatusLeaveBg, StatusLeaveFg, Modifier.weight(1f))
                StatMetricCard("Sakit", "$sakitCount", Icons.Default.MedicalServices, StatusSickBg, StatusSickFg, Modifier.weight(1f))
                StatMetricCard("Cuti", "$cutiCount", Icons.Default.WorkOff, StatusLeaveBg, StatusLeaveFg, Modifier.weight(1f))
            }
        }

        // Search & Date Filter
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari nama...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_search_input")
                )
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("admin_date_filter_button")
                ) {
                    Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(selectedDate.takeLast(5), style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono))
                }
            }
        }

        item {
            Text(
                text = "Daftar Kehadiran • ${WibTimeUtils.formatDateDisplay(selectedDate)}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        when (val s = attendanceState) {
            is UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> item {
                EmptyStateCard(Icons.Default.Badge, "Gagal Memuat Kehadiran", s.message)
            }
            is UiState.Success -> {
                if (filteredRecords.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Badge,
                            title = "Belum Ada Catatan Absensi",
                            description = "Belum ada karyawan yang melakukan absensi pada tanggal $selectedDate."
                        )
                    }
                } else {
                    itemsIndexed(filteredRecords, key = { _, r -> r.id }) { idx, rec ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedDetail = rec }
                                .testTag("attendance_row_${idx}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Surface(
                                            color = PaleMint,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    "${idx + 1}",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = JetBrainsMono,
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = ForestGreen
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            rec.employeeName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    AttendanceStatusChip(AttendanceStatus.fromRaw(rec.status))
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        "Masuk: ${rec.checkInTimeText ?: "-"}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                                    )
                                    Text(
                                        "Pulang: ${rec.checkOutTimeText ?: "-"}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                                    )
                                    Text(
                                        WibTimeUtils.formatDuration(rec.durationMinutes),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = ForestGreen
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = rec.checkInAddress ?: "Tidak ada data lokasi",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!rec.checkInPhotoId.isNullOrBlank()) {
                                        Icon(
                                            Icons.Default.PhotoCamera,
                                            contentDescription = "Ada foto selfie",
                                            tint = ForestGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                if (rec.checkInMockSuspected || rec.checkOutMockSuspected == true) {
                                    MockLocationBadge()
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { selectedDate = WibTimeUtils.formatDateKey(it) }
                    showDatePicker = false
                }) { Text("Pilih") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Batal") } }
        ) { DatePicker(state = pickerState) }
    }

    selectedDetail?.let { record ->
        AttendanceDetailCorrectionDialog(
            record = record,
            viewModel = viewModel,
            isBusy = isBusy,
            onDismiss = { selectedDetail = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttendanceDetailCorrectionDialog(
    record: Kehadiran,
    viewModel: AdminViewModel,
    isBusy: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var inPhoto by remember { mutableStateOf<String?>(null) }
    var outPhoto by remember { mutableStateOf<String?>(null) }
    var loadingPhotos by remember { mutableStateOf(true) }

    var selectedStatus by remember { mutableStateOf(AttendanceStatus.fromRaw(record.status)) }
    var inTime by remember { mutableStateOf(record.checkInTimeText.orEmpty()) }
    var outTime by remember { mutableStateOf(record.checkOutTimeText.orEmpty()) }
    var lateText by remember { mutableStateOf(record.lateMinutes.toString()) }
    var reason by remember { mutableStateOf("") }

    LaunchedEffect(record.id) {
        loadingPhotos = true
        inPhoto = viewModel.loadPhotoBase64(record.checkInPhotoId)
        outPhoto = viewModel.loadPhotoBase64(record.checkOutPhotoId)
        loadingPhotos = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(record.employeeName, style = MaterialTheme.typography.titleLarge)
                        Text(
                            WibTimeUtils.formatDateDisplay(record.dateKey),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup detail")
                    }
                }

                // Photos side-by-side
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Base64PhotoBox(
                            base64 = inPhoto,
                            label = "Selfie Masuk",
                            isLoading = loadingPhotos,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("Masuk: ${record.checkInTimeText ?: "-"}", style = MaterialTheme.typography.labelSmall)
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Base64PhotoBox(
                            base64 = outPhoto,
                            label = "Selfie Pulang",
                            isLoading = loadingPhotos,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("Pulang: ${record.checkOutTimeText ?: "-"}", style = MaterialTheme.typography.labelSmall)
                    }
                }

                if (record.checkInMockSuspected || record.checkOutMockSuspected == true) {
                    MockLocationBadge()
                }

                if (!record.checkInAddress.isNullOrBlank()) {
                    Text("Lokasi Masuk: ${record.checkInAddress}", style = MaterialTheme.typography.bodySmall)
                    if (record.checkInLat != null && record.checkInLng != null) {
                        Text(
                            "Koordinat: ${record.checkInLat}, ${record.checkInLng}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = ForestGreen
                        )
                    }
                    OpenMapButton(context, record.checkInLat, record.checkInLng, "Absen Masuk ${record.employeeName}")
                }

                Text("Koreksi Data Absensi (Wajib Log Audit)", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AttendanceStatus.entries.forEach { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = st },
                            label = { Text(st.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = inTime,
                        onValueChange = { inTime = it.take(5) },
                        label = { Text("Masuk (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = outTime,
                        onValueChange = { outTime = it.take(5) },
                        label = { Text("Pulang (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = lateText,
                    onValueChange = { lateText = it.filter(Char::isDigit).take(4) },
                    label = { Text("Terlambat (menit)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(300) },
                    label = { Text("Alasan Koreksi (wajib)") },
                    placeholder = { Text("Contoh: Lupa absen pulang karena tugas lapangan") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        viewModel.correctAttendance(
                            record = record,
                            newStatus = selectedStatus,
                            newCheckInHm = inTime,
                            newCheckOutHm = outTime,
                            newLateMinutes = lateText.toLongOrNull() ?: 0L,
                            reason = reason,
                            onDone = onDismiss
                        )
                    },
                    enabled = !isBusy && reason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(if (isBusy) "Menyimpan..." else "Simpan Koreksi & Catat Audit")
                }
            }
        }
    }
}
