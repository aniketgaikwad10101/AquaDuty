const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ANIKET_UID = "aniket_uid_1";
const RAHUL_UID = "rahul_uid_2";
const AMIT_UID = "amit_uid_3";
const OUTSIDER_UID = "outsider_uid_9";
const ROOM_ID = "room_alpha_1";
const DUTY_ID = "duty_20261224_1";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const pastTs = (offsetMs = 5000) => new Date(Date.now() - offsetMs);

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

async function seedRoomWithTwoMembers() {
  const created = pastTs(20000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("rooms").doc(ROOM_ID).set({
      roomName: "Flat 402 Aqua",
      inviteCode: "AQUA42",
      adminUid: ANIKET_UID,
      memberUids: [ANIKET_UID, RAHUL_UID],
      rotationOrder: [ANIKET_UID, RAHUL_UID],
      currentDutyUid: ANIKET_UID,
      currentDutyName: "Aniket",
      currentDutyId: DUTY_ID,
      nextDutyUid: RAHUL_UID,
      nextDutyName: "Rahul",
      approvalRule: "ALL",
      requiredApprovals: 1,
      reminderHour: 8,
      totalVerifiedDuties: 0,
      createdAt: created,
      updatedAt: created,
    });
    await db.collection("rooms").doc(ROOM_ID).collection("members").doc(ANIKET_UID).set({
      uid: ANIKET_UID,
      roomId: ROOM_ID,
      displayName: "Aniket",
      email: "aniket@example.com",
      mobileNumber: "9876543210",
      photoUrl: "",
      role: "ADMIN",
      status: "ACTIVE",
      rotationPosition: 1,
      completedDuties: 0,
      joinedAt: created,
      updatedAt: created,
    });
    await db.collection("rooms").doc(ROOM_ID).collection("members").doc(RAHUL_UID).set({
      uid: RAHUL_UID,
      roomId: ROOM_ID,
      displayName: "Rahul",
      email: "rahul@example.com",
      mobileNumber: "9876543211",
      photoUrl: "",
      role: "ROOMMATE",
      status: "ACTIVE",
      rotationPosition: 2,
      completedDuties: 0,
      joinedAt: created,
      updatedAt: created,
    });
    await db.collection("rooms").doc(ROOM_ID).collection("duties").doc(DUTY_ID).set({
      dutyCode: "AD-20261224-001",
      roomId: ROOM_ID,
      assignedUserId: ANIKET_UID,
      assignedUserName: "Aniket",
      assignedUserMobile: "9876543210",
      dutyDate: "2026-12-24",
      status: "ASSIGNED",
      approvedByUids: [],
      rejectedByUids: [],
      approvalsCount: 0,
      rejectionsCount: 0,
      requiredApprovals: 1,
      rejectionReason: "",
      remarks: "",
      nextAssignedUserId: RAHUL_UID,
      nextAssignedUserName: "Rahul",
      createdAt: created,
      updatedAt: created,
    });
  });
}

test("Unauthenticated user cannot read or write any collection", async () => {
  await seedRoomWithTwoMembers();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("rooms").doc(ROOM_ID).get());
  await assertFails(unauthDb.collection("users").doc(ANIKET_UID).get());
  await assertFails(unauthDb.collection("inviteCodes").doc("AQUA42").get());
  await assertFails(unauthDb.collection("rooms").where("memberUids", "array-contains", ANIKET_UID).get());
});

