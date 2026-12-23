const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_123";
const BOB_UID = "bob_user_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowMinus(ms = 1000) {
  return new Date(Date.now() - ms);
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

test("Unauthenticated users cannot read or write any user data", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Hacker",
      preferredLanguage: "ENGLISH",
      voiceGender: "FEMALE",
      personalityMode: "FRIENDLY",
      autoSpeakReplies: true,
      memoryConsentGranted: false,
      onboardingCompleted: true,
      createdAt: nowMinus(5000),
      updatedAt: nowMinus(5000),
    })
  );
});

test("Owner can create, read, update, and delete own UserProfile; rejects ghost fields & future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = nowMinus(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Ankush",
      preferredLanguage: "HINGLISH",
      voiceGender: "FEMALE",
      personalityMode: "ALL_IN_ONE",
      autoSpeakReplies: true,
      memoryConsentGranted: false,
      onboardingCompleted: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  // Listing /users is forbidden
  await assertFails(aliceDb.collection("users").get());

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      memoryConsentGranted: true,
      voiceGender: "MALE",
      personalityMode: "CARING",
      updatedAt: nowMinus(1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: nowMinus(500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Future",
      updatedAt: new Date(Date.now() + 120000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: nowMinus(200),
      updatedAt: nowMinus(200),
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = nowMinus(5000);
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredLanguage: "ENGLISH",
      voiceGender: "FEMALE",
      personalityMode: "FRIENDLY",
      autoSpeakReplies: false,
      memoryConsentGranted: true,
      onboardingCompleted: true,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").set({
      userId: ALICE_UID,
      content: "Loves evening chai",
      category: "PREFERENCE",
      source: "USER_ADDED",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").delete());
});

test("Conversations, messages, and memories enforce Kotlin-aligned schemas & ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = nowMinus(8000);
  const convRef = aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1");

  // List empty subcollection must succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").orderBy("updatedAt", "desc").get()
  );

  await assertSucceeds(
    convRef.set({
      userId: ALICE_UID,
      title: "Evening chat",
      lastMessagePreview: "Namaste!",
      personalityMode: "CARING",
      language: "HINDI",
      messageCount: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject @DocumentId `id` key written inside document
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_bad").set({
      id: "conv_bad",
      userId: ALICE_UID,
      title: "Bad",
      lastMessagePreview: "",
      personalityMode: "FRIENDLY",
      language: "ENGLISH",
      messageCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  const msgRef = convRef.collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      role: "USER",
      text: "Namaste Ankush AI!",
      personalityMode: "CARING",
      language: "HINDI",
      createdAt: created,
    })
  );

  // Messages are immutable (no update allowed)
  await assertFails(msgRef.update({ text: "Tampered" }));

  // Valid memory CRUD
  const memRef = aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1");
  await assertSucceeds(
    memRef.set({
      userId: ALICE_UID,
      content: "Preparing for Android developer interviews",
      category: "GOAL",
      source: "USER_ADDED",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    memRef.update({
      content: "Building Kotlin Compose AI apps",
      category: "GOAL",
      updatedAt: nowMinus(1000),
    })
  );
  // Reject oversized memory content (>500 chars)
  await assertFails(
    memRef.update({
      content: "x".repeat(501),
      updatedAt: nowMinus(500),
    })
  );
  await assertSucceeds(memRef.delete());
});
