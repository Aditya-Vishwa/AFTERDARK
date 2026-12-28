const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated user cannot read or write profiles or AI settings", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("user_ai_settings").doc(ALICE_UID).get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Authenticated owner can create and update their own user profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Noir",
      email: "alice@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Sterling",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp & immutable userId mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user access to users and user_ai_settings is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    const ts = new Date(Date.now() - 5000);
    await adminDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      email: "bob@example.com",
      createdAt: ts,
      updatedAt: ts,
    });
    await adminDb.collection("user_ai_settings").doc(BOB_UID).set({
      userId: BOB_UID,
      connected: true,
      status: "connected",
      selectedModel: "gemini-2.5-flash",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("user_ai_settings").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("user_ai_settings").doc(BOB_UID).update({
      selectedModel: "gemini-2.5-pro",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User AI settings forbid raw API keys and client-side connected spoofing", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Reject raw apiKey injection
  await assertFails(
    aliceDb.collection("user_ai_settings").doc(ALICE_UID).set({
      userId: ALICE_UID,
      connected: false,
      status: "disconnected",
      selectedModel: "gemini-2.5-flash",
      apiKey: "AIzaSySecretMustNeverBeStored",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject client spoofing connected: true on create
  await assertFails(
    aliceDb.collection("user_ai_settings").doc(ALICE_UID).set({
      userId: ALICE_UID,
      connected: true,
      status: "connected",
      selectedModel: "gemini-2.5-flash",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid disconnected create mirroring UserSettingsRepository.kt
  await assertSucceeds(
    aliceDb.collection("user_ai_settings").doc(ALICE_UID).set({
      userId: ALICE_UID,
      connected: false,
      status: "disconnected",
      selectedModel: "gemini-2.5-flash",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid model selection update
  await assertSucceeds(
    aliceDb.collection("user_ai_settings").doc(ALICE_UID).update({
      selectedModel: "gemini-2.5-pro",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject client spoofing connected: true via update
  await assertFails(
    aliceDb.collection("user_ai_settings").doc(ALICE_UID).update({
      connected: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject unsupported model
  await assertFails(
    aliceDb.collection("user_ai_settings").doc(ALICE_UID).update({
      selectedModel: "unsupported-model-xyz",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Story sessions enforce owner isolation and aligned list queries", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    const ts = new Date(Date.now() - 5000);
    await adminDb.collection("story_sessions").doc("session_alice").set({
      userId: ALICE_UID,
      storyId: "story_noir_1",
      currentSceneId: "scene_1",
      status: "active",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("story_sessions").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("story_sessions").get());
});
