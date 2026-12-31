package com.example.ui.admin

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AttendanceRepository
import com.example.data.AttendanceStatus
import com.example.data.JadwalKerja
import com.example.data.Karyawan
import com.example.data.Kehadiran
import com.example.data.Liburan
import com.example.data.LogAudit
import com.example.data.Pengguna
import com.example.data.PermintaanCuti
import com.example.data.UiState
import com.example.data.friendlyFirestoreMessage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminViewModel(
    private val repository: AttendanceRepository,
    private val adminDisplayName: String
) : ViewModel() {

    private fun <T> Flow<T>.toSafeUiState(tag: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fs = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fs == null && error is CancellationException) throw error
                val root = fs ?: error
                Log.w(tag, "Admin stream error", root)
                emit(UiState.Error(friendlyFirestoreMessage(root)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val employeesState: StateFlow<UiState<List<Karyawan>>> =
        repository.observeAllEmployees().toSafeUiState("AdminEmployees")

    val usersState: StateFlow<UiState<List<Pengguna>>> =
        repository.observeAllUsers().toSafeUiState("AdminUsers")

    val attendanceState: StateFlow<UiState<List<Kehadiran>>> =
        repository.observeAllAttendance().toSafeUiState("AdminAttendance")

    val leavesState: StateFlow<UiState<List<PermintaanCuti>>> =
        repository.observeAllLeaves().toSafeUiState("AdminLeaves")

    val schedulesState: StateFlow<UiState<List<JadwalKerja>>> =
        repository.observeSchedules().toSafeUiState("AdminSchedules")

    val holidaysState: StateFlow<UiState<List<Liburan>>> =
        repository.observeHolidays().toSafeUiState("AdminHolidays")

    val auditLogsState: StateFlow<UiState<List<LogAudit>>> =
        repository.observeAuditLogs().toSafeUiState("AdminAudit")

    private val _feedback = MutableStateFlow<Pair<Boolean, String>?>(null)
    val feedback = _feedback.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    fun clearFeedback() {
        _feedback.value = null
    }

    suspend fun loadPhotoBase64(photoId: String?): String? {
        if (photoId.isNullOrBlank()) return null
        return repository.getAttendancePhoto(photoId).getOrNull()?.imageBase64
    }

    fun correctAttendance(
        record: Kehadiran,
        newStatus: AttendanceStatus,
        newCheckInHm: String,
        newCheckOutHm: String,
        newLateMinutes: Long,
        reason: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.correctAttendance(
                actorName = adminDisplayName,
                record = record,
                newStatus = newStatus,
                newCheckInHm = newCheckInHm,
                newCheckOutHm = newCheckOutHm,
                newLateMinutes = newLateMinutes,
                reason = reason
            )
            _busy.value = false
            res.fold(
                onSuccess = {
                    _feedback.value = true to "Koreksi absensi tersimpan dan tercatat di Log Audit."
                    onDone()
                },
                onFailure = { e -> _feedback.value = false to (e.localizedMessage ?: friendlyFirestoreMessage(e)) }
            )
        }
    }

    fun saveEmployee(
        existingId: String?,
        userId: String,
        employeeCode: String,
        fullName: String,
        email: String,
        phone: String,
        position: String,
        department: String,
        active: Boolean,
        workStartTime: String,
        workEndTime: String,
        lateToleranceMinutes: Int,
        workDays: List<Int>,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.upsertEmployee(
                actorName = adminDisplayName,
                existingId = existingId,
                userId = userId,
                employeeCode = employeeCode,
                fullName = fullName,
                email = email,
                phone = phone,
                position = position,
                department = department,
                active = active,
                workStartTime = workStartTime,
                workEndTime = workEndTime,
                lateToleranceMinutes = lateToleranceMinutes,
                workDays = workDays
            )
            _busy.value = false
            res.fold(
                onSuccess = {
                    _feedback.value = true to if (existingId.isNullOrBlank()) "Karyawan berhasil ditambahkan." else "Data karyawan diperbarui."
                    onDone()
                },
                onFailure = { e -> _feedback.value = false to (e.localizedMessage ?: friendlyFirestoreMessage(e)) }
            )
        }
    }

    fun deleteEmployee(karyawan: Karyawan) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.deleteEmployee(adminDisplayName, karyawan)
            _busy.value = false
            res.fold(
                onSuccess = { _feedback.value = true to "Karyawan ${karyawan.fullName} dihapus." },
                onFailure = { e -> _feedback.value = false to friendlyFirestoreMessage(e) }
            )
        }
    }

    fun toggleUserAdmin(target: Pengguna, makeAdmin: Boolean) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.setUserRole(adminDisplayName, target, makeAdmin)
            _busy.value = false
            res.fold(
                onSuccess = {
                    _feedback.value = true to "Hak akses ${target.displayName} diubah menjadi ${if (makeAdmin) "ADMIN" else "KARYAWAN"}."
                },
                onFailure = { e -> _feedback.value = false to friendlyFirestoreMessage(e) }
            )
        }
    }

    fun updateUserAccount(
        target: Pengguna,
        displayName: String,
        employeeCode: String,
        position: String,
        phone: String,
        makeAdmin: Boolean,
        active: Boolean,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.updateUserAccount(
                actorName = adminDisplayName,
                target = target,
                displayName = displayName,
                employeeCode = employeeCode,
                position = position,
                phone = phone,
                makeAdmin = makeAdmin,
                active = active
            )
            _busy.value = false
            res.fold(
                onSuccess = {
                    _feedback.value = true to "Akun ${displayName.trim()} berhasil diperbarui."
                    onDone()
                },
                onFailure = { e -> _feedback.value = false to (e.localizedMessage ?: friendlyFirestoreMessage(e)) }
            )
        }
    }

    fun deleteUserAccount(target: Pengguna, onDone: () -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.deleteUserAccount(adminDisplayName, target)
            _busy.value = false
            res.fold(
                onSuccess = {
                    _feedback.value = true to "Akun ${target.displayName} berhasil dihapus."
                    onDone()
                },
                onFailure = { e -> _feedback.value = false to (e.localizedMessage ?: friendlyFirestoreMessage(e)) }
            )
        }
    }

    fun saveDefaultSchedule(
        label: String,
        startTime: String,
        endTime: String,
        toleranceMinutes: Int,
        workDays: List<Int>
    ) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.saveDefaultSchedule(
                actorName = adminDisplayName,
                label = label,
                startTime = startTime,
                endTime = endTime,
                toleranceMinutes = toleranceMinutes,
                workDays = workDays
            )
            _busy.value = false
            res.fold(
                onSuccess = { _feedback.value = true to "Jadwal kerja standar berhasil disimpan." },
                onFailure = { e -> _feedback.value = false to (e.localizedMessage ?: friendlyFirestoreMessage(e)) }
            )
        }
    }

    fun addHoliday(dateKey: String, name: String, description: String, onDone: () -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.addHoliday(adminDisplayName, dateKey, name, description)
            _busy.value = false
            res.fold(
                onSuccess = {
                    _feedback.value = true to "Hari libur '$name' ditambahkan."
                    onDone()
                },
                onFailure = { e -> _feedback.value = false to (e.localizedMessage ?: friendlyFirestoreMessage(e)) }
            )
        }
    }

    fun deleteHoliday(liburan: Liburan) {
        viewModelScope.launch {
            val res = repository.deleteHoliday(adminDisplayName, liburan)
            res.fold(
                onSuccess = { _feedback.value = true to "Hari libur dihapus." },
                onFailure = { e -> _feedback.value = false to friendlyFirestoreMessage(e) }
            )
        }
    }

    fun reviewLeave(request: PermintaanCuti, approve: Boolean, note: String, onDone: () -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.reviewLeaveRequest(adminDisplayName, request, approve, note)
            _busy.value = false
            res.fold(
                onSuccess = {
                    _feedback.value = true to "Pengajuan ${request.employeeName} ${if (approve) "disetujui" else "ditolak"}."
                    onDone()
                },
                onFailure = { e -> _feedback.value = false to friendlyFirestoreMessage(e) }
            )
        }
    }
}
