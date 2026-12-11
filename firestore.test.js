const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const PATIENT_UID = "patient_alice";
const OTHER_UID = "patient_bob";
const DOCTOR_UID = "doctor_mensah";
const ADMIN_UID = "admin_user";
const ADMIN_EMAIL = "emmanuelsansah020@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function tsPast() {
  return new Date(Date.now() - 2000);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(PATIENT_UID).get());
  await assertFails(unauth.collection("doctors").where("verificationStatus", "==", "verified").get());
  await assertFails(unauth.collection("careRequests").where("patientId", "==", PATIENT_UID).get());
});

test("User profile creation, PII isolation, and role-escalation protection", async () => {
  const aliceDb = testEnv.authenticatedContext(PATIENT_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(OTHER_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = tsPast();

  // Valid patient profile creation
  await assertSucceeds(
    aliceDb.collection("users").doc(PATIENT_UID).set({
      userId: PATIENT_UID,
      name: "Alice Mensah",
      email: "alice@example.com",
      role: "patient",
      countryCode: "GH",
      premiumActive: false,
      allergies: ["Penicillin"],
      existingConditions: ["Hypertension"],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject self-assigning admin role or starting with premiumActive=true
  await assertFails(
    bobDb.collection("users").doc(OTHER_UID).set({
      userId: OTHER_UID,
      name: "Bob",
      email: "bob@example.com",
      role: "admin",
      premiumActive: false,
      allergies: [],
      existingConditions: [],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(OTHER_UID).set({
      userId: OTHER_UID,
      name: "Bob",
      email: "bob@example.com",
      role: "patient",
      premiumActive: true,
      allergies: [],
      existingConditions: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject cross-user PII read
  await assertFails(bobDb.collection("users").doc(PATIENT_UID).get());

  // Valid owner partial update on allergies/conditions
  await assertSucceeds(
    aliceDb.collection("users").doc(PATIENT_UID).update({
      allergies: ["Penicillin", "Peanuts"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject role mutation on update
  await assertFails(
    aliceDb.collection("users").doc(PATIENT_UID).update({
      role: "doctor",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Patient subcollections: medications, vitals, reports, and transactions", async () => {
  const aliceDb = testEnv.authenticatedContext(PATIENT_UID).firestore();
  const bobDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const now = tsPast();

  await assertSucceeds(
    aliceDb.collection("users").doc(PATIENT_UID).collection("medications").doc("med_1").set({
      userId: PATIENT_UID,
      name: "Paracetamol",
      dosage: "500mg",
      scheduleTime: "08:00 AM",
      frequency: "Twice daily",
      active: true,
      takenToday: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(PATIENT_UID).collection("medications").doc("med_1").update({
      takenToday: true,
      lastTakenDate: "2026-12-11",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("users").doc(PATIENT_UID).collection("medications").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(PATIENT_UID).collection("vitals").doc("v_1").set({
      userId: PATIENT_UID,
      type: "Blood Pressure",
      value: "120/80",
      unit: "mmHg",
      status: "Normal",
      recordedAtLabel: "2026-12-11 09:00",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(PATIENT_UID).collection("reports").doc("r_1").set({
      userId: PATIENT_UID,
      title: "Full Blood Count",
      reportDate: "2026-12-11",
      sourceType: "text",
      summary: "Normal values overall.",
      keyFindings: ["Hemoglobin 13.5 g/dL"],
      abnormalFindings: [],
      questionsForDoctor: ["Should I repeat in 6 months?"],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(PATIENT_UID).collection("transactions").doc("tx_1").set({
      userId: PATIENT_UID,
      reference: "AD-123456",
      amountMinor: 2500,
      currency: "GHS",
      planName: "30-Day Doctor Access Pass",
      paymentMethod: "MTN Mobile Money",
      status: "success",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Doctors directory: self-registration starts pending, cannot self-verify, admin approves", async () => {
  const docDb = testEnv.authenticatedContext(DOCTOR_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(PATIENT_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const spoofAdminDb = testEnv.authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  const now = tsPast();

  // Doctor cannot create directly as verified
  await assertFails(
    docDb.collection("doctors").doc(DOCTOR_UID).set({
      doctorId: DOCTOR_UID,
      fullName: "Dr. Kwame Mensah",
      specialty: "General Practitioner",
      qualifications: "MBChB",
      contactNumber: "+233 24 123 4567",
      verificationStatus: "verified",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Doctor creates as pending
  await assertSucceeds(
    docDb.collection("doctors").doc(DOCTOR_UID).set({
      doctorId: DOCTOR_UID,
      fullName: "Dr. Kwame Mensah",
      specialty: "General Practitioner",
      qualifications: "MBChB",
      contactNumber: "+233 24 123 4567",
      bio: "Community doctor in Accra",
      availability: "Mon-Fri 9AM-5PM",
      verificationStatus: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Doctor cannot self-verify
  await assertFails(
    docDb.collection("doctors").doc(DOCTOR_UID).update({
      verificationStatus: "verified",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Unverified email spoof cannot approve
  await assertFails(
    spoofAdminDb.collection("doctors").doc(DOCTOR_UID).update({
      verificationStatus: "verified",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Verified admin approves doctor
  await assertSucceeds(
    adminDb.collection("doctors").doc(DOCTOR_UID).update({
      verificationStatus: "verified",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Patient filtered list query succeeds; unfiltered query fails
  await assertSucceeds(aliceDb.collection("doctors").where("verificationStatus", "==", "verified").get());
  await assertFails(aliceDb.collection("doctors").get());
});

test("Care requests, appointments, sharedProfiles, and conversations", async () => {
  const now = tsPast();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("doctors").doc(DOCTOR_UID).set({
      doctorId: DOCTOR_UID,
      fullName: "Dr. Kwame Mensah",
      specialty: "General Practitioner",
      qualifications: "MBChB",
      contactNumber: "+233 24 123 4567",
      verificationStatus: "verified",
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(PATIENT_UID).firestore();
  const docDb = testEnv.authenticatedContext(DOCTOR_UID).firestore();
  const bobDb = testEnv.authenticatedContext(OTHER_UID).firestore();

  // Care Request
  await assertSucceeds(
    aliceDb.collection("careRequests").doc("req_1").set({
      patientId: PATIENT_UID,
      patientName: "Alice",
      patientEmail: "alice@example.com",
      doctorId: DOCTOR_UID,
      doctorName: "Dr. Kwame Mensah",
      specialty: "General Practitioner",
      contactNumber: "+233 24 123 4567",
      message: "Persistent mild headache for 2 days.",
      shareHealthProfile: true,
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("careRequests").where("patientId", "==", PATIENT_UID).get());
  await assertSucceeds(docDb.collection("careRequests").where("doctorId", "==", DOCTOR_UID).get());
  await assertFails(bobDb.collection("careRequests").doc("req_1").get());

  // Doctor replies to care request
  await assertSucceeds(
    docDb.collection("careRequests").doc("req_1").update({
      doctorReply: "Stay hydrated and let us schedule a checkup.",
      status: "connected",
      repliedAtLabel: "2026-12-11 09:35",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Appointment creation, doctor approval, terminal lock
  await assertSucceeds(
    aliceDb.collection("appointments").doc("appt_1").set({
      patientId: PATIENT_UID,
      patientName: "Alice",
      doctorId: DOCTOR_UID,
      doctorName: "Dr. Kwame Mensah",
      specialty: "General Practitioner",
      date: "2026-12-14",
      time: "10:00 AM",
      reason: "Follow-up headache check",
      consultationType: "Video / Phone",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    docDb.collection("appointments").doc("appt_1").update({
      status: "completed",
      doctorNotes: "Reviewed hydration and vitals.",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Terminal state cannot be overwritten by non-admin
  await assertFails(
    aliceDb.collection("appointments").doc("appt_1").update({
      status: "cancelled",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Shared Health Profile
  const sharedId = `${PATIENT_UID}_${DOCTOR_UID}`;
  await assertSucceeds(
    aliceDb.collection("sharedProfiles").doc(sharedId).set({
      patientId: PATIENT_UID,
      patientName: "Alice",
      doctorId: DOCTOR_UID,
      memberUids: [PATIENT_UID, DOCTOR_UID],
      allergies: ["Penicillin"],
      existingConditions: ["Hypertension"],
      vitalsSummary: "BP 120/80 mmHg",
      medicationsSummary: "Amlodipine 5mg Once daily",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(docDb.collection("sharedProfiles").doc(sharedId).get());
  await assertFails(bobDb.collection("sharedProfiles").doc(sharedId).get());

  // Conversation + Messages
  const convId = `${PATIENT_UID}_${DOCTOR_UID}`;
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      patientId: PATIENT_UID,
      patientName: "Alice",
      doctorId: DOCTOR_UID,
      doctorName: "Dr. Kwame Mensah",
      specialty: "General Practitioner",
      doctorPhone: "+233 24 123 4567",
      memberUids: [PATIENT_UID, DOCTOR_UID],
      lastMessage: "Hello Doctor",
      lastMessageAtLabel: "09:40 AM",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").set({
      senderId: PATIENT_UID,
      senderName: "Alice",
      memberUids: [PATIENT_UID, DOCTOR_UID],
      text: "Hello Doctor",
      sentAtLabel: "09:40 AM",
      createdAt: now,
    })
  );
  await assertSucceeds(docDb.collection("conversations").where("memberUids", "array-contains", DOCTOR_UID).get());
  await assertFails(bobDb.collection("conversations").doc(convId).collection("messages").get());
});
