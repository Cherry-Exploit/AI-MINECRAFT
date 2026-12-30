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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write conversations", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .set({
        userId: ALICE_UID,
        title: "Unauthorized",
        edition: "UNIVERSAL",
        messageCount: 0,
        lastMessagePreview: "",
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});

test("Owner can create, list, update, and delete conversation and messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .set({
        userId: ALICE_UID,
        title: "Emerald Katana Mod",
        edition: "JAVA",
        capabilityTag: "Fabric Java Class",
        messageCount: 0,
        lastMessagePreview: "",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .update({
        messageCount: 1,
        lastMessagePreview: "Hello!",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .collection("messages")
      .doc("msg_1")
      .set({
        userId: ALICE_UID,
        conversationId: "conv_1",
        role: "user",
        content: "Create a Fabric emerald katana mod",
        status: "complete",
        createdAt: new Date(Date.now() - 1000),
      })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .update({
        createdAt: new Date(Date.now() - 500),
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject cross-user read/write
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .delete()
  );
});

test("Generated file metadata enforces exact 500 MB cap", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 1000);

  // Exact 500 MB -> ACCEPTED
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("generated_files")
      .doc("file_500mb")
      .set({
        userId: ALICE_UID,
        fileName: "exact500.mcaddon",
        mimeType: "application/zip",
        category: "MINECRAFT",
        sizeBytes: 500 * 1024 * 1024,
        localPath: "generated_files/exact500.mcaddon",
        checksumSha256: "abc123",
        validationStatus: "PASSED",
        createdAt: ts,
      })
  );

  // 501 MB -> REJECTED
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("generated_files")
      .doc("file_501mb")
      .set({
        userId: ALICE_UID,
        fileName: "toolarge501.mcaddon",
        mimeType: "application/zip",
        category: "MINECRAFT",
        sizeBytes: 501 * 1024 * 1024,
        localPath: "generated_files/toolarge501.mcaddon",
        checksumSha256: "def456",
        validationStatus: "FAILED",
        createdAt: ts,
      })
  );
});

test("Preferences validate ranges and reject future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("preferences")
      .doc("settings")
      .set({
        userId: ALICE_UID,
        aiModel: "gemini-4-hydrogen",
        temperature: 0.7,
        maxTokens: 8192,
        language: "auto",
        defaultEdition: "UNIVERSAL",
        defaultLoader: "FABRIC",
        retentionDays: 30,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("preferences")
      .doc("settings")
      .set({
        userId: ALICE_UID,
        aiModel: "gemini-4-hydrogen",
        temperature: 0.7,
        maxTokens: 8192,
        language: "auto",
        defaultEdition: "UNIVERSAL",
        defaultLoader: "FABRIC",
        retentionDays: 30,
        updatedAt: new Date(Date.now() + 120000),
      })
  );
});

test("Project rejects extra ghost field", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_1")
      .set({
        userId: ALICE_UID,
        name: "Bad Ghost",
        edition: "BEDROCK",
        loader: "BEDROCK_ADDON",
        mcVersion: "1.26.71",
        description: "Test",
        fileCount: 3,
        validationStatus: "PASSED",
        isAdmin: true,
        createdAt: ts,
        updatedAt: ts,
      })
  );
});
