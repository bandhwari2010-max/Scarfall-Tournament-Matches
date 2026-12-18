const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_user_1";
const ADMIN_EMAIL = "bandhwari2010@gmail.com";
const PLAYER_A_UID = "player_a_123";
const PLAYER_B_UID = "player_b_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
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

function sampleMatchPayload(overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    title: "Andaman Warzone Cup",
    modeMap: "Classic BR • Andaman • 40 Players",
    mapKey: "andaman",
    format: "Squad",
    status: "upcoming",
    scheduledAtMillis: Date.now() + 3600_000,
    maxSlots: 25,
    confirmedCount: 0,
    prizeBadge: "₹2,500 Pool • Free",
    youtubeUrl: "",
    killPointValue: 1,
    roomLive: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function sampleRegistrationPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    captainIgn: "ViperSF2",
    scarfallUid: "SF2908142",
    teamName: "Apex Predators",
    teammates: ["GhostIN", "BlazeOP", "NovaX"],
    agreedToRules: true,
    status: "pending",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user: cannot read or write matches or registrations", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("matches").where("status", "in", ["upcoming", "live", "completed"]).get());
  await assertFails(unauthDb.collection("matches").doc("m1").set(sampleMatchPayload()));
});

test("Spoofed unverified admin email cannot create matches", async () => {
  const spoofDb = spoofedAdminContext().firestore();
  await assertFails(spoofDb.collection("matches").doc("m1").set(sampleMatchPayload()));
});

test("Admin can create/update matches, private room credentials, and filtered query succeeds", async () => {
  const adminDb = adminContext().firestore();
  await assertSucceeds(adminDb.collection("matches").doc("m1").set(sampleMatchPayload()));
  await assertSucceeds(
    adminDb.collection("matches").doc("m1").collection("private").doc("room").set({
      roomId: "884210",
      roomPassword: "APEX",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field or @DocumentId 'id' field
  await assertFails(adminDb.collection("matches").doc("m2").set(sampleMatchPayload({ id: "m2" })));
  await assertFails(adminDb.collection("matches").doc("m3").set(sampleMatchPayload({ isFeatured: true })));

  // Player query aligned with firestore.rules
  const playerDb = testEnv.authenticatedContext(PLAYER_A_UID).firestore();
  await assertSucceeds(
    playerDb.collection("matches").where("status", "in", ["upcoming", "live", "completed"]).get()
  );
  // Unfiltered list fails
  await assertFails(playerDb.collection("matches").get());
});

test("Player registration: pending forced on create, cannot self-confirm, cannot spoof another UID", async () => {
  const adminDb = adminContext().firestore();
  await adminDb.collection("matches").doc("m1").set(sampleMatchPayload());

  const playerADb = testEnv.authenticatedContext(PLAYER_A_UID).firestore();

  // Valid pending registration succeeds
  await assertSucceeds(
    playerADb.collection("matches").doc("m1").collection("registrations").doc(PLAYER_A_UID).set(
      sampleRegistrationPayload(PLAYER_A_UID)
    )
  );

  // Cannot self-confirm on create
  await assertFails(
    playerADb.collection("matches").doc("m1").collection("registrations").doc(PLAYER_A_UID + "_2").set(
      sampleRegistrationPayload(PLAYER_A_UID, { status: "confirmed" })
    )
  );

  // Cannot self-confirm via update
  await assertFails(
    playerADb.collection("matches").doc("m1").collection("registrations").doc(PLAYER_A_UID).update({
      status: "confirmed",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cannot register under another user's doc ID
  await assertFails(
    playerADb.collection("matches").doc("m1").collection("registrations").doc(PLAYER_B_UID).set(
      sampleRegistrationPayload(PLAYER_B_UID)
    )
  );

  // Player filtered slot list query succeeds
  await assertSucceeds(
    playerADb.collection("matches").doc("m1").collection("registrations").where("status", "in", ["pending", "confirmed"]).get()
  );
});

test("Room credentials vault: locked until BOTH roomLive == true AND registration status == confirmed", async () => {
  const adminDb = adminContext().firestore();
  await adminDb.collection("matches").doc("m1").set(sampleMatchPayload({ roomLive: false }));
  await adminDb.collection("matches").doc("m1").collection("private").doc("room").set({
    roomId: "445566",
    roomPassword: "SF2",
    updatedAt: new Date(Date.now() - 1000),
  });

  const playerADb = testEnv.authenticatedContext(PLAYER_A_UID).firestore();
  const playerBDb = testEnv.authenticatedContext(PLAYER_B_UID).firestore();

  await playerADb.collection("matches").doc("m1").collection("registrations").doc(PLAYER_A_UID).set(
    sampleRegistrationPayload(PLAYER_A_UID)
  );

  // 1. Pending player + roomLive false -> denied
  await assertFails(playerADb.collection("matches").doc("m1").collection("private").doc("room").get());

  // 2. Admin confirms Player A, but roomLive still false -> denied
  await assertSucceeds(
    adminDb.collection("matches").doc("m1").collection("registrations").doc(PLAYER_A_UID).update({
      status: "confirmed",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(playerADb.collection("matches").doc("m1").collection("private").doc("room").get());

  // 3. Admin sets roomLive = true -> Confirmed Player A succeeds, Unregistered Player B still denied!
  await assertSucceeds(
    adminDb.collection("matches").doc("m1").update({
      roomLive: true,
      confirmedCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(playerADb.collection("matches").doc("m1").collection("private").doc("room").get());
  await assertFails(playerBDb.collection("matches").doc("m1").collection("private").doc("room").get());
});

test("Leaderboard results: players can read via filtered query, only admin can write", async () => {
  const adminDb = adminContext().firestore();
  await adminDb.collection("matches").doc("m1").set(sampleMatchPayload({ status: "completed" }));

  const playerADb = testEnv.authenticatedContext(PLAYER_A_UID).firestore();
  await assertFails(
    playerADb.collection("matches").doc("m1").collection("results").doc("r1").set({
      registrationId: PLAYER_A_UID,
      teamName: "Apex Predators",
      placementPoints: 15,
      kills: 8,
      killPoints: 8,
      totalPoints: 23,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    adminDb.collection("matches").doc("m1").collection("results").doc("r1").set({
      registrationId: PLAYER_A_UID,
      teamName: "Apex Predators",
      placementPoints: 15,
      kills: 8,
      killPoints: 8,
      totalPoints: 23,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    playerADb.collection("matches").doc("m1").collection("results").where("totalPoints", ">=", 0).get()
  );
});

test("Admin allowlist: bootstrapped admin can grant organizer role, non-admin cannot self-promote", async () => {
  const adminDb = adminContext().firestore();
  const playerADb = testEnv.authenticatedContext(PLAYER_A_UID).firestore();

  // Player A cannot self-promote
  await assertFails(
    playerADb.collection("admins").doc(PLAYER_A_UID).set({
      uid: PLAYER_A_UID,
      email: "player@example.com",
      grantedBy: PLAYER_A_UID,
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Admin grants Player A organizer access
  await assertSucceeds(
    adminDb.collection("admins").doc(PLAYER_A_UID).set({
      uid: PLAYER_A_UID,
      email: "player@example.com",
      grantedBy: ADMIN_UID,
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Player A can read own admin doc and now create matches
  await assertSucceeds(playerADb.collection("admins").doc(PLAYER_A_UID).get());
  await assertSucceeds(playerADb.collection("matches").doc("m_new").set(sampleMatchPayload()));
});
