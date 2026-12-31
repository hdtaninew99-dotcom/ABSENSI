const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_hd_01";
const ADMIN_EMAIL = "hdtaninew99@gmail.com";
const ALICE_UID = "emp_alice_01";
const BOB_UID = "emp_bob_02";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function adminCtx() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function unverifiedAdminSpoofCtx() {
  return testEnv.authenticatedContext("spoof_01", {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
}

test("Unauthenticated users are completely blocked", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("kehadiran").get());
  await assertFails(db.collection("karyawan").get());
  await assertFails(db.collection("pengguna").doc(ALICE_UID).get());
  await assertFails(db.collection("log_audit").get());
});

test("Email spoofing attack with email_verified=false is rejected", async () => {
  const spoofDb = unverifiedAdminSpoofCtx().firestore();
  await assertFails(spoofDb.collection("karyawan").get());
  await assertFails(
    spoofDb.collection("pengguna").doc("spoof_01").set({
      uid: "spoof_01",
      email: ADMIN_EMAIL,
      displayName: "Spoofer",
      role: "ADMIN",
      active: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Employee cannot self-assign ADMIN role or read other employees", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  // Self-assigning ADMIN fails
  await assertFails(
    aliceDb.collection("pengguna").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@hdtani.id",
      displayName: "Alice",
      role: "ADMIN",
      active: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  // Creating own KARYAWAN profile succeeds
  await assertSucceeds(
    aliceDb.collection("pengguna").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@hdtani.id",
      displayName: "Alice",
      role: "KARYAWAN",
      active: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  // Employee cannot promote self on update
  await assertFails(
    aliceDb.collection("pengguna").doc(ALICE_UID).update({
      role: "ADMIN",
      updatedAt: pastDate(1000),
    })
  );
  // Shadow update with ghost field fails
  await assertFails(
    aliceDb.collection("pengguna").doc(ALICE_UID).update({
      displayName: "Alice B",
      ghostField: true,
      updatedAt: pastDate(1000),
    })
  );
});

test("Employee check-in, single check-out, cross-user denial & photo/location isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const docId = `${ALICE_UID}_2026-12-28`;
  const ts = pastDate(10000);

  // Valid check-in
  await assertSucceeds(
    aliceDb.collection("kehadiran").doc(docId).set({
      userId: ALICE_UID,
      employeeName: "Alice Sari",
      dateKey: "2026-12-28",
      checkInTimeText: "07:55",
      checkInMillis: Date.now() - 10000,
      checkInAt: ts,
      status: "HADIR",
      lateMinutes: 0,
      durationMinutes: 0,
      checkInLat: -6.2,
      checkInLng: 106.8,
      checkInAddress: "Jakarta Pusat",
      checkInMockSuspected: false,
      checkInPhotoId: "photo_in_1",
      checkInLocationId: "loc_in_1",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("kehadiran").doc(`${ALICE_UID}_2026-12-29`).set({
      userId: ALICE_UID,
      employeeName: "Alice Sari",
      dateKey: "2026-12-29",
      status: "HADIR",
      lateMinutes: 0,
      durationMinutes: 0,
      checkInMockSuspected: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Bob cannot read or query Alice's attendance
  await assertFails(bobDb.collection("kehadiran").doc(docId).get());
  await assertFails(bobDb.collection("kehadiran").get());
  // Alice's scoped query succeeds
  await assertSucceeds(aliceDb.collection("kehadiran").where("userId", "==", ALICE_UID).get());

  // Valid single check-out by Alice
  await assertSucceeds(
    aliceDb.collection("kehadiran").doc(docId).update({
      checkOutTimeText: "17:02",
      checkOutMillis: Date.now() - 2000,
      checkOutAt: pastDate(2000),
      durationMinutes: 547,
      checkOutLat: -6.201,
      checkOutLng: 106.801,
      checkOutAddress: "Jakarta Pusat",
      checkOutMockSuspected: false,
      checkOutPhotoId: "photo_out_1",
      checkOutLocationId: "loc_out_1",
      updatedAt: pastDate(2000),
    })
  );

  // Second check-out by employee is blocked
  await assertFails(
    aliceDb.collection("kehadiran").doc(docId).update({
      checkOutTimeText: "18:00",
      checkOutAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Employee cannot modify status or tamper check-in
  await assertFails(
    aliceDb.collection("kehadiran").doc(docId).update({
      status: "IZIN",
      updatedAt: pastDate(1000),
    })
  );

  // Photo & Location isolation
  await assertSucceeds(
    aliceDb.collection("foto_kehadiran").doc("photo_in_1").set({
      userId: ALICE_UID,
      attendanceId: docId,
      kind: "CHECK_IN",
      imageBase64: "iVBORw0KGgoAAAANSUhEUg==",
      mimeType: "image/jpeg",
      createdAt: ts,
    })
  );
  await assertFails(bobDb.collection("foto_kehadiran").doc("photo_in_1").get());
  await assertFails(aliceDb.collection("foto_kehadiran").doc("photo_in_1").update({ mimeType: "image/png" }));

  // Admin can read all, correct attendance, and write immutable audit log
  const admDb = adminCtx().firestore();
  await assertSucceeds(admDb.collection("kehadiran").get());
  await assertSucceeds(admDb.collection("foto_kehadiran").doc("photo_in_1").get());
  await assertSucceeds(
    admDb.collection("kehadiran").doc(docId).update({
      status: "TERLAMBAT",
      lateMinutes: 10,
      correctionReason: "Koreksi jadwal manual",
      correctedBy: ADMIN_UID,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    admDb.collection("log_audit").doc("audit_1").set({
      actorUid: ADMIN_UID,
      actorName: "Pemilik HD TANI",
      action: "KOREKSI_ABSENSI",
      targetType: "kehadiran",
      targetId: docId,
      reason: "Koreksi jadwal manual",
      beforeSummary: "HADIR",
      afterSummary: "TERLAMBAT",
      createdAt: pastDate(500),
    })
  );
  // Audit log is strictly immutable
  await assertFails(admDb.collection("log_audit").doc("audit_1").update({ reason: "Ubah" }));
  await assertFails(admDb.collection("log_audit").doc("audit_1").delete());
});

test("Leave requests: employee submits MENUNGGU, admin approves/rejects", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const admDb = adminCtx().firestore();
  const ts = pastDate(5000);

  // Employee cannot pre-approve own leave
  await assertFails(
    aliceDb.collection("permintaan_cuti").doc("cuti_bad").set({
      userId: ALICE_UID,
      employeeName: "Alice",
      type: "IZIN",
      startDate: "2026-12-29",
      endDate: "2026-12-29",
      reason: "Keperluan keluarga",
      status: "DISETUJUI",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid submission
  await assertSucceeds(
    aliceDb.collection("permintaan_cuti").doc("cuti_1").set({
      userId: ALICE_UID,
      employeeName: "Alice",
      type: "SAKIT",
      startDate: "2026-12-29",
      endDate: "2026-12-30",
      reason: "Demam tinggi istirahat",
      status: "MENUNGGU",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Employee cannot approve own leave
  await assertFails(
    aliceDb.collection("permintaan_cuti").doc("cuti_1").update({
      status: "DISETUJUI",
      updatedAt: pastDate(1000),
    })
  );

  // Admin approves
  await assertSucceeds(
    admDb.collection("permintaan_cuti").doc("cuti_1").update({
      status: "DISETUJUI",
      adminNote: "Semoga lekas sembuh",
      reviewedBy: ADMIN_UID,
      reviewedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Once approved, employee cannot delete
  await assertFails(aliceDb.collection("permintaan_cuti").doc("cuti_1").delete());
});

test("Work schedules and holidays readable by employees, writable only by admin", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const admDb = adminCtx().firestore();
  const ts = pastDate(5000);

  await assertFails(
    aliceDb.collection("jadwal_kerja").doc("default").set({
      scope: "DEFAULT",
      label: "Jadwal Standar",
      startTime: "08:00",
      endTime: "17:00",
      lateToleranceMinutes: 15,
      workDays: [1, 2, 3, 4, 5, 6],
      updatedBy: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    admDb.collection("jadwal_kerja").doc("default").set({
      scope: "DEFAULT",
      label: "Jadwal Standar HD TANI",
      startTime: "08:00",
      endTime: "17:00",
      lateToleranceMinutes: 15,
      workDays: [1, 2, 3, 4, 5, 6],
      updatedBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(aliceDb.collection("jadwal_kerja").get());
  await assertSucceeds(
    admDb.collection("liburan").doc("hol_1").set({
      dateKey: "2027-01-01",
      name: "Tahun Baru",
      description: "Libur nasional",
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("liburan").get());
  await assertFails(aliceDb.collection("liburan").doc("hol_1").delete());
});
