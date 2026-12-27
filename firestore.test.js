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

test("Unauthenticated users are denied access across all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("vehicles").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("fuel_ups").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("trips").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Sneaky",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create, read, list, update, and delete vehicles; cross-user blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const vRef = aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("v_1");

  await assertSucceeds(
    vRef.set({
      userId: ALICE_UID,
      name: "Duke 390",
      category: "TWO_WHEELER",
      make: "KTM",
      model: "390",
      year: 2024,
      vin: "MD2JP123456789012",
      fuelType: "XP95",
      engineDisplacementL: 0.399,
      tankCapacityL: 15.0,
      volumetricEfficiencyPct: 88,
      fuelTrimFactor: 1.0,
      redlineRpm: 10500,
      shiftLightRpm: 9000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(vRef.get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").get());
  await assertSucceeds(vRef.update({ name: "KTM Duke 390", updatedAt: new Date(Date.now() - 1000) }));

  // Immutable field & extra ghost field rejected
  await assertFails(vRef.update({ createdAt: new Date(Date.now() - 500), updatedAt: new Date(Date.now() - 500) }));
  await assertFails(vRef.update({ isAdmin: true, updatedAt: new Date(Date.now() - 500) }));
  // Future timestamp rejected
  await assertFails(vRef.update({ name: "Future", updatedAt: new Date(Date.now() + 60000) }));
  // Extra @DocumentId field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("v_bad").set({
      id: "v_bad",
      userId: ALICE_UID,
      name: "Bad",
      category: "CAR",
      make: "",
      model: "",
      vin: "",
      fuelType: "E20",
      engineDisplacementL: 1.5,
      tankCapacityL: 45.0,
      volumetricEfficiencyPct: 85,
      fuelTrimFactor: 1.0,
      redlineRpm: 6500,
      shiftLightRpm: 5800,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("v_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("vehicles").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("v_1").delete());

  await assertSucceeds(vRef.delete());
});

test("Owner can manage fuel_ups and trips matching Kotlin payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const fRef = aliceDb.collection("users").doc(ALICE_UID).collection("fuel_ups").doc("f_1");

  await assertSucceeds(
    fRef.set({
      userId: ALICE_UID,
      vehicleKey: "v_1",
      vehicleName: "Duke 390",
      fuelType: "XP95",
      liters: 10.5,
      pricePerLiter: 108.5,
      totalCost: 1139.25,
      odometerKm: 4200.0,
      fullTank: true,
      recordedAtMs: Date.now() - 5000,
      stationNote: "IndianOil NH48",
      createdAt: created,
      updatedAt: created,
    })
  );

  const tRef = aliceDb.collection("users").doc(ALICE_UID).collection("trips").doc("t_1");
  await assertSucceeds(
    tRef.set({
      userId: ALICE_UID,
      vehicleKey: "v_1",
      vehicleName: "Duke 390",
      title: "Morning Ride",
      startTimeMs: Date.now() - 3600000,
      endTimeMs: Date.now() - 1800000,
      distanceKm: 28.4,
      fuelUsedLiters: 0.95,
      avgLPer100km: 3.34,
      maxSpeedKmh: 92,
      maxRpm: 7800,
      fuelType: "XP95",
      estimatedCost: 103.08,
      simulation: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("fuel_ups").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("trips").get());
});
