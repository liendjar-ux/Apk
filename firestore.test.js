const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const DATABASE_ID = "ai-studio-android-voicestu-e44f2685-f425-419e-8634-fae7265632d6";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      databaseId: DATABASE_ID,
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

function makePresetPayload(userId, overrides = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    userId,
    title: "Intro Podcast",
    scriptText: "Halo semua! [excited] Selamat datang di episode terbaru.",
    engineMode: "AI",
    voiceId: "Kore",
    languageCode: "id-ID",
    expressionPreset: "CERIA",
    styleInstruction: "Ucapkan dengan nada ceria dan ramah.",
    speechRate: 1.0,
    pitch: 1.0,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeClipPayload(userId, overrides = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    userId,
    text: "Halo dunia dari VoiceStudio Lite!",
    engineType: "GEMINI_AI",
    voiceLabel: "Kore • Ceria (id-ID)",
    fileName: "voicestudio_123.wav",
    mimeType: "audio/wav",
    fileSizeBytes: 98304,
    speechRate: 1.0,
    pitch: 1.0,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeProfilePayload(userId, overrides = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    userId,
    displayName: "Alice Studio",
    defaultEngineMode: "AI",
    defaultGeminiVoice: "Kore",
    defaultLanguageCode: "id-ID",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

test("Unauthenticated users are denied all reads and writes", async () => {
  const db = testEnv.unauthenticatedContext().firestore(DATABASE_ID);
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("presets").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("presets").doc("p1").set(makePresetPayload(ALICE_UID))
  );
  await assertFails(db.collection("users").doc(ALICE_UID).collection("clips").get());
});

test("UserProfile: owner can create, read, update allowed fields; cannot spoof or inject ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore(DATABASE_ID);
  const ref = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(ref.set(makeProfilePayload(ALICE_UID)));
  await assertSucceeds(ref.get());
  await assertFails(aliceDb.collection("users").get()); // list disabled

  await assertSucceeds(
    ref.update({
      defaultGeminiVoice: "Puck",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    ref.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / admin escalation
  await assertFails(
    ref.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("ScriptPreset: owner CRUD, query alignment, validation bounds, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore(DATABASE_ID);
  const presetsRef = aliceDb.collection("users").doc(ALICE_UID).collection("presets");

  // Valid create + list + update + query matching Kotlin repo
  await assertSucceeds(presetsRef.doc("preset_1").set(makePresetPayload(ALICE_UID)));
  await assertSucceeds(presetsRef.orderBy("updatedAt", "desc").get());
  await assertSucceeds(
    presetsRef.doc("preset_1").update({
      title: "Intro Baru",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId "id" key injection
  await assertFails(
    presetsRef.doc("preset_2").set(makePresetPayload(ALICE_UID, { id: "preset_2" }))
  );

  // Reject tampered future timestamp
  await assertFails(
    presetsRef.doc("preset_3").set(makePresetPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Reject out-of-range speechRate and invalid enum
  await assertFails(
    presetsRef.doc("preset_4").set(makePresetPayload(ALICE_UID, { speechRate: 5.0 }))
  );
  await assertFails(
    presetsRef.doc("preset_5").set(makePresetPayload(ALICE_UID, { engineMode: "UNKNOWN" }))
  );

  // Reject cross-user read/list/write/delete
  const bobViewingAlice = bobDb.collection("users").doc(ALICE_UID).collection("presets");
  await assertFails(bobViewingAlice.doc("preset_1").get());
  await assertFails(bobViewingAlice.get());
  await assertFails(bobViewingAlice.doc("preset_1").update({ title: "Hijack", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(bobViewingAlice.doc("preset_1").delete());

  // Owner can delete
  await assertSucceeds(presetsRef.doc("preset_1").delete());
});

test("ClipMetadata: owner create/list/delete and invalid payload denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore(DATABASE_ID);
  const clipsRef = aliceDb.collection("users").doc(ALICE_UID).collection("clips");

  await assertSucceeds(clipsRef.doc("clip_1").set(makeClipPayload(ALICE_UID)));
  await assertSucceeds(clipsRef.orderBy("createdAt", "desc").get());

  // Reject wrong engineType or negative size
  await assertFails(clipsRef.doc("clip_2").set(makeClipPayload(ALICE_UID, { engineType: "FAKE" })));
  await assertFails(clipsRef.doc("clip_3").set(makeClipPayload(ALICE_UID, { fileSizeBytes: -10 })));

  // Reject cross-user read
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("clips").doc("clip_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("clips").get());

  // Owner delete succeeds
  await assertSucceeds(clipsRef.doc("clip_1").delete());
});
