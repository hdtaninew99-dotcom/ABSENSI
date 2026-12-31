package com.example.ui.employee

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Send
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
import androidx.compose.runtime.getValue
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
import com.example.data.UiState
import com.example.data.WibTimeUtils
import com.example.ui.components.AttendanceStatusChip
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HdTaniBrandHeader
import com.example.ui.components.LeaveStatusChip
import com.example.ui.components.MockLocationBadge
import com.example.ui.components.OpenMapButton
import com.example.ui.components.PhotoPreviewDialog
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PaleMint
import com.example.ui.theme.StatusPresentBg
import com.example.ui.theme.StatusPresentFg
import com.example.util.ImageUtils
import kotlinx.coroutines.launch

@Composable
fun EmployeeHistoryScreen(
    viewModel: EmployeeViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.attendanceState.collectAsStateWithLifecycle()

    var previewTitle by remember { mutableStateOf<String?>(null) }
    var previewBase64 by remember { mutableStateOf<String?>(null) }
    var loadingPhoto by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        HdTaniBrandHeader(subtitle = "Riwayat Kehadiran Pribadi")
        Spacer(Modifier.height(14.dp))

        when (val s = state) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is UiState.Error -> EmptyStateCard(
                icon = Icons.Default.History,
                title = "Gagal Memuat Riwayat",
                description = s.message
            )
            is UiState.Success -> {
                if (s.data.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Default.History,
                        title = "Belum Ada Riwayat Absensi",
                        description = "Lakukan Absen Masuk di tab Beranda untuk mulai mencatat kehadiran Anda."
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(s.data, key = { it.id }) { item ->
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = WibTimeUtils.formatDateDisplay(item.dateKey),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        AttendanceStatusChip(AttendanceStatus.fromRaw(item.status))
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "Masuk: ${item.checkInTimeText ?: "-"} WIB",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                                        )
                                        Text(
                                            text = "Pulang: ${item.checkOutTimeText ?: "-"} WIB",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                                        )
                                        Text(
                                            text = WibTimeUtils.formatDuration(item.durationMinutes),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = JetBrainsMono,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = ForestGreen
                                        )
                                    }
                                    if (!item.checkInAddress.isNullOrBlank()) {
                                        Text(
                                            text = "Lokasi: ${item.checkInAddress}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (item.checkInMockSuspected || item.checkOutMockSuspected == true) {
                                        MockLocationBadge()
                                    }
                                    if (!item.correctionReason.isNullOrBlank()) {
                                        Text(
                                            text = "Catatan Koreksi: ${item.correctionReason}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (!item.checkInPhotoId.isNullOrBlank()) {
                                            OutlinedButton(
                                                onClick = {
                                                    loadingPhoto = true
                                                    previewTitle = "Selfie Masuk (${item.dateKey})"
                                                    scope.launch {
                                                        previewBase64 = viewModel.loadPhotoBase64(item.checkInPhotoId)
                                                        loadingPhoto = false
                                                    }
                                                },
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Foto", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        OpenMapButton(
                                            context = context,
                                            lat = item.checkInLat,
                                            lng = item.checkInLng,
                                            label = "Lokasi ${item.dateKey}"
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

    if (previewTitle != null) {
        PhotoPreviewDialog(
            title = if (loadingPhoto) "Memuat foto..." else previewTitle!!,
            base64 = previewBase64,
            onDismiss = {
                previewTitle = null
                previewBase64 = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EmployeeLeaveScreen(
    viewModel: EmployeeViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val leavesState by viewModel.leavesState.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()

    var selectedType by remember { mutableStateOf(LeaveType.IZIN) }
    var startDate by remember { mutableStateOf(WibTimeUtils.formatDateKey()) }
    var endDate by remember { mutableStateOf(WibTimeUtils.formatDateKey()) }
    var reason by remember { mutableStateOf("") }
    var proofBase64 by remember { mutableStateOf<String?>(null) }
    var proofAttached by remember { mutableStateOf(false) }

    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var previewPhoto by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val encoded = ImageUtils.uriToCompactBase64(context, uri)
                if (encoded != null) {
                    proofBase64 = encoded
                    proofAttached = true
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { HdTaniBrandHeader(subtitle = "Pengajuan Izin, Sakit & Cuti") }

        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Formulir Pengajuan Baru", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LeaveType.entries.forEach { t ->
                            FilterChip(
                                selected = selectedType == t,
                                onClick = { selectedType = t },
                                label = { Text(t.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showStartPicker = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mulai: $startDate", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = { showEndPicker = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sampai: $endDate", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it.take(500) },
                        label = { Text("Alasan Pengajuan") },
                        placeholder = { Text("Tuliskan keterangan singkat dan jelas...") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("leave_reason_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (proofAttached) "Bukti Terlampir ✓" else "Unggah Bukti")
                        }
                        if (proofAttached) {
                            TextButton(onClick = {
                                proofBase64 = null
                                proofAttached = false
                            }) {
                                Text("Hapus")
                            }
                        }
                    }

                    Button(
                        onClick = {
                            viewModel.submitLeave(
                                type = selectedType,
                                startDate = startDate,
                                endDate = endDate,
                                reason = reason,
                                proofBase64 = proofBase64,
                                onSuccess = {
                                    reason = ""
                                    proofBase64 = null
                                    proofAttached = false
                                }
                            )
                        },
                        enabled = !isSubmitting && reason.trim().length >= 3,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("submit_leave_button")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Kirim Pengajuan")
                        }
                    }
                }
            }
        }

        item {
            Text("Daftar Pengajuan Saya", style = MaterialTheme.typography.titleMedium)
        }

        when (val s = leavesState) {
            is UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> item {
                EmptyStateCard(Icons.Default.EventNote, "Gagal Memuat Data", s.message)
            }
            is UiState.Success -> {
                if (s.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.EventNote,
                            title = "Belum Ada Pengajuan",
                            description = "Pengajuan izin, sakit, atau cuti Anda akan muncul di sini beserta status persetujuan."
                        )
                    }
                } else {
                    items(s.data, key = { it.id }) { leave ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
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
                                    Text(LeaveType.fromRaw(leave.type).label, style = MaterialTheme.typography.titleSmall)
                                    LeaveStatusChip(LeaveStatus.fromRaw(leave.status))
                                }
                                Text(
                                    text = "${WibTimeUtils.formatDateShort(leave.startDate)} – ${WibTimeUtils.formatDateShort(leave.endDate)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                    color = ForestGreen
                                )
                                Text(leave.reason, style = MaterialTheme.typography.bodySmall)
                                if (!leave.adminNote.isNullOrBlank()) {
                                    Surface(color = StatusPresentBg, shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            text = "Catatan Admin: ${leave.adminNote}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StatusPresentFg,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (!leave.proofPhotoId.isNullOrBlank()) {
                                        TextButton(onClick = {
                                            scope.launch {
                                                previewPhoto = viewModel.loadPhotoBase64(leave.proofPhotoId)
                                            }
                                        }) {
                                            Text("Lihat Bukti")
                                        }
                                    }
                                    if (leave.status == LeaveStatus.MENUNGGU.name) {
                                        IconButton(onClick = { viewModel.cancelLeave(leave.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Batalkan pengajuan")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showStartPicker) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showStartPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        val dk = WibTimeUtils.formatDateKey(it)
                        startDate = dk
                        if (endDate < dk) endDate = dk
                    }
                    showStartPicker = false
                }) { Text("Pilih") }
            },
            dismissButton = { TextButton(onClick = { showStartPicker = false }) { Text("Batal") } }
        ) { DatePicker(state = state) }
    }

    if (showEndPicker) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showEndPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        val dk = WibTimeUtils.formatDateKey(it)
                        if (dk >= startDate) endDate = dk
                    }
                    showEndPicker = false
                }) { Text("Pilih") }
            },
            dismissButton = { TextButton(onClick = { showEndPicker = false }) { Text("Batal") } }
        ) { DatePicker(state = state) }
    }

    if (previewPhoto != null) {
        PhotoPreviewDialog(
            title = "Bukti Pendukung",
            base64 = previewPhoto,
            onDismiss = { previewPhoto = null }
        )
    }
}

@Composable
fun EmployeeNotificationsProfileScreen(
    viewModel: EmployeeViewModel,
    userEmail: String,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val notifState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val schedule by viewModel.resolvedSchedule.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { HdTaniBrandHeader(subtitle = "Profil & Pemberitahuan") }

        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(viewModel.resolveEmployeeName(), style = MaterialTheme.typography.titleLarge)
                    Text(userEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = ForestGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "${schedule.label}: ${schedule.startTime} - ${schedule.endTime} WIB (Toleransi ${schedule.lateToleranceMinutes}m)",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Text(
                        text = "Catatan keamanan GPS: sistem memeriksa sinyal lokasi perangkat saat absensi dan menandai indikasi lokasi tidak wajar jika didukung perangkat. Deteksi GPS palsu bersifat indikator bantuan, bukan jaminan mutlak.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Keluar Akun")
                    }
                }
            }
        }

        item { Text("Pemberitahuan", style = MaterialTheme.typography.titleMedium) }

        when (val s = notifState) {
            is UiState.Loading -> item { CircularProgressIndicator() }
            is UiState.Error -> item { EmptyStateCard(Icons.Default.Notifications, "Gagal Memuat Notifikasi", s.message) }
            is UiState.Success -> {
                if (s.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Notifications,
                            title = "Belum Ada Pemberitahuan",
                            description = "Konfirmasi absensi dan keputusan pengajuan izin akan tampil di sini."
                        )
                    }
                } else {
                    items(s.data, key = { it.id }) { n ->
                        Surface(
                            onClick = { if (!n.read) viewModel.markRead(n.id) },
                            color = if (n.read) MaterialTheme.colorScheme.surface else PaleMint.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(n.title, style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(2.dp))
                                Text(n.message, style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    WibTimeUtils.formatTimestampWib(n.createdAt),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