test("User profile strictly isolates PII to owner and blocks cross-user reads", async () => {
  const aniketDb = testEnv.authenticatedContext(ANIKET_UID).firestore();
  const rahulDb = testEnv.authenticatedContext(RAHUL_UID).firestore();
  const now = pastTs(2000);

  await assertSucceeds(
    aniketDb.collection("users").doc(ANIKET_UID).set({
      userId: ANIKET_UID,
      displayName: "Aniket",
      email: "aniket@example.com",
      mobileNumber: "9876543210",
      photoUrl: "",
      activeRoomId: "",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(rahulDb.collection("users").doc(ANIKET_UID).get());
  await assertFails(rahulDb.collection("users").doc(ANIKET_UID).update({ displayName: "Hack", updatedAt: now }));
  await assertSucceeds(aniketDb.collection("users").doc(ANIKET_UID).update({ mobileNumber: "9999999999", updatedAt: pastTs(500) }));
});

test("Outsider cannot read room, members, duties, or unfiltered rooms list", async () => {
  await seedRoomWithTwoMembers();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();

  await assertFails(outsiderDb.collection("rooms").get());
  await assertFails(outsiderDb.collection("rooms").doc(ROOM_ID).get());
  await assertFails(outsiderDb.collection("rooms").doc(ROOM_ID).collection("members").get());
  await assertFails(outsiderDb.collection("rooms").doc(ROOM_ID).collection("duties").get());
});

test("Room member can query their rooms via memberUids filter and read subcollections", async () => {
  await seedRoomWithTwoMembers();
  const rahulDb = testEnv.authenticatedContext(RAHUL_UID).firestore();

  await assertSucceeds(rahulDb.collection("rooms").where("memberUids", "array-contains", RAHUL_UID).get());
  await assertSucceeds(rahulDb.collection("rooms").doc(ROOM_ID).collection("members").get());
  await assertSucceeds(rahulDb.collection("rooms").doc(ROOM_ID).collection("duties").get());
});

test("Complete water duty workflow: submit, block self-approval, peer approve + verify atomically", async () => {
  await seedRoomWithTwoMembers();
  const aniketDb = testEnv.authenticatedContext(ANIKET_UID).firestore();
  const rahulDb = testEnv.authenticatedContext(RAHUL_UID).firestore();

  // Step 1: Assigned user (Aniket) marks duty done
  await assertSucceeds(
    aniketDb.collection("rooms").doc(ROOM_ID).collection("duties").doc(DUTY_ID).update({
      status: "PENDING_VERIFICATION",
      submittedAt: pastTs(1000),
      approvedByUids: [],
      rejectedByUids: [],
      approvalsCount: 0,
      rejectionsCount: 0,
      rejectionReason: "",
      remarks: "Filled 20L jar from filter",
      updatedAt: pastTs(1000),
    })
  );

  // Step 2: Aniket CANNOT approve his own duty
  await assertFails(
    aniketDb.collection("rooms").doc(ROOM_ID).collection("approvals").doc(`${DUTY_ID}_${ANIKET_UID}`).set({
      roomId: ROOM_ID,
      dutyId: DUTY_ID,
      dutyCode: "AD-20261224-001",
      assignedUserId: ANIKET_UID,
      assignedUserName: "Aniket",
      reviewerUid: ANIKET_UID,
      reviewerName: "Aniket",
      decision: "APPROVED",
      reason: "Self approve attempt",
      createdAt: pastTs(500),
    })
  );

  // Step 3: Rahul approves & verifies atomically via batch
  const ts = pastTs(300);
  const batch = rahulDb.batch();
  batch.set(
    rahulDb.collection("rooms").doc(ROOM_ID).collection("approvals").doc(`${DUTY_ID}_${RAHUL_UID}`),
    {
      roomId: ROOM_ID,
      dutyId: DUTY_ID,
      dutyCode: "AD-20261224-001",
      assignedUserId: ANIKET_UID,
      assignedUserName: "Aniket",
      reviewerUid: RAHUL_UID,
      reviewerName: "Rahul",
      decision: "APPROVED",
      reason: "",
      createdAt: ts,
    }
  );
  batch.update(
    rahulDb.collection("rooms").doc(ROOM_ID).collection("duties").doc(DUTY_ID),
    {
      status: "VERIFIED",
      verifiedAt: ts,
      verifiedByName: "Rahul",
      approvedByUids: [RAHUL_UID],
      approvalsCount: 1,
      nextAssignedUserId: RAHUL_UID,
      nextAssignedUserName: "Rahul",
      updatedAt: ts,
    }
  );
  batch.update(
    rahulDb.collection("rooms").doc(ROOM_ID).collection("members").doc(ANIKET_UID),
    {
      completedDuties: 1,
      updatedAt: ts,
    }
  );
  batch.update(rahulDb.collection("rooms").doc(ROOM_ID), {
    currentDutyUid: RAHUL_UID,
    currentDutyName: "Rahul",
    currentDutyId: "duty_20261225_2",
    nextDutyUid: ANIKET_UID,
    nextDutyName: "Aniket",
    totalVerifiedDuties: 1,
    updatedAt: ts,
  });
  await assertSucceeds(batch.commit());

  // Step 4: Duplicate approval must fail
  await assertFails(
    rahulDb.collection("rooms").doc(ROOM_ID).collection("approvals").doc(`${DUTY_ID}_${RAHUL_UID}`).set({
      roomId: ROOM_ID,
      dutyId: DUTY_ID,
      dutyCode: "AD-20261224-001",
      assignedUserId: ANIKET_UID,
      assignedUserName: "Aniket",
      reviewerUid: RAHUL_UID,
      reviewerName: "Rahul",
      decision: "APPROVED",
      reason: "",
      createdAt: pastTs(100),
    })
  );
});

test("New roommate can join room atomically via batch", async () => {
  await seedRoomWithTwoMembers();
  const amitDb = testEnv.authenticatedContext(AMIT_UID).firestore();
  const ts = pastTs(400);

  const batch = amitDb.batch();
  batch.update(amitDb.collection("rooms").doc(ROOM_ID), {
    memberUids: [ANIKET_UID, RAHUL_UID, AMIT_UID],
    rotationOrder: [ANIKET_UID, RAHUL_UID, AMIT_UID],
    updatedAt: ts,
  });
  batch.set(amitDb.collection("rooms").doc(ROOM_ID).collection("members").doc(AMIT_UID), {
    uid: AMIT_UID,
    roomId: ROOM_ID,
    displayName: "Amit",
    email: "amit@example.com",
    mobileNumber: "9876543212",
    photoUrl: "",
    role: "ROOMMATE",
    status: "ACTIVE",
    rotationPosition: 3,
    completedDuties: 0,
    joinedAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(batch.commit());
});

test("Future timestamp and extra ghost fields are rejected", async () => {
  const aniketDb = testEnv.authenticatedContext(ANIKET_UID).firestore();
  await assertFails(
    aniketDb.collection("users").doc(ANIKET_UID).set({
      userId: ANIKET_UID,
      displayName: "Aniket",
      isAdmin: true,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
