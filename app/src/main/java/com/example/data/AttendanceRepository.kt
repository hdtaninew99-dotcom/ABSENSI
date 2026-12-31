package com.example.data

import android.content.Context
import com.example.R
import com.example.util.GpsFix
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class AttendanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna wajib masuk dengan Google sebelum mengakses data.")

    private fun currentUserEmailVerified(): Boolean = auth.currentUser?.isEmailVerified == true

    private fun isBootstrappedAdmin(user: FirebaseUser?): Boolean =
        user != null &&
            user.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) &&
            user.isEmailVerified

    private inline fun <T> Flow<T>.logAndRethrow(
        operationType: OperationType,
        path: String,
        expectedUid: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // ---- Profile & Auth Bootstrap ----

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Pengguna> {
        val uid = user.uid
        val path = "pengguna/$uid"
        return try {
            val docRef = db.collection("pengguna").document(uid)
            val snap = docRef.get().await()
            val bootstrapped = isBootstrappedAdmin(user)
            if (snap.exists()) {
                val existing = snap.toObject(Pengguna::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) {
                    return Result.success(
                        if (bootstrapped && existing.role != UserRole.ADMIN.name) {
                            existing.copy(role = UserRole.ADMIN.name)
                        } else {
                            existing
                        }
                    )
                }
            }
            val role = if (bootstrapped) UserRole.ADMIN.name else UserRole.KARYAWAN.name
            val displayName = (user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "Pengguna HD TANI").take(100)
            val email = (user.email ?: "user@hdtani.id").take(120)
            val payload = mutableMapOf<String, Any>(
                "uid" to uid,
                "email" to email,
                "displayName" to displayName,
                "role" to role,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            user.photoUrl?.toString()?.take(500)?.takeIf { it.isNotBlank() }?.let {
                payload["photoUrl"] = it
            }
            docRef.set(payload).await()
            if (bootstrapped) {
                ensureDefaultScheduleIfMissing(uid)
            }
            Result.success(
                Pengguna(
                    id = uid,
                    uid = uid,
                    email = email,
                    displayName = displayName,
                    photoUrl = user.photoUrl?.toString(),
                    role = role,
                    active = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun checkIsAdminDoc(uid: String): Boolean {
        val user = auth.currentUser
        if (isBootstrappedAdmin(user)) return true
        return try {
            val snap = db.collection("admins").document(uid).get().await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun ensureDefaultScheduleIfMissing(adminUid: String) {
        try {
            val docRef = db.collection("jadwal_kerja").document("default")
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "scope" to "DEFAULT",
                        "label" to "Jadwal Standar HD TANI",
                        "startTime" to "08:00",
                        "endTime" to "17:00",
                        "lateToleranceMinutes" to 15L,
                        "workDays" to listOf(1L, 2L, 3L, 4L, 5L, 6L),
                        "updatedBy" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "jadwal_kerja/default")
        }
    }

    fun observeMyProfile(uid: String): Flow<Pengguna?> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("pengguna").document(uid)
                .snapshots()
                .map { snap -> snap.toObject(Pengguna::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(OperationType.GET, "pengguna/$uid", uid)
        )
    }

    // ---- Employee Streams ----

    fun observeMyEmployeeRecord(uid: String): Flow<Karyawan?> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("karyawan")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Karyawan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull()
                }
                .logAndRethrow(OperationType.LIST, "karyawan", uid)
        )
    }

    fun observeMyAttendance(uid: String): Flow<List<Kehadiran>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("kehadiran")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Kehadiran::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.dateKey }
                }
                .logAndRethrow(OperationType.LIST, "kehadiran", uid)
        )
    }

    fun observeMyLeaves(uid: String): Flow<List<PermintaanCuti>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("permintaan_cuti")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PermintaanCuti::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(OperationType.LIST, "permintaan_cuti", uid)
        )
    }

    fun observeMyNotifications(uid: String): Flow<List<Pemberitahuan>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("pemberitahuan")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Pemberitahuan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(OperationType.LIST, "pemberitahuan", uid)
        )
    }

    fun observeSchedules(): Flow<List<JadwalKerja>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("jadwal_kerja")
                .snapshots()
                .map { snap ->
                    snap.toObjects(JadwalKerja::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(OperationType.LIST, "jadwal_kerja", uid)
        )
    }

    fun observeHolidays(): Flow<List<Liburan>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("liburan")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Liburan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.dateKey }
                }
                .logAndRethrow(OperationType.LIST, "liburan", uid)
        )
    }

    // ---- Admin Streams ----

    fun observeAllUsers(): Flow<List<Pengguna>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("pengguna")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Pengguna::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
                }
                .logAndRethrow(OperationType.LIST, "pengguna", uid)
        )
    }

    fun observeAllEmployees(): Flow<List<Karyawan>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("karyawan")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Karyawan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.fullName.lowercase() }
                }
                .logAndRethrow(OperationType.LIST, "karyawan", uid)
        )
    }

    fun observeAllAttendance(): Flow<List<Kehadiran>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("kehadiran")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Kehadiran::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareByDescending<Kehadiran> { it.dateKey }.thenBy { it.employeeName.lowercase() })
                }
                .logAndRethrow(OperationType.LIST, "kehadiran", uid)
        )
    }

    fun observeAllLeaves(): Flow<List<PermintaanCuti>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("permintaan_cuti")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PermintaanCuti::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(OperationType.LIST, "permintaan_cuti", uid)
        )
    }

    fun observeAuditLogs(): Flow<List<LogAudit>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("log_audit")
                .snapshots()
                .map { snap ->
                    snap.toObjects(LogAudit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(OperationType.LIST, "log_audit", uid)
        )
    }

    // ---- Photo & Location Fetching ----

    suspend fun getAttendancePhoto(photoId: String): Result<FotoKehadiran?> {
        if (photoId.isBlank()) return Result.success(null)
        val path = "foto_kehadiran/$photoId"
        return try {
            val snap = db.collection("foto_kehadiran").document(photoId).get().await()
            val photo = snap.toObject(FotoKehadiran::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(photo)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun getAttendanceLocation(locationId: String): Result<LokasiKehadiran?> {
        if (locationId.isBlank()) return Result.success(null)
        val path = "lokasi_kehadiran/$locationId"
        return try {
            val snap = db.collection("lokasi_kehadiran").document(locationId).get().await()
            val loc = snap.toObject(LokasiKehadiran::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(loc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    // ---- Employee Actions: Check-In / Check-Out ----

    suspend fun checkIn(
        employeeName: String,
        schedule: ResolvedSchedule,
        gpsFix: GpsFix,
        selfieBase64: String
    ): Result<Kehadiran> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val nowMs = WibTimeUtils.nowMillis()
        val dateKey = WibTimeUtils.formatDateKey(nowMs)
        val timeText = WibTimeUtils.formatTimeHm(nowMs)
        val attendanceId = "${uid}_$dateKey"
        val docRef = db.collection("kehadiran").document(attendanceId)
        val path = docRef.path

        return try {
            val existing = docRef.get().await()
            if (existing.exists() && existing.getTimestamp("checkInAt") != null) {
                return Result.failure(IllegalStateException("Anda sudah melakukan Absen Masuk hari ini."))
            }

            val lateMinutes = WibTimeUtils.calculateLateMinutes(
                nowMs,
                schedule.startTime,
                schedule.lateToleranceMinutes
            )
            val status = if (lateMinutes > 0) AttendanceStatus.TERLAMBAT.name else AttendanceStatus.HADIR.name
            val photoId = "foto_in_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val locationId = "loc_in_${UUID.randomUUID().toString().replace("-", "").take(16)}"

            // 1. Save protected selfie photo
            db.collection("foto_kehadiran").document(photoId).set(
                mapOf(
                    "userId" to uid,
                    "attendanceId" to attendanceId,
                    "kind" to "CHECK_IN",
                    "imageBase64" to selfieBase64.take(500_000),
                    "mimeType" to "image/jpeg",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 2. Save separate GPS location audit doc
            db.collection("lokasi_kehadiran").document(locationId).set(
                mapOf(
                    "userId" to uid,
                    "attendanceId" to attendanceId,
                    "kind" to "CHECK_IN",
                    "latitude" to gpsFix.latitude,
                    "longitude" to gpsFix.longitude,
                    "accuracyMeters" to gpsFix.accuracyMeters.coerceIn(0.0, 50_000.0),
                    "address" to gpsFix.address.take(300),
                    "mockSuspected" to gpsFix.mockSuspected,
                    "provider" to gpsFix.provider.take(60),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 3. Create deterministic daily attendance doc (prevents duplicate check-in atomically)
            val payload = mapOf(
                "userId" to uid,
                "employeeName" to employeeName.trim().take(100).ifBlank { "Karyawan" },
                "dateKey" to dateKey,
                "checkInTimeText" to timeText,
                "checkInMillis" to nowMs,
                "checkInAt" to FieldValue.serverTimestamp(),
                "status" to status,
                "lateMinutes" to lateMinutes.toLong(),
                "durationMinutes" to 0L,
                "checkInLat" to gpsFix.latitude,
                "checkInLng" to gpsFix.longitude,
                "checkInAddress" to gpsFix.address.take(300),
                "checkInMockSuspected" to gpsFix.mockSuspected,
                "checkInPhotoId" to photoId,
                "checkInLocationId" to locationId,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()

            // 4. Create personal confirmation notification
            val statusLabel = if (lateMinutes > 0) "Terlambat ($lateMinutes mnt)" else "Tepat waktu"
            sendNotification(
                targetUid = uid,
                title = "Absen Masuk Berhasil",
                message = "Tercatat pukul $timeText WIB ($statusLabel) • ${gpsFix.address.take(100)}",
                type = "ABSENSI"
            )

            Result.success(
                Kehadiran(
                    id = attendanceId,
                    userId = uid,
                    employeeName = employeeName,
                    dateKey = dateKey,
                    checkInTimeText = timeText,
                    checkInMillis = nowMs,
                    status = status,
                    lateMinutes = lateMinutes.toLong(),
                    durationMinutes = 0L,
                    checkInLat = gpsFix.latitude,
                    checkInLng = gpsFix.longitude,
                    checkInAddress = gpsFix.address,
                    checkInMockSuspected = gpsFix.mockSuspected,
                    checkInPhotoId = photoId,
                    checkInLocationId = locationId
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun checkOut(
        todayAttendance: Kehadiran,
        gpsFix: GpsFix,
        selfieBase64: String
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val attendanceId = todayAttendance.id.ifBlank { "${uid}_${WibTimeUtils.formatDateKey()}" }
        val docRef = db.collection("kehadiran").document(attendanceId)
        val path = docRef.path

        return try {
            if (todayAttendance.checkInAt == null && todayAttendance.checkInTimeText.isNullOrBlank()) {
                return Result.failure(IllegalStateException("Anda belum melakukan Absen Masuk hari ini."))
            }
            if (todayAttendance.checkOutAt != null || !todayAttendance.checkOutTimeText.isNullOrBlank()) {
                return Result.failure(IllegalStateException("Anda sudah melakukan Absen Pulang hari ini."))
            }

            val nowMs = WibTimeUtils.nowMillis()
            val timeText = WibTimeUtils.formatTimeHm(nowMs)
            val checkInMs = todayAttendance.checkInMillis ?: todayAttendance.checkInAt?.toDate()?.time ?: nowMs
            val durationMinutes = ((nowMs - checkInMs) / 60_000L).coerceIn(0L, 1440L)
            val photoId = "foto_out_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val locationId = "loc_out_${UUID.randomUUID().toString().replace("-", "").take(16)}"

            db.collection("foto_kehadiran").document(photoId).set(
                mapOf(
                    "userId" to uid,
                    "attendanceId" to attendanceId,
                    "kind" to "CHECK_OUT",
                    "imageBase64" to selfieBase64.take(500_000),
                    "mimeType" to "image/jpeg",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("lokasi_kehadiran").document(locationId).set(
                mapOf(
                    "userId" to uid,
                    "attendanceId" to attendanceId,
                    "kind" to "CHECK_OUT",
                    "latitude" to gpsFix.latitude,
                    "longitude" to gpsFix.longitude,
                    "accuracyMeters" to gpsFix.accuracyMeters.coerceIn(0.0, 50_000.0),
                    "address" to gpsFix.address.take(300),
                    "mockSuspected" to gpsFix.mockSuspected,
                    "provider" to gpsFix.provider.take(60),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            docRef.update(
                mapOf(
                    "checkOutTimeText" to timeText,
                    "checkOutMillis" to nowMs,
                    "checkOutAt" to FieldValue.serverTimestamp(),
                    "durationMinutes" to durationMinutes,
                    "checkOutLat" to gpsFix.latitude,
                    "checkOutLng" to gpsFix.longitude,
                    "checkOutAddress" to gpsFix.address.take(300),
                    "checkOutMockSuspected" to gpsFix.mockSuspected,
                    "checkOutPhotoId" to photoId,
                    "checkOutLocationId" to locationId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            sendNotification(
                targetUid = uid,
                title = "Absen Pulang Berhasil",
                message = "Tercatat pukul $timeText WIB • Durasi kerja ${WibTimeUtils.formatDuration(durationMinutes)}",
                type = "ABSENSI"
            )

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---- Leave Requests ----

    suspend fun submitLeaveRequest(
        employeeName: String,
        type: LeaveType,
        startDate: String,
        endDate: String,
        reason: String,
        proofImageBase64: String?
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cutiId = "cuti_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "permintaan_cuti/$cutiId"
        return try {
            require(WibTimeUtils.isValidDateKey(startDate) && WibTimeUtils.isValidDateKey(endDate)) {
                "Format tanggal harus YYYY-MM-DD."
            }
            require(endDate >= startDate) {
                "Tanggal selesai tidak boleh sebelum tanggal mulai."
            }
            require(reason.trim().length >= 3) {
                "Alasan pengajuan minimal 3 karakter."
            }

            var proofPhotoId: String? = null
            if (!proofImageBase64.isNullOrBlank()) {
                val pId = "foto_cuti_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                db.collection("foto_kehadiran").document(pId).set(
                    mapOf(
                        "userId" to uid,
                        "attendanceId" to cutiId,
                        "kind" to "LEAVE_PROOF",
                        "imageBase64" to proofImageBase64.take(500_000),
                        "mimeType" to "image/jpeg",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                proofPhotoId = pId
            }

            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "employeeName" to employeeName.trim().take(100).ifBlank { "Karyawan" },
                "type" to type.name,
                "startDate" to startDate,
                "endDate" to endDate,
                "reason" to reason.trim().take(500),
                "status" to LeaveStatus.MENUNGGU.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            proofPhotoId?.let { payload["proofPhotoId"] = it }

            db.collection("permintaan_cuti").document(cutiId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelPendingLeave(leaveId: String): Result<Unit> {
        val path = "permintaan_cuti/$leaveId"
        return try {
            requireUserId()
            db.collection("permintaan_cuti").document(leaveId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notifId: String): Result<Unit> {
        val path = "pemberitahuan/$notifId"
        return try {
            requireUserId()
            db.collection("pemberitahuan").document(notifId).update("read", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun sendNotification(
        targetUid: String,
        title: String,
        message: String,
        type: String
    ) {
        val notifId = "notif_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        try {
            db.collection("pemberitahuan").document(notifId).set(
                mapOf(
                    "userId" to targetUid,
                    "title" to title.take(120),
                    "message" to message.take(400),
                    "type" to type.take(40),
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "pemberitahuan/$notifId")
        }
    }

    // ---- Admin Operations & Immutable Audit Trail ----

    private suspend fun writeAuditLog(
        actorName: String,
        action: String,
        targetType: String,
        targetId: String,
        reason: String,
        beforeSummary: String?,
        afterSummary: String?
    ) {
        val actorUid = auth.currentUser?.uid ?: return
        val logId = "audit_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val payload = mutableMapOf<String, Any>(
            "actorUid" to actorUid,
            "actorName" to actorName.trim().take(100).ifBlank { "Admin" },
            "action" to action.take(60),
            "targetType" to targetType.take(60),
            "targetId" to targetId.take(160),
            "reason" to reason.trim().take(400).ifBlank { "-" },
            "createdAt" to FieldValue.serverTimestamp()
        )
        beforeSummary?.take(500)?.let { payload["beforeSummary"] = it }
        afterSummary?.take(500)?.let { payload["afterSummary"] = it }
        try {
            db.collection("log_audit").document(logId).set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "log_audit/$logId")
        }
    }

    suspend fun reviewLeaveRequest(
        actorName: String,
        request: PermintaanCuti,
        approve: Boolean,
        adminNote: String
    ): Result<Unit> {
        val adminUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "permintaan_cuti/${request.id}"
        return try {
            val newStatus = if (approve) LeaveStatus.DISETUJUI.name else LeaveStatus.DITOLAK.name
            val note = adminNote.trim().take(400)
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus,
                "reviewedBy" to adminUid,
                "reviewedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (note.isNotBlank()) updates["adminNote"] = note

            db.collection("permintaan_cuti").document(request.id).update(updates).await()

            // Auto-reflect approved leave/sick/cuti in daily attendance records
            if (approve) {
                val mappedStatus = when (LeaveType.fromRaw(request.type)) {
                    LeaveType.SAKIT -> AttendanceStatus.SAKIT.name
                    LeaveType.CUTI -> AttendanceStatus.CUTI.name
                    LeaveType.IZIN, LeaveType.MENDADAK -> AttendanceStatus.IZIN.name
                }
                val dates = WibTimeUtils.dateRange(request.startDate, request.endDate, maxDays = 14)
                for (dateKey in dates) {
                    val attId = "${request.userId}_$dateKey"
                    val attRef = db.collection("kehadiran").document(attId)
                    val snap = attRef.get().await()
                    if (!snap.exists()) {
                        attRef.set(
                            mapOf(
                                "userId" to request.userId,
                                "employeeName" to request.employeeName.take(100),
                                "dateKey" to dateKey,
                                "status" to mappedStatus,
                                "lateMinutes" to 0L,
                                "durationMinutes" to 0L,
                                "checkInMockSuspected" to false,
                                "correctionReason" to "Persetujuan ${request.type}: ${request.reason}".take(300),
                                "correctedBy" to adminUid,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }

            sendNotification(
                targetUid = request.userId,
                title = "Pengajuan ${LeaveType.fromRaw(request.type).label} ${if (approve) "Disetujui" else "Ditolak"}",
                message = "Tanggal ${request.startDate} s/d ${request.endDate}${if (note.isNotBlank()) " • Catatan: $note" else ""}",
                type = "IZIN"
            )

            writeAuditLog(
                actorName = actorName,
                action = if (approve) "SETUJUI_IZIN" else "TOLAK_IZIN",
                targetType = "permintaan_cuti",
                targetId = request.id,
                reason = note.ifBlank { "Keputusan admin atas pengajuan ${request.employeeName}" },
                beforeSummary = request.status,
                afterSummary = newStatus
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun correctAttendance(
        actorName: String,
        record: Kehadiran,
        newStatus: AttendanceStatus,
        newCheckInHm: String,
        newCheckOutHm: String,
        newLateMinutes: Long,
        reason: String
    ): Result<Unit> {
        val adminUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "kehadiran/${record.id}"
        return try {
            require(reason.trim().length >= 3) { "Alasan koreksi wajib diisi (minimal 3 karakter)." }
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.name,
                "lateMinutes" to newLateMinutes.coerceIn(0L, 1440L),
                "correctionReason" to reason.trim().take(300),
                "correctedBy" to adminUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newCheckInHm.isNotBlank() && WibTimeUtils.isValidHm(newCheckInHm)) {
                updates["checkInTimeText"] = newCheckInHm
            }
            if (newCheckOutHm.isNotBlank() && WibTimeUtils.isValidHm(newCheckOutHm)) {
                updates["checkOutTimeText"] = newCheckOutHm
                if (newCheckInHm.isNotBlank() && WibTimeUtils.isValidHm(newCheckInHm)) {
                    val diff = (WibTimeUtils.parseHmToMinutes(newCheckOutHm) - WibTimeUtils.parseHmToMinutes(newCheckInHm))
                        .coerceIn(0, 1440)
                    updates["durationMinutes"] = diff.toLong()
                }
            }
            db.collection("kehadiran").document(record.id).update(updates).await()

            sendNotification(
                targetUid = record.userId,
                title = "Data Absensi Dikoreksi",
                message = "Tanggal ${record.dateKey} diubah menjadi ${newStatus.label}. Alasan: ${reason.trim()}",
                type = "KOREKSI"
            )

            writeAuditLog(
                actorName = actorName,
                action = "KOREKSI_ABSENSI",
                targetType = "kehadiran",
                targetId = record.id,
                reason = reason.trim(),
                beforeSummary = "status=${record.status}, in=${record.checkInTimeText ?: "-"}, out=${record.checkOutTimeText ?: "-"}",
                afterSummary = "status=${newStatus.name}, in=${newCheckInHm.ifBlank { "-" }}, out=${newCheckOutHm.ifBlank { "-" }}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertEmployee(
        actorName: String,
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
        workDays: List<Int>
    ): Result<Unit> {
        val docId = existingId?.takeIf { it.isNotBlank() }
            ?: "kry_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "karyawan/$docId"
        return try {
            requireUserId()
            require(fullName.trim().isNotEmpty()) { "Nama karyawan wajib diisi." }
            require(employeeCode.trim().isNotEmpty()) { "Kode karyawan wajib diisi." }
            require(email.trim().contains("@")) { "Email karyawan tidak valid." }
            require(WibTimeUtils.isValidHm(workStartTime) && WibTimeUtils.isValidHm(workEndTime)) {
                "Format jam kerja harus HH:mm (contoh 08:00)."
            }
            val safeWorkDays = workDays.filter { it in 1..7 }.distinct().sorted().ifEmpty { listOf(1, 2, 3, 4, 5, 6) }
            val payload = mutableMapOf<String, Any>(
                "userId" to userId.trim().take(128),
                "employeeCode" to employeeCode.trim().take(40),
                "fullName" to fullName.trim().take(100),
                "email" to email.trim().take(120),
                "position" to position.trim().take(80).ifBlank { "Staf" },
                "active" to active,
                "workStartTime" to workStartTime,
                "workEndTime" to workEndTime,
                "lateToleranceMinutes" to lateToleranceMinutes.coerceIn(0, 240).toLong(),
                "workDays" to safeWorkDays.map { it.toLong() },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            phone.trim().take(30).takeIf { it.isNotBlank() }?.let { payload["phone"] = it }
            department.trim().take(80).takeIf { it.isNotBlank() }?.let { payload["department"] = it }

            val docRef = db.collection("karyawan").document(docId)
            if (existingId.isNullOrBlank()) {
                val existingCount = db.collection("karyawan").get().await().size()
                if (existingCount >= MAX_EMPLOYEE_CAPACITY) {
                    return Result.failure(
                        IllegalStateException("Kapasitas maksimal $MAX_EMPLOYEE_CAPACITY karyawan telah tercapai. Hapus data yang tidak aktif untuk menambah baru.")
                    )
                }
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }

            writeAuditLog(
                actorName = actorName,
                action = if (existingId.isNullOrBlank()) "TAMBAH_KARYAWAN" else "UBAH_KARYAWAN",
                targetType = "karyawan",
                targetId = docId,
                reason = "Pembaruan data karyawan ${fullName.trim()}",
                beforeSummary = if (existingId.isNullOrBlank()) null else "id=$docId",
                afterSummary = "nama=${fullName.trim()}, kode=${employeeCode.trim()}, jam=$workStartTime-$workEndTime"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteEmployee(actorName: String, karyawan: Karyawan): Result<Unit> {
        val path = "karyawan/${karyawan.id}"
        return try {
            requireUserId()
            db.collection("karyawan").document(karyawan.id).delete().await()
            writeAuditLog(
                actorName = actorName,
                action = "HAPUS_KARYAWAN",
                targetType = "karyawan",
                targetId = karyawan.id,
                reason = "Hapus karyawan ${karyawan.fullName}",
                beforeSummary = "${karyawan.fullName} (${karyawan.employeeCode})",
                afterSummary = "DIHAPUS"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun setUserRole(actorName: String, target: Pengguna, makeAdmin: Boolean): Result<Unit> {
        val adminUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val newRole = if (makeAdmin) UserRole.ADMIN.name else UserRole.KARYAWAN.name
            db.collection("pengguna").document(target.uid).update(
                mapOf("role" to newRole, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            if (makeAdmin) {
                db.collection("admins").document(target.uid).set(
                    mapOf(
                        "email" to target.email.take(120),
                        "addedBy" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else if (!target.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)) {
                db.collection("admins").document(target.uid).delete().await()
            }
            writeAuditLog(
                actorName = actorName,
                action = "UBAH_ROLE_PENGGUNA",
                targetType = "pengguna",
                targetId = target.uid,
                reason = "Ubah hak akses ${target.displayName} menjadi $newRole",
                beforeSummary = target.role,
                afterSummary = newRole
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "pengguna/${target.uid}")
            Result.failure(e)
        }
    }

    suspend fun updateUserAccount(
        actorName: String,
        target: Pengguna,
        displayName: String,
        employeeCode: String,
        position: String,
        phone: String,
        makeAdmin: Boolean,
        active: Boolean
    ): Result<Unit> {
        val adminUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanName = displayName.trim().take(100)
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Nama akun tidak boleh kosong."))
        }
        val isOwner = target.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)
        val effectiveAdmin = if (isOwner) true else makeAdmin
        val effectiveActive = if (isOwner) true else active
        val newRole = if (effectiveAdmin) UserRole.ADMIN.name else UserRole.KARYAWAN.name
        val path = "pengguna/${target.uid}"

        return try {
            val updates = mapOf(
                "displayName" to cleanName,
                "employeeCode" to employeeCode.trim().take(40),
                "position" to position.trim().take(80),
                "phone" to phone.trim().take(30),
                "role" to newRole,
                "active" to effectiveActive,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("pengguna").document(target.uid).update(updates).await()

            if (effectiveAdmin) {
                db.collection("admins").document(target.uid).set(
                    mapOf(
                        "email" to target.email.take(120),
                        "addedBy" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else if (!isOwner) {
                db.collection("admins").document(target.uid).delete().await()
            }

            writeAuditLog(
                actorName = actorName,
                action = "UBAH_AKUN_PENGGUNA",
                targetType = "pengguna",
                targetId = target.uid,
                reason = "Pembaruan profil & akses akun ${target.email}",
                beforeSummary = "nama=${target.displayName}, role=${target.role}, aktif=${target.active}",
                afterSummary = "nama=$cleanName, role=$newRole, aktif=$effectiveActive"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteUserAccount(
        actorName: String,
        target: Pengguna
    ): Result<Unit> {
        val adminUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (target.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)) {
            return Result.failure(IllegalStateException("Akun pemilik utama (${BOOTSTRAPPED_ADMIN_EMAIL}) tidak dapat dihapus."))
        }
        if (target.uid == adminUid) {
            return Result.failure(IllegalStateException("Anda tidak dapat menghapus akun yang sedang digunakan saat ini."))
        }
        val path = "pengguna/${target.uid}"
        return try {
            // Unlink any karyawan records linked to this UID
            val linkedEmployees = db.collection("karyawan")
                .whereEqualTo("userId", target.uid)
                .get()
                .await()
            for (doc in linkedEmployees.documents) {
                doc.reference.update(
                    mapOf("userId" to "", "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }

            // Remove admin privilege doc if present
            db.collection("admins").document(target.uid).delete().await()

            // Delete user account document
            db.collection("pengguna").document(target.uid).delete().await()

            writeAuditLog(
                actorName = actorName,
                action = "HAPUS_AKUN_PENGGUNA",
                targetType = "pengguna",
                targetId = target.uid,
                reason = "Hapus akun pengguna ${target.email}",
                beforeSummary = "${target.displayName} (${target.email}, ${target.role})",
                afterSummary = "DIHAPUS"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveDefaultSchedule(
        actorName: String,
        label: String,
        startTime: String,
        endTime: String,
        toleranceMinutes: Int,
        workDays: List<Int>
    ): Result<Unit> {
        val adminUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("jadwal_kerja").document("default")
        return try {
            require(WibTimeUtils.isValidHm(startTime) && WibTimeUtils.isValidHm(endTime)) {
                "Format jam kerja harus HH:mm (contoh 08:00)."
            }
            val safeWorkDays = workDays.filter { it in 1..7 }.distinct().sorted().ifEmpty { listOf(1, 2, 3, 4, 5, 6) }
            val existing = docRef.get().await()
            val payload = mutableMapOf<String, Any>(
                "scope" to "DEFAULT",
                "label" to label.trim().take(100).ifBlank { "Jadwal Standar HD TANI" },
                "startTime" to startTime,
                "endTime" to endTime,
                "lateToleranceMinutes" to toleranceMinutes.coerceIn(0, 240).toLong(),
                "workDays" to safeWorkDays.map { it.toLong() },
                "updatedBy" to adminUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing.exists()) {
                docRef.update(payload).await()
            } else {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            }
            writeAuditLog(
                actorName = actorName,
                action = "UBAH_JADWAL_KERJA",
                targetType = "jadwal_kerja",
                targetId = "default",
                reason = "Pembaruan jadwal standar HD TANI",
                beforeSummary = null,
                afterSummary = "$startTime-$endTime WIB, toleransi ${toleranceMinutes}m"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "jadwal_kerja/default")
            Result.failure(e)
        }
    }

    suspend fun addHoliday(
        actorName: String,
        dateKey: String,
        name: String,
        description: String
    ): Result<Unit> {
        val adminUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docId = "libur_${dateKey.replace("-", "")}"
        return try {
            require(WibTimeUtils.isValidDateKey(dateKey)) { "Format tanggal harus YYYY-MM-DD." }
            require(name.trim().isNotEmpty()) { "Nama hari libur wajib diisi." }
            val payload = mutableMapOf<String, Any>(
                "dateKey" to dateKey,
                "name" to name.trim().take(100),
                "createdBy" to adminUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            description.trim().take(300).takeIf { it.isNotBlank() }?.let { payload["description"] = it }
            db.collection("liburan").document(docId).set(payload).await()
            writeAuditLog(
                actorName = actorName,
                action = "TAMBAH_LIBUR",
                targetType = "liburan",
                targetId = docId,
                reason = "Tambah hari libur ${name.trim()} ($dateKey)",
                beforeSummary = null,
                afterSummary = "$dateKey - ${name.trim()}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "liburan/$docId")
            Result.failure(e)
        }
    }

    suspend fun deleteHoliday(actorName: String, liburan: Liburan): Result<Unit> {
        return try {
            requireUserId()
            db.collection("liburan").document(liburan.id).delete().await()
            writeAuditLog(
                actorName = actorName,
                action = "HAPUS_LIBUR",
                targetType = "liburan",
                targetId = liburan.id,
                reason = "Hapus hari libur ${liburan.name}",
                beforeSummary = "${liburan.dateKey} - ${liburan.name}",
                afterSummary = "DIHAPUS"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "liburan/${liburan.id}")
            Result.failure(e)
        }
    }
}
