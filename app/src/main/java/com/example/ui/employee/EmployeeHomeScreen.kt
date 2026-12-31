package com.example.ui.employee

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.AttendanceStatus
import com.example.data.LeaveStatus
import com.example.data.UiState
import com.example.data.WibTimeUtils
import com.example.ui.components.AttendanceStatusChip
import com.example.ui.components.HdTaniBrandHeader
import com.example.ui.components.LiveWibClockCard
import com.example.ui.components.MockLocationBadge
import com.example.ui.components.OpenMapButton
import com.example.ui.components.SelfieCameraDialog
import com.example.ui.theme.DeepPine
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PaleMint
import com.example.ui.theme.StatusAbsentBg
import com.example.ui.theme.StatusAbsentFg
import com.example.ui.theme.StatusLateBg
import com.example.ui.theme.StatusLateFg
import com.example.ui.theme.StatusPresentBg
import com.example.ui.theme.StatusPresentFg
import com.example.util.GpsFix
import com.example.util.LocationFetchResult
import com.example.util.LocationHelper
import kotlinx.coroutines.launch

private enum class PendingAttendanceAction { CHECK_IN, CHECK_OUT }

@Composable
fun EmployeeHomeScreen(
    viewModel: EmployeeViewModel,
    isAdminUser: Boolean,
    onSwitchToAdmin: () -> Unit,
    onOpenLeaveTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val profile by viewModel.myProfile.collectAsStateWithLifecycle()
    val employee by viewModel.myEmployee.collectAsStateWithLifecycle()
    val attendanceState by viewModel.attendanceState.collectAsStateWithLifecycle()
    val leavesState by viewModel.leavesState.collectAsStateWithLifecycle()
    val schedule by viewModel.resolvedSchedule.collectAsStateWithLifecycle()
    val holidays by viewModel.holidaysFlow.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()

    val todayKey = viewModel.todayDateKey()
    val todayHoliday = remember(holidays, todayKey) { holidays.firstOrNull { it.dateKey == todayKey } }
    val todayRecord = remember(attendanceState, todayKey) {
        (attendanceState as? UiState.Success)?.data?.firstOrNull { it.dateKey == todayKey }
    }
    val pendingLeaveCount = remember(leavesState) {
        (leavesState as? UiState.Success)?.data?.count { it.status == LeaveStatus.MENUNGGU.name } ?: 0
    }

    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var locationGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    val gpsEnabled = LocationHelper.isLocationEnabled(context)

    var pendingAction by remember { mutableStateOf<PendingAttendanceAction?>(null) }
    var isFetchingGps by remember { mutableStateOf(false) }
    var gpsError by remember { mutableStateOf<String?>(null) }
    var activeGpsFix by remember { mutableStateOf<GpsFix?>(null) }
    var showSelfieDialog by remember { mutableStateOf(false) }

    fun proceedWithGps(action: PendingAttendanceAction) {
        pendingAction = action
        gpsError = null
        isFetchingGps = true
        scope.launch {
            when (val res = LocationHelper.fetchRealGpsLocation(context)) {
                is LocationFetchResult.Success -> {
                    isFetchingGps = false
                    activeGpsFix = res.fix
                    showSelfieDialog = true
                }
                is LocationFetchResult.Failure -> {
                    isFetchingGps = false
                    activeGpsFix = null
                    gpsError = res.reason
                }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        cameraGranted = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        locationGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val act = pendingAction
        if (act != null && cameraGranted && locationGranted) {
            proceedWithGps(act)
        } else if (act != null) {
            gpsError = "Izin Kamera dan GPS wajib diberikan untuk melakukan absensi."
            pendingAction = null
        }
    }

    fun startAttendanceFlow(action: PendingAttendanceAction) {
        gpsError = null
        pendingAction = action
        val camOk = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val locOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        cameraGranted = camOk
        locationGranted = locOk
        if (camOk && locOk) {
            proceedWithGps(action)
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.CAMERA,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val displayName = employee?.fullName?.takeIf { it.isNotBlank() }
        ?: profile?.displayName?.takeIf { it.isNotBlank() }
        ?: "Karyawan HD TANI"
    val position = employee?.position?.takeIf { it.isNotBlank() }
        ?: profile?.position?.takeIf { it.isNotBlank() }
        ?: "Tim Operasional HD TANI"

    val hasCheckedIn = todayRecord != null && !todayRecord.checkInTimeText.isNullOrBlank()
    val hasCheckedOut = todayRecord != null && !todayRecord.checkOutTimeText.isNullOrBlank()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Brand Header + Admin Switch if Admin
        HdTaniBrandHeader(
            subtitle = "Portal Kehadiran Karyawan",
            trailingContent = {
                if (isAdminUser) {
                    OutlinedButton(
                        onClick = onSwitchToAdmin,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("switch_to_admin_button")
                    ) {
                        Icon(
                            Icons.Default.AdminPanelSettings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Admin", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        )

        // Employee Greeting & Avatar Card
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = PaleMint,
                    modifier = Modifier.size(52.dp)
                ) {
                    if (!profile?.photoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = profile?.photoUrl,
                            contentDescription = "Foto profil $displayName",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Person,
                                contentDescription = null,
                                tint = ForestGreen,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Halo, $displayName",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = position,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                AttendanceStatusChip(
                    status = if (todayRecord != null) AttendanceStatus.fromRaw(todayRecord.status) else AttendanceStatus.ALPHA
                )
            }
        }

        // Live Digital Clock WIB Card
        LiveWibClockCard(
            scheduleLabel = schedule.label,
            startTime = schedule.startTime,
            endTime = schedule.endTime,
            toleranceMinutes = schedule.lateToleranceMinutes,
            holidayName = todayHoliday?.name
        )

        // Device Sensor Status Chips (GPS + Camera)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SensorStatusPill(
                icon = if (locationGranted && gpsEnabled) Icons.Default.GpsFixed else Icons.Default.GpsOff,
                label = when {
                    !gpsEnabled -> "GPS Nonaktif"
                    !locationGranted -> "Izin GPS Belum"
                    else -> "GPS Siap"
                },
                ready = locationGranted && gpsEnabled,
                modifier = Modifier.weight(1f)
            )
            SensorStatusPill(
                icon = Icons.Default.CameraAlt,
                label = if (cameraGranted) "Kamera Siap" else "Izin Kamera Belum",
                ready = cameraGranted,
                modifier = Modifier.weight(1f)
            )
        }

        // GPS Fetching or Failure Notice (never fabricate coordinates!)
        AnimatedVisibility(visible = isFetchingGps) {
            Surface(
                color = PaleMint,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp,
                        color = ForestGreen
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Mengambil koordinat GPS asli perangkat...",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = DeepPine
                    )
                }
            }
        }

        AnimatedVisibility(visible = gpsError != null) {
            Surface(
                color = StatusAbsentBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StatusAbsentFg.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.GpsOff,
                            contentDescription = "Lokasi gagal diperoleh",
                            tint = StatusAbsentFg,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Status Lokasi Gagal",
                            style = MaterialTheme.typography.titleSmall,
                            color = StatusAbsentFg
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = gpsError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusAbsentFg
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            val act = pendingAction ?: PendingAttendanceAction.CHECK_IN
                            startAttendanceFlow(act)
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Coba Ambil Lokasi Lagi")
                    }
                }
            }
        }

        // BIG Check-In & Check-Out Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = { startAttendanceFlow(PendingAttendanceAction.CHECK_IN) },
                enabled = !hasCheckedIn && !isFetchingGps && !isSubmitting,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ForestGreen,
                    contentColor = Color.White,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(82.dp)
                    .testTag("check_in_button")
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (hasCheckedIn) Icons.Default.CheckCircle else Icons.AutoMirrored.Filled.Login,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (hasCheckedIn) "SUDAH MASUK" else "ABSEN MASUK",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            Button(
                onClick = { startAttendanceFlow(PendingAttendanceAction.CHECK_OUT) },
                enabled = hasCheckedIn && !hasCheckedOut && !isFetchingGps && !isSubmitting,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldGreen,
                    contentColor = Color.White,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(82.dp)
                    .testTag("check_out_button")
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (hasCheckedOut) Icons.Default.CheckCircle else Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (hasCheckedOut) "SUDAH PULANG" else "ABSEN PULANG",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        if (isSubmitting) {
            Surface(
                color = PaleMint,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = ForestGreen)
                    Spacer(Modifier.width(10.dp))
                    Text("Menyimpan foto selfie, koordinat GPS & absensi ke server...", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Today's Attendance Summary Card
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Status Absensi Hari Ini", style = MaterialTheme.typography.titleMedium)
                    if (todayRecord?.checkInMockSuspected == true || todayRecord?.checkOutMockSuspected == true) {
                        MockLocationBadge()
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TimeBox(
                        label = "Jam Masuk",
                        value = todayRecord?.checkInTimeText?.let { "$it WIB" } ?: "--:--",
                        modifier = Modifier.weight(1f)
                    )
                    TimeBox(
                        label = "Jam Pulang",
                        value = todayRecord?.checkOutTimeText?.let { "$it WIB" } ?: "--:--",
                        modifier = Modifier.weight(1f)
                    )
                    TimeBox(
                        label = "Durasi",
                        value = if ((todayRecord?.durationMinutes ?: 0L) > 0L)
                            WibTimeUtils.formatDuration(todayRecord!!.durationMinutes) else "--",
                        modifier = Modifier.weight(1f)
                    )
                }

                if ((todayRecord?.lateMinutes ?: 0L) > 0L) {
                    Surface(color = StatusLateBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Schedule, contentDescription = null, tint = StatusLateFg, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Terlambat ${todayRecord!!.lateMinutes} menit dari jadwal ${schedule.startTime} WIB.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusLateFg
                            )
                        }
                    }
                }

                if (!todayRecord?.checkInAddress.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = ForestGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = todayRecord?.checkInAddress.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OpenMapButton(
                        context = context,
                        lat = todayRecord?.checkInLat,
                        lng = todayRecord?.checkInLng,
                        label = "Absen Masuk $displayName"
                    )
                }
            }
        }

        // Quick Leave Shortcut Card
        Surface(
            onClick = onOpenLeaveTab,
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_leave_card")
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        color = PaleMint,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.EventNote, contentDescription = null, tint = ForestGreen)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Pengajuan Izin, Sakit & Cuti", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (pendingLeaveCount > 0)
                                "$pendingLeaveCount pengajuan menunggu persetujuan Admin"
                            else "Ajukan izin beserta bukti pendukung",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (pendingLeaveCount > 0) {
                    Surface(color = StatusLateBg, shape = CircleShape) {
                        Text(
                            text = "$pendingLeaveCount",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = StatusLateFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }

    // Selfie Camera Dialog (triggered AFTER real GPS fix succeeds!)
    if (showSelfieDialog && activeGpsFix != null && pendingAction != null) {
        val action = pendingAction!!
        val fix = activeGpsFix!!
        SelfieCameraDialog(
            title = if (action == PendingAttendanceAction.CHECK_IN) "Selfie Absen Masuk" else "Selfie Absen Pulang",
            subtitle = "Lokasi: ${fix.address.take(65)}",
            onDismiss = {
                showSelfieDialog = false
                pendingAction = null
            },
            onCaptured = { base64 ->
                showSelfieDialog = false
                if (action == PendingAttendanceAction.CHECK_IN) {
                    viewModel.performCheckIn(fix, base64)
                } else if (todayRecord != null) {
                    viewModel.performCheckOut(todayRecord, fix, base64)
                }
                pendingAction = null
            }
        )
    }
}

@Composable
private fun SensorStatusPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    ready: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (ready) StatusPresentBg else StatusLateBg,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (ready) StatusPresentFg else StatusLateFg,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (ready) StatusPresentFg else StatusLateFg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TimeBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
