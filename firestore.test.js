const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_1";
const BOB_UID = "bob_user_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

test("Unauthenticated user: denied across all user subcollections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("accounts").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("categories").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("budgets").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("recurring").get());

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_1").set({
      userId: ALICE_UID,
      name: "Cash",
      group: "CASH",
      balancePaise: 50000,
      iconKey: "wallet",
      colorHex: 0xFF059669,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Cross-user isolation: Alice cannot read, list, create, update, or delete Bob's records", async () => {
  const ts = pastDate(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).collection("accounts").doc("bob_cash").set({
      userId: BOB_UID,
      name: "Bob Cash",
      group: "CASH",
      balancePaise: 100000,
      iconKey: "wallet",
      colorHex: 0xFF059669,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("accounts").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("accounts").doc("bob_cash").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("accounts").doc("bob_cash").update({
      balancePaise: 0,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("accounts").doc("bob_cash").delete());
});

test("Owner: empty subcollection list queries succeed without undefined property errors", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("accounts").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("categories").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("budgets").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("recurring").get());
});

test("Owner: Kotlin-mirrored UserMeta, Account, Category, Budget & Recurring lifecycle succeeds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);
  const updated = pastDate(1000);

  // 1. User meta doc
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      seeded: true,
      currencyCode: "INR",
      displayName: "Alice",
      createdAt: created,
      updatedAt: created,
    })
  );

  // 2. Accounts (Cash + Bank)
  const cashRef = aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_cash");
  const bankRef = aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_bank");
  await assertSucceeds(
    cashRef.set({
      userId: ALICE_UID,
      name: "Cash Wallet",
      group: "CASH",
      balancePaise: 500000,
      iconKey: "wallet",
      colorHex: 0xFF059669,
      note: "Pocket cash",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    bankRef.set({
      userId: ALICE_UID,
      name: "HDFC Bank",
      group: "BANK",
      balancePaise: 2500000,
      iconKey: "bank",
      colorHex: 0xFF2563EB,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Balance partial update action
  await assertSucceeds(
    cashRef.update({
      balancePaise: 450000,
      updatedAt: updated,
    })
  );

  // 3. Category create & edit (with subcategories)
  const catRef = aliceDb.collection("users").doc(ALICE_UID).collection("categories").doc("cat_food");
  await assertSucceeds(
    catRef.set({
      userId: ALICE_UID,
      name: "Food & Dining",
      type: "EXPENSE",
      iconKey: "food",
      colorHex: 0xFFEA580C,
      sortOrder: 1,
      subcategories: ["Breakfast", "Lunch", "Dinner"],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    catRef.update({
      name: "Dining Out",
      subcategories: ["Breakfast", "Lunch", "Dinner", "Tea & Snacks"],
      updatedAt: updated,
    })
  );

  // 4. Monthly Budget create & edit
  const budgetRef = aliceDb.collection("users").doc(ALICE_UID).collection("budgets").doc("bgt_food");
  await assertSucceeds(
    budgetRef.set({
      userId: ALICE_UID,
      monthKey: "ALL",
      categoryId: "cat_food",
      categoryName: "Food & Dining",
      limitPaise: 1000000,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    budgetRef.update({
      limitPaise: 1200000,
      updatedAt: updated,
    })
  );

  // 5. Recurring Rule create & advance schedule
  const recRef = aliceDb.collection("users").doc(ALICE_UID).collection("recurring").doc("rec_rent");
  await assertSucceeds(
    recRef.set({
      userId: ALICE_UID,
      title: "House Rent",
      type: "EXPENSE",
      amountPaise: 1500000,
      accountId: "acc_bank",
      categoryId: "cat_rent",
      categoryName: "Rent & EMI",
      note: "Monthly rent",
      frequency: "MONTHLY",
      nextDueMillis: Date.now() + 86400000,
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    recRef.update({
      active: false,
      updatedAt: updated,
    })
  );
});

test("Owner: Double-entry Expense, Income, and Transfer transactions + bookmark toggle succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);
  const updated = pastDate(1000);

  const cashRef = aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_cash");
  const bankRef = aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_bank");
  await assertSucceeds(
    cashRef.set({
      userId: ALICE_UID,
      name: "Cash",
      group: "CASH",
      balancePaise: 100000,
      iconKey: "wallet",
      colorHex: 0xFF059669,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    bankRef.set({
      userId: ALICE_UID,
      name: "Bank",
      group: "BANK",
      balancePaise: 500000,
      iconKey: "bank",
      colorHex: 0xFF2563EB,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Expense transaction
  const expRef = aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_exp_1");
  await assertSucceeds(
    expRef.set({
      userId: ALICE_UID,
      type: "EXPENSE",
      amountPaise: 25000,
      accountId: "acc_cash",
      categoryId: "cat_food",
      categoryName: "Food",
      note: "Lunch thali",
      occurredAtMillis: Date.now(),
      repeatFrequency: "NONE",
      bookmarked: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Transfer transaction between distinct existing accounts
  const trfRef = aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_trf_1");
  await assertSucceeds(
    trfRef.set({
      userId: ALICE_UID,
      type: "TRANSFER",
      amountPaise: 50000,
      accountId: "acc_bank",
      toAccountId: "acc_cash",
      categoryId: "",
      categoryName: "Transfer",
      note: "ATM withdrawal",
      occurredAtMillis: Date.now(),
      repeatFrequency: "NONE",
      bookmarked: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bookmark toggle action
  await assertSucceeds(
    expRef.update({
      bookmarked: true,
      bookmarkTitle: "Daily Lunch",
      updatedAt: updated,
    })
  );

  // Edit transaction switching TRANSFER back to EXPENSE with null toAccountId
  await assertSucceeds(
    trfRef.update({
      type: "EXPENSE",
      amountPaise: 45000,
      accountId: "acc_bank",
      toAccountId: null,
      categoryId: "cat_food",
      categoryName: "Food",
      note: "Corrected",
      occurredAtMillis: Date.now(),
      receiptUri: null,
      repeatFrequency: "NONE",
      bookmarked: false,
      bookmarkTitle: null,
      updatedAt: updated,
    })
  );
});

test("Security bounds: reject ghost keys, immutable field tampering, future timestamps, and invalid transfers", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);
  const futureTs = new Date(Date.now() + 60000);

  const cashRef = aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_cash");
  await assertSucceeds(
    cashRef.set({
      userId: ALICE_UID,
      name: "Cash",
      group: "CASH",
      balancePaise: 100000,
      iconKey: "wallet",
      colorHex: 0xFF059669,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject ghost key `id` (@DocumentId must not be written into document body)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_ghost").set({
      id: "acc_ghost",
      userId: ALICE_UID,
      name: "Ghost",
      group: "CASH",
      balancePaise: 0,
      iconKey: "wallet",
      colorHex: 0xFF059669,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp tampering
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_future").set({
      userId: ALICE_UID,
      name: "Future",
      group: "CASH",
      balancePaise: 0,
      iconKey: "wallet",
      colorHex: 0xFF059669,
      createdAt: futureTs,
      updatedAt: futureTs,
    })
  );

  // Reject immutable createdAt mutation on update
  await assertFails(
    cashRef.update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Reject self-transfer (same from & to account)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_bad_self").set({
      userId: ALICE_UID,
      type: "TRANSFER",
      amountPaise: 1000,
      accountId: "acc_cash",
      toAccountId: "acc_cash",
      categoryId: "",
      categoryName: "Transfer",
      note: "",
      occurredAtMillis: Date.now(),
      repeatFrequency: "NONE",
      bookmarked: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject transaction referencing non-existent account (orphan guard)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_orphan").set({
      userId: ALICE_UID,
      type: "EXPENSE",
      amountPaise: 1000,
      accountId: "non_existent_acc",
      categoryId: "cat_food",
      categoryName: "Food",
      note: "",
      occurredAtMillis: Date.now(),
      repeatFrequency: "NONE",
      bookmarked: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject zero or negative transaction amount
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_zero").set({
      userId: ALICE_UID,
      type: "EXPENSE",
      amountPaise: 0,
      accountId: "acc_cash",
      categoryId: "cat_food",
      categoryName: "Food",
      note: "",
      occurredAtMillis: Date.now(),
      repeatFrequency: "NONE",
      bookmarked: false,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Owner: SAVINGS, INVESTMENTS, LOAN, and OTHER account groups succeed; invalid group fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(5000);

  for (const [id, name, group, balance] of [
    ["acc_sbi", "SBI Savings", "SAVINGS", 1500000],
    ["acc_sip", "Nifty 50 SIP", "INVESTMENTS", 4500000],
    ["acc_home_loan", "Home Loan", "LOAN", -25000000],
    ["acc_other", "Emergency Stash", "OTHER", 200000],
  ]) {
    await assertSucceeds(
      aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc(id).set({
        userId: ALICE_UID,
        name,
        group,
        balancePaise: balance,
        iconKey: "savings",
        colorHex: 0xFF0F766E,
        createdAt: created,
        updatedAt: created,
      })
    );
  }

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_invalid_group").set({
      userId: ALICE_UID,
      name: "Bad Group",
      group: "CRYPTO_UNKNOWN",
      balancePaise: 100,
      iconKey: "wallet",
      colorHex: 0xFF0F766E,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Show/Hide toggle and Modify Orders sortOrder updates succeed
  const sbiRef = aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_sbi");
  await assertSucceeds(
    sbiRef.update({
      hidden: true,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    sbiRef.update({
      sortOrder: 3,
      updatedAt: pastDate(500),
    })
  );
  // Negative sortOrder rejected
  await assertFails(
    sbiRef.update({
      sortOrder: -1,
      updatedAt: pastDate(200),
    })
  );
});

test("E2EE Vault: enforces owner-only access, AES-256-GCM schema, and rejects tampering", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(8000);
  const updated = pastDate(1000);
  const validChecksum = "a".repeat(64);

  const validVaultPayload = {
    userId: ALICE_UID,
    version: 1,
    algorithm: "AES-256-GCM",
    keyMode: "PASSPHRASE",
    kdfIterations: 210000,
    saltB64: "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
    ivB64: "MDEyMzQ1Njc4OWFi",
    ciphertextB64: "ZW5jcnlwdGVkX2NpcGhlcnRleHRfZGF0YQ==",
    chunkIndex: 0,
    chunkCount: 1,
    checksumSha256: validChecksum,
    createdAt: created,
    updatedAt: created,
  };

  // Unauthenticated access denied
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("e2ee_vault").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("e2ee_vault").doc("chunk_0").set(validVaultPayload)
  );

  // Owner empty list succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("e2ee_vault").get());

  // Owner create succeeds
  const vaultRef = aliceDb.collection("users").doc(ALICE_UID).collection("e2ee_vault").doc("chunk_0");
  await assertSucceeds(vaultRef.set(validVaultPayload));

  // Cross-user read/write/delete denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("e2ee_vault").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("e2ee_vault").doc("chunk_0").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("e2ee_vault").doc("chunk_0").update({
      ciphertextB64: "tampered",
      updatedAt: updated,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("e2ee_vault").doc("chunk_0").delete());

  // Owner update preserving createdAt succeeds
  await assertSucceeds(
    vaultRef.update({
      keyMode: "AUTO_ACCOUNT",
      ciphertextB64: "dXBkYXRlZF9jaXBoZXJ0ZXh0X2RhdGE=",
      updatedAt: updated,
    })
  );

  // Reject weak/invalid algorithm or low KDF iterations or future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("e2ee_vault").doc("chunk_bad_alg").set({
      ...validVaultPayload,
      algorithm: "NONE",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("e2ee_vault").doc("chunk_bad_kdf").set({
      ...validVaultPayload,
      kdfIterations: 1000,
    })
  );
  await assertFails(
    vaultRef.update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Owner delete succeeds
  await assertSucceeds(vaultRef.delete());
});

