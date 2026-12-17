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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function makeValidReceipt(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    receiptNumber: "001/KWT/XII/2026",
    payerName: "PT Maju Bersama",
    amount: 1500000,
    amountInWords: "Satu Juta Lima Ratus Ribu Rupiah",
    paymentFor: "Pembayaran Jasa Desain Grafis",
    city: "Jakarta",
    receiptDate: "17 Desember 2026",
    dateMillis: Date.now() - 2000,
    recipientName: "Budi Santoso",
    recipientRole: "Direktur",
    issuerHeader: "Studio Karya",
    issuerSubHeader: "Jl. Sudirman No. 10, Jakarta",
    themeStyle: "CLASSIC_GREEN",
    showStub: true,
    showMaterai: true,
    signatureData: "",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function makeValidSettings(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    issuerHeader: "Studio Karya",
    issuerSubHeader: "Jl. Sudirman No. 10, Jakarta",
    defaultCity: "Jakarta",
    defaultRecipientName: "Budi Santoso",
    defaultRecipientRole: "Direktur",
    numberPrefix: "KWT",
    nextSequence: 2,
    defaultThemeStyle: "CLASSIC_GREEN",
    defaultSignatureData: "",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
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

test("Unauthenticated user cannot read or write receipts or settings", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("receipts").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("receipts").doc("rec_1").set(makeValidReceipt(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("issuer").get()
  );
});

test("Owner can create, list, update, and delete valid receipts", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("receipts").doc("rec_1");

  await assertSucceeds(ref.set(makeValidReceipt(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("receipts").get());
  await assertSucceeds(ref.get());

  await assertSucceeds(
    ref.update({
      payerName: "PT Sejahtera Abadi",
      amount: 2500000,
      amountInWords: "Dua Juta Lima Ratus Ribu Rupiah",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(ref.delete());
});

test("Rejects invalid receipt payloads, ghost fields, @DocumentId 'id' field, and immutable field tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("receipts");

  // @DocumentId `id` key forbidden
  await assertFails(col.doc("rec_id_field").set(makeValidReceipt(ALICE_UID, { id: "rec_id_field" })));
  // Ghost field forbidden
  await assertFails(col.doc("rec_ghost").set(makeValidReceipt(ALICE_UID, { isAdmin: true })));
  // Invalid amount <= 0
  await assertFails(col.doc("rec_zero").set(makeValidReceipt(ALICE_UID, { amount: 0 })));
  // Invalid themeStyle enum
  await assertFails(col.doc("rec_theme").set(makeValidReceipt(ALICE_UID, { themeStyle: "NEON_PINK" })));
  // Future timestamp rejected
  await assertFails(col.doc("rec_future").set(makeValidReceipt(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })));

  // Create valid doc then attempt createdAt mutation on update
  await assertSucceeds(col.doc("rec_imm").set(makeValidReceipt(ALICE_UID)));
  await assertFails(
    col.doc("rec_imm").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Cross-user isolation prevents Bob from reading or writing Alice's receipts or settings", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).collection("receipts").doc("rec_a").set(makeValidReceipt(ALICE_UID));
    await ctx.firestore().collection("users").doc(ALICE_UID).collection("settings").doc("issuer").set(makeValidSettings(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("receipts").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("receipts").doc("rec_a").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("receipts").doc("rec_a").update({ payerName: "Hijack" }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("receipts").doc("rec_a").delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("issuer").get());
});

test("Owner can create and update issuer settings only at 'issuer' document ID", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const issuerRef = aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("issuer");

  await assertSucceeds(issuerRef.set(makeValidSettings(ALICE_UID)));
  await assertSucceeds(
    issuerRef.update({
      nextSequence: 3,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Wrong doc ID rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("other").set(makeValidSettings(ALICE_UID))
  );
});
