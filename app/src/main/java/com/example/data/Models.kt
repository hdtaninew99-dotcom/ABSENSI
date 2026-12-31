package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val BOOTSTRAPPED_ADMIN_EMAIL = "hdtaninew99@gmail.com"
const val MAX_EMPLOYEE_CAPACITY = 50

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class UserRole(val label: String) {
    ADMIN("Admin / Pemilik"),
    KARYAWAN("Karyawan");

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: KARYAWAN
    }
}

enum class AttendanceStatus(val label: String) {
    HADIR("Hadir"),
    TERLAMBAT("Terlambat"),
    IZIN("Izin"),
    SAKIT("Sakit"),
    CUTI("Cuti"),
    ALPHA("Belum Hadir");

    companion object {
        fun fromRaw(raw: String?): AttendanceStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ALPHA
    }
}

enum class LeaveType(val label: String) {
    IZIN("Izin Pribadi"),
    SAKIT("Sakit"),
    CUTI("Cuti"),
    MENDADAK("Keperluan Mendadak");

    companion object {
        fun fromRaw(raw: String?): LeaveType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: IZIN
    }
}

enum class LeaveStatus(val label: String) {
    MENUNGGU("Menunggu"),
    DISETUJUI("Disetujui"),
    DITOLAK("Ditolak");

    companion object {
        fun fromRaw(raw: String?): LeaveStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MENUNGGU
    }
}

@Keep
@IgnoreExtraProperties
data class Pengguna(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val role: String = UserRole.KARYAWAN.name,
    val employeeCode: String? = null,
    val position: String? = null,
    val phone: String? = null,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Karyawan(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeCode: String = "",
    val fullName: String = "",
    val email: String = "",
    val phone: String? = null,
    val position: String = "",
    val department: String? = null,
    val active: Boolean = true,
    val workStartTime: String = "08:00",
    val workEndTime: String = "17:00",
    val lateToleranceMinutes: Long = 15L,
    val workDays: List<Long> = listOf(1L, 2L, 3L, 4L, 5L, 6L),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Kehadiran(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeName: String = "",
    val dateKey: String = "",
    val checkInTimeText: String? = null,
    val checkOutTimeText: String? = null,
    val checkInMillis: Long? = null,
    val checkOutMillis: Long? = null,
    @ServerTimestamp val checkInAt: Timestamp? = null,
    val checkOutAt: Timestamp? = null,
    val status: String = AttendanceStatus.HADIR.name,
    val lateMinutes: Long = 0L,
    val durationMinutes: Long = 0L,
    val checkInLat: Double? = null,
    val checkInLng: Double? = null,
    val checkInAddress: String? = null,
    val checkInMockSuspected: Boolean = false,
    val checkOutLat: Double? = null,
    val checkOutLng: Double? = null,
    val checkOutAddress: String? = null,
    val checkOutMockSuspected: Boolean? = null,
    val checkInPhotoId: String? = null,
    val checkOutPhotoId: String? = null,
    val checkInLocationId: String? = null,
    val checkOutLocationId: String? = null,
    val correctionReason: String? = null,
    val correctedBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FotoKehadiran(
    @DocumentId val id: String = "",
    val userId: String = "",
    val attendanceId: String = "",
    val kind: String = "CHECK_IN",
    val imageBase64: String = "",
    val mimeType: String = "image/jpeg",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LokasiKehadiran(
    @DocumentId val id: String = "",
    val userId: String = "",
    val attendanceId: String = "",
    val kind: String = "CHECK_IN",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val address: String = "",
    val mockSuspected: Boolean = false,
    val provider: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class JadwalKerja(
    @DocumentId val id: String = "",
    val scope: String = "DEFAULT",
    val employeeId: String? = null,
    val userId: String? = null,
    val label: String = "Jadwal Standar HD TANI",
    val startTime: String = "08:00",
    val endTime: String = "17:00",
    val lateToleranceMinutes: Long = 15L,
    val workDays: List<Long> = listOf(1L, 2L, 3L, 4L, 5L, 6L),
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PermintaanCuti(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeName: String = "",
    val type: String = LeaveType.IZIN.name,
    val startDate: String = "",
    val endDate: String = "",
    val reason: String = "",
    val proofPhotoId: String? = null,
    val status: String = LeaveStatus.MENUNGGU.name,
    val adminNote: String? = null,
    val reviewedBy: String? = null,
    val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Liburan(
    @DocumentId val id: String = "",
    val dateKey: String = "",
    val name: String = "",
    val description: String? = null,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Pemberitahuan(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val message: String = "",
    val type: String = "ABSENSI",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LogAudit(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val reason: String = "",
    val beforeSummary: String? = null,
    val afterSummary: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class ResolvedSchedule(
    val label: String,
    val startTime: String,
    val endTime: String,
    val lateToleranceMinutes: Int,
    val workDays: List<Int>
) {
    companion object {
        val DEFAULT = ResolvedSchedule(
            label = "Jadwal Standar HD TANI",
            startTime = "08:00",
            endTime = "17:00",
            lateToleranceMinutes = 15,
            workDays = listOf(1, 2, 3, 4, 5, 6)
        )
    }
}
