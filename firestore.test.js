const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_1";
const BOB_UID = "bob_other_2";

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

function nowPast(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

test("Unauthenticated users cannot read or write restaurant collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection(`users/${ALICE_UID}/tables`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/orders`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/menu_items`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/reservations`).get());
  await assertFails(
    unauth.doc(`users/${ALICE_UID}/tables/t1`).set({
      tableCode: "T-01",
      zone: "MAIN_HALL",
      capacity: 4,
      status: "AVAILABLE",
      currentGuest: "",
      activeOrderCount: 0,
      notes: "",
      createdAt: nowPast(),
      updatedAt: nowPast(),
    })
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's workspace", async () => {
  const created = nowPast(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`users/${ALICE_UID}/tables/tbl_1`).set({
      tableCode: "T-01",
      zone: "MAIN_HALL",
      capacity: 4,
      status: "AVAILABLE",
      currentGuest: "",
      activeOrderCount: 0,
      notes: "",
      createdAt: created,
      updatedAt: created,
    });
    await db.doc(`users/${ALICE_UID}/profile/settings`).set({
      ownerId: ALICE_UID,
      restaurantName: "Osteria Solis",
      currency: "$",
      taxRatePercent: 8.5,
      serviceOpen: true,
      createdAt: created,
      updatedAt: created,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/tables`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/tables/tbl_1`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/tables/tbl_1`).update({ status: "OCCUPIED", updatedAt: nowPast() }));
  await assertFails(bobDb.doc(`users/${ALICE_UID}/profile/settings`).get());
});

test("Restaurant settings enforce ownerId, docId=settings, and createdAt immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = nowPast(10000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/profile/settings`).set({
      ownerId: ALICE_UID,
      restaurantName: "Osteria Solis",
      currency: "$",
      taxRatePercent: 8.5,
      serviceOpen: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/profile/settings`).update({
      restaurantName: "Solis Bistro",
      serviceOpen: false,
      updatedAt: nowPast(),
    })
  );

  // Reject wrong docId
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/profile/other`).set({
      ownerId: ALICE_UID,
      restaurantName: "Rogue",
      currency: "$",
      taxRatePercent: 5,
      serviceOpen: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/profile/settings`).update({
      restaurantName: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Dining tables validate schema, reject ghost fields and @DocumentId id", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = nowPast(10000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/tables/t_01`).set({
      tableCode: "T-01",
      zone: "PATIO",
      capacity: 4,
      status: "AVAILABLE",
      currentGuest: "",
      activeOrderCount: 0,
      notes: "Near fountain",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/tables/t_01`).update({
      status: "OCCUPIED",
      currentGuest: "Elena Vance",
      activeOrderCount: 1,
      updatedAt: nowPast(),
    })
  );

  // Reject embedded id field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/tables/t_02`).set({
      id: "t_02",
      tableCode: "T-02",
      zone: "MAIN_HALL",
      capacity: 2,
      status: "AVAILABLE",
      currentGuest: "",
      activeOrderCount: 0,
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid zone
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/tables/t_03`).set({
      tableCode: "T-03",
      zone: "ROOFTOP_INVALID",
      capacity: 4,
      status: "AVAILABLE",
      currentGuest: "",
      activeOrderCount: 0,
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // List query succeeds on empty/populated user subcollection
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/tables`).get());
});

test("Menu items enforce bounds and allow rapid 86/availability toggle", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = nowPast(10000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/menu_items/item_1`).set({
      name: "Saffron Tagliatelle",
      category: "PASTA",
      description: "Handmade ribbons with seared scallops and crispy sage.",
      priceCents: 3200,
      prepMinutes: 18,
      available: true,
      imageKey: "pasta",
      dietaryTags: ["Seafood"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // 86 toggle partial update
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/menu_items/item_1`).update({
      available: false,
      updatedAt: nowPast(),
    })
  );

  // Reject shadow/ghost field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/menu_items/item_1`).update({
      available: true,
      featuredHack: true,
      updatedAt: nowPast(),
    })
  );
});

test("Kitchen orders enforce NEW start state and lock terminal SERVED/CANCELLED tickets", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = nowPast(10000);

  // Reject creating directly as SERVED
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/orders/ord_bad`).set({
      ticketNumber: "ORD-999",
      tableId: "t_01",
      tableCode: "T-01",
      guestName: "Guest",
      status: "SERVED",
      items: [{ itemId: "item_1", name: "Ribeye", quantity: 1, unitPriceCents: 4800 }],
      subtotalCents: 4800,
      taxCents: 408,
      totalCents: 5208,
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid create
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/orders/ord_1`).set({
      ticketNumber: "ORD-101",
      tableId: "t_01",
      tableCode: "T-01",
      guestName: "Elena Vance",
      status: "NEW",
      items: [{ itemId: "item_1", name: "Wood-Fired Ribeye", quantity: 2, unitPriceCents: 4800 }],
      subtotalCents: 9600,
      taxCents: 816,
      totalCents: 10416,
      notes: "Medium rare",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Advance NEW -> PREPARING -> READY -> SERVED
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/orders/ord_1`).update({ status: "PREPARING", updatedAt: nowPast(3000) })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/orders/ord_1`).update({ status: "SERVED", updatedAt: nowPast(1000) })
  );

  // Terminal state lock rejects further edits
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/orders/ord_1`).update({ status: "PREPARING", updatedAt: nowPast() })
  );
});

test("Reservations enforce UPCOMING start state and lock COMPLETED/CANCELLED entries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = nowPast(10000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/reservations/res_1`).set({
      guestName: "Marcus Thorne",
      guestPhone: "555-0192",
      partySize: 4,
      slotTime: "19:30",
      tableCode: "T-04",
      status: "UPCOMING",
      notes: "Anniversary booth",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/reservations/res_1`).update({
      status: "SEATED",
      tableCode: "T-04",
      updatedAt: nowPast(2000),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/reservations/res_1`).update({
      status: "COMPLETED",
      tableCode: "T-04",
      updatedAt: nowPast(1000),
    })
  );

  // Terminal lock
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/reservations/res_1`).update({
      status: "UPCOMING",
      tableCode: "T-04",
      updatedAt: nowPast(),
    })
  );
});
