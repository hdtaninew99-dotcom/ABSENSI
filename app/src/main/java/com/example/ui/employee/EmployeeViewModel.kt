package com.example.ui.employee

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AttendanceRepository
import com.example.data.JadwalKerja
import com.example.data.Karyawan
import com.example.data.Kehadiran
import com.example.data.LeaveType
import com.example.data.Liburan
import com.example.data.Pemberitahuan
import com.example.data.Pengguna
import com.example.data.PermintaanCuti
import com.example.data.ResolvedSchedule
import com.example.data.UiState
import com.example.data.WibTimeUtils
import com.example.data.friendlyFirestoreMessage
import com.example.util.GpsFix
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class EmployeeViewModel(
    private val repository: AttendanceRepository,
    private val currentUserId: String,
    private val fallbackDisplayName: String
) : ViewModel() {

    private fun <T> Flow<T>.toSafeUiState(tag: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(tag, "Stream error", rootError)
                emit(UiState.Error(friendlyFirestoreMessage(rootError)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val myProfile: StateFlow<Pengguna?> = repository.observeMyProfile(currentUserId)
        .catch { error ->
            val fs = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fs == null && error is CancellationException) throw error
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val myEmployee: StateFlow<Karyawan?> = repository.observeMyEmployeeRecord(currentUserId)
        .catch { error ->
            val fs = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fs == null && error is CancellationException) throw error
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val attendanceState: StateFlow<UiState<List<Kehadiran>>> =
        repository.observeMyAttendance(currentUserId).toSafeUiState("EmpAttendance")

    val leavesState: StateFlow<UiState<List<PermintaanCuti>>> =
        repository.observeMyLeaves(currentUserId).toSafeUiState("EmpLeaves")

    val notificationsState: StateFlow<UiState<List<Pemberitahuan>>> =
        repository.observeMyNotifications(currentUserId).toSafeUiState("EmpNotifs")

    private val schedulesFlow: Flow<List<JadwalKerja>> = repository.observeSchedules()
        .catch { error ->
            val fs = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fs == null && error is CancellationException) throw error
            emit(emptyList())
        }

    val holidaysFlow: StateFlow<List<Liburan>> = repository.observeHolidays()
        .catch { error ->
            val fs = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fs == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val resolvedSchedule: StateFlow<ResolvedSchedule> = combine(myEmployee, schedulesFlow) { emp, schedules ->
        if (emp != null) {
            ResolvedSchedule(
                label = "Jadwal Khusus (${emp.position})",
                startTime = emp.workStartTime,
                endTime = emp.workEndTime,
                lateToleranceMinutes = emp.lateToleranceMinutes.toInt(),
                workDays = emp.workDays.map { it.toInt() }
            )
        } else {
            val empSched = schedules.firstOrNull { it.scope == "EMPLOYEE" && it.userId == currentUserId }
            val def = empSched ?: schedules.firstOrNull { it.scope == "DEFAULT" }
            if (def != null) {
                ResolvedSchedule(
                    label = def.label,
                    startTime = def.startTime,
                    endTime = def.endTime,
                    lateToleranceMinutes = def.lateToleranceMinutes.toInt(),
                    workDays = def.workDays.map { it.toInt() }
                )
            } else {
                ResolvedSchedule.DEFAULT
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ResolvedSchedule.DEFAULT)

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting = _isSubmitting.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<Pair<Boolean, String>?>(null)
    val feedbackMessage = _feedbackMessage.asStateFlow()

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun resolveEmployeeName(): String =
        myEmployee.value?.fullName?.takeIf { it.isNotBlank() }
            ?: myProfile.value?.displayName?.takeIf { it.isNotBlank() }
            ?: fallbackDisplayName.ifBlank { "Karyawan HD TANI" }

    fun performCheckIn(gpsFix: GpsFix, selfieBase64: String) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.checkIn(
                employeeName = resolveEmployeeName(),
                schedule = resolvedSchedule.value,
                gpsFix = gpsFix,
                selfieBase64 = selfieBase64
            )
            _isSubmitting.value = false
            result.fold(
                onSuccess = { att ->
                    val statusInfo = if (att.lateMinutes > 0) "Terlambat ${att.lateMinutes} menit" else "Tepat waktu"
                    val mockWarn = if (gpsFix.mockSuspected) " (Indikasi GPS tidak wajar tercatat)" else ""
                    _feedbackMessage.value = true to "Absen Masuk berhasil pukul ${att.checkInTimeText} WIB — $statusInfo$mockWarn"
                },
                onFailure = { e ->
                    _feedbackMessage.value = false to (e.localizedMessage ?: friendlyFirestoreMessage(e))
                }
            )
        }
    }

    fun performCheckOut(todayRecord: Kehadiran, gpsFix: GpsFix, selfieBase64: String) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.checkOut(
                todayAttendance = todayRecord,
                gpsFix = gpsFix,
                selfieBase64 = selfieBase64
            )
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    val mockWarn = if (gpsFix.mockSuspected) " (Indikasi GPS tidak wajar tercatat)" else ""
                    _feedbackMessage.value = true to "Absen Pulang berhasil tercatat.$mockWarn"
                },
                onFailure = { e ->
                    _feedbackMessage.value = false to (e.localizedMessage ?: friendlyFirestoreMessage(e))
                }
            )
        }
    }

    fun submitLeave(
        type: LeaveType,
        startDate: String,
        endDate: String,
        reason: String,
        proofBase64: String?,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.submitLeaveRequest(
                employeeName = resolveEmployeeName(),
                type = type,
                startDate = startDate,
                endDate = endDate,
                reason = reason,
                proofImageBase64 = proofBase64
            )
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    _feedbackMessage.value = true to "Pengajuan ${type.label} berhasil dikirim dan menunggu persetujuan Admin."
                    onSuccess()
                },
                onFailure = { e ->
                    _feedbackMessage.value = false to (e.localizedMessage ?: friendlyFirestoreMessage(e))
                }
            )
        }
    }

    fun cancelLeave(leaveId: String) {
        viewModelScope.launch {
            val result = repository.cancelPendingLeave(leaveId)
            result.fold(
                onSuccess = { _feedbackMessage.value = true to "Pengajuan izin dibatalkan." },
                onFailure = { e -> _feedbackMessage.value = false to friendlyFirestoreMessage(e) }
            )
        }
    }

    fun markRead(notifId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notifId)
        }
    }

    suspend fun loadPhotoBase64(photoId: String?): String? {
        if (photoId.isNullOrBlank()) return null
        return repository.getAttendancePhoto(photoId).getOrNull()?.imageBase64
    }

    fun todayDateKey(): String = WibTimeUtils.formatDateKey()
}
