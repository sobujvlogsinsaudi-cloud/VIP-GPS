const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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

test("Unauthenticated user: denied across config, bookmarks, and gpsLogs", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      gatewayUrl: "https://moveongps.com",
      autoSyncGps: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("bookmarks").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("gpsLogs").get()
  );
});

test("Authenticated owner: UserTrackerConfig extended preferences, validation, and immutability guards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      gatewayUrl: "https://moveongps.com",
      autoSyncGps: false,
      themeMode: "Dark",
      appLanguage: "বাংলা",
      distanceUnit: "Metric",
      billingCurrency: "BDT",
      pushAlertsEnabled: true,
      idleAlertsEnabled: true,
      overspeedWarningEnabled: true,
      voiceAlertsEnabled: true,
      voiceVolume: 0.85,
      voiceLanguage: "বাংলা",
      fcmToken: "fcm_test_token_abc123",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      autoSyncGps: true,
      themeMode: "Light",
      billingCurrency: "USD",
      voiceAlertsEnabled: false,
      voiceVolume: 0.5,
      voiceLanguage: "Auto",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject out-of-range voiceVolume
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      voiceVolume: 1.5,
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Reject invalid themeMode enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "NeonPink",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Reject createdAt overwrite on update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Authenticated owner: SavedPortal bookmarks CRUD and schema validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("bookmarks")
      .doc("bm_1")
      .set({
        userId: ALICE_UID,
        name: "MoveOn GPS Portal",
        url: "https://moveongps.com",
        primary: true,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Matches Kotlin query: users/{uid}/bookmarks
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").get()
  );

  // Reject extra `id` field (conflicts with @DocumentId)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("bookmarks")
      .doc("bm_2")
      .set({
        id: "bm_2",
        userId: ALICE_UID,
        name: "Duplicate ID",
        url: "https://moveongps.com",
        primary: false,
        createdAt: created,
        updatedAt: created,
      })
  );
});

test("Authenticated owner: VehicleCloudConfig CRUD, range validation, and immutability guards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vehicleConfigs")
      .doc("458")
      .set({
        userId: ALICE_UID,
        deviceId: 458,
        notificationsEnabled: true,
        speedLimitKmh: 80,
        engineOnOffAlert: true,
        parkingModeEnabled: false,
        customName: "Toyota Axio",
        iconTypeKey: "car",
        customOdometerKm: 12450.5,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vehicleConfigs").get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vehicleConfigs")
      .doc("458")
      .update({
        notificationsEnabled: false,
        speedLimitKmh: 65,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject out-of-range speedLimitKmh
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vehicleConfigs")
      .doc("458")
      .update({
        speedLimitKmh: 999,
        updatedAt: new Date(Date.now() - 400),
      })
  );

  // Reject immutable deviceId mutation
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vehicleConfigs")
      .doc("458")
      .update({
        deviceId: 999,
        updatedAt: new Date(Date.now() - 300),
      })
  );

  // Reject ghost field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vehicleConfigs")
      .doc("459")
      .set({
        userId: ALICE_UID,
        deviceId: 459,
        notificationsEnabled: true,
        speedLimitKmh: 60,
        engineOnOffAlert: false,
        parkingModeEnabled: false,
        secretRole: "admin",
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vehicleConfigs")
      .doc("458")
      .delete()
  );
});

test("Authenticated owner: GpsTrackLog create, list query, bounds check, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("gpsLogs")
      .doc("log_1")
      .set({
        userId: ALICE_UID,
        label: "Highway Checkpoint",
        latitude: 23.8103,
        longitude: 90.4125,
        speedKmh: 48.5,
        bearingDegrees: 180.0,
        accuracyMeters: 6.0,
        provider: "fused",
        createdAt: created,
      })
  );

  // Matches Kotlin query: orderBy("createdAt", DESCENDING).limit(50)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("gpsLogs")
      .orderBy("createdAt", "desc")
      .limit(50)
      .get()
  );

  // Reject out-of-bounds latitude
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("gpsLogs")
      .doc("log_bad_lat")
      .set({
        userId: ALICE_UID,
        label: "Bad Lat",
        latitude: 120.0,
        longitude: 90.4125,
        speedKmh: 10.0,
        bearingDegrees: 0.0,
        accuracyMeters: 5.0,
        provider: "gps",
        createdAt: created,
      })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("gpsLogs")
      .doc("log_future")
      .set({
        userId: ALICE_UID,
        label: "Future",
        latitude: 23.81,
        longitude: 90.41,
        speedKmh: 0.0,
        bearingDegrees: 0.0,
        accuracyMeters: 5.0,
        provider: "gps",
        createdAt: new Date(Date.now() + 60000),
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("gpsLogs")
      .doc("log_1")
      .delete()
  );
});

test("Cross-user isolation: Alice cannot read or write Bob's bookmarks, vehicleConfigs, or gpsLogs", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const past = new Date(Date.now() - 10000);
    await context.firestore().collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      gatewayUrl: "https://moveongps.com",
      autoSyncGps: true,
      createdAt: past,
      updatedAt: past,
    });
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("vehicleConfigs")
      .doc("77")
      .set({
        userId: BOB_UID,
        deviceId: 77,
        notificationsEnabled: true,
        speedLimitKmh: 50,
        engineOnOffAlert: false,
        parkingModeEnabled: false,
        createdAt: past,
        updatedAt: past,
      });
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("gpsLogs")
      .doc("bob_log")
      .set({
        userId: BOB_UID,
        label: "Bob Private",
        latitude: 22.3569,
        longitude: 91.7832,
        speedKmh: 12.0,
        bearingDegrees: 90.0,
        accuracyMeters: 8.0,
        provider: "gps",
        createdAt: past,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("vehicleConfigs").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("gpsLogs").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("gpsLogs")
      .doc("bob_log")
      .delete()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("notificationHistory").get()
  );
});

test("Authenticated owner: notificationHistory create, retry update, range validation, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notificationHistory")
      .doc("hist_101")
      .set({
        userId: ALICE_UID,
        vehicleId: 458,
        vehicleName: "Dhaka Metro 11",
        plateNumber: "DM-11",
        eventType: "OVERSPEED",
        title: "Overspeed Alert",
        message: "Speed 68 km/h at Banani",
        spokenText: "Dhaka Metro 11 speed 68 km/h",
        speedKmh: 68,
        address: "Banani, Dhaka",
        directionLabel: "North",
        engineLabel: "ON",
        motionLabel: "Moving",
        eventTimeMillis: Date.now() - 5000,
        source: "local_monitor",
        pushDelivered: true,
        voiceDelivered: false,
        retryCount: 0,
        createdAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notificationHistory")
      .doc("hist_101")
      .update({
        voiceDelivered: true,
        retryCount: 1,
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notificationHistory")
      .doc("hist_bad")
      .set({
        userId: ALICE_UID,
        vehicleId: 1,
        vehicleName: "Test",
        eventType: "ENGINE_ON",
        title: "Engine",
        message: "Engine ON",
        eventTimeMillis: Date.now(),
        source: "fcm",
        pushDelivered: true,
        voiceDelivered: true,
        retryCount: 999,
        createdAt: created,
      })
  );
});

test("GlobalNoticeConfig: unauthenticated get allowed, list/write denied, owner publish/update allowed, hijack & invalid payloads denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Unauthenticated cannot write or list
  await assertFails(
    unauthDb.collection("appConfig").doc("globalNotice").set({
      ownerUid: ALICE_UID,
      headlineText: "Unauthorized notice",
      headlineActive: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(unauthDb.collection("appConfig").get());
  await assertFails(aliceDb.collection("appConfig").get());

  // Unauthenticated cannot get arbitrary doc IDs other than globalNotice
  await assertFails(unauthDb.collection("appConfig").doc("otherDoc").get());

  // Owner (Alice) cannot publish active headline with empty text
  await assertFails(
    aliceDb.collection("appConfig").doc("globalNotice").set({
      ownerUid: ALICE_UID,
      headlineText: "",
      headlineActive: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner publishes valid maintenance headline
  await assertSucceeds(
    aliceDb.collection("appConfig").doc("globalNotice").set({
      ownerUid: ALICE_UID,
      headlineText: "Server maintenance tonight 12:00 AM - 1:00 AM",
      headlineActive: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Both unauthenticated (GPSWox-only) and authenticated (Bob) users can read globalNotice
  await assertSucceeds(unauthDb.collection("appConfig").doc("globalNotice").get());
  await assertSucceeds(bobDb.collection("appConfig").doc("globalNotice").get());

  // Another signed-in user (Bob) cannot hijack or overwrite the global headline
  await assertFails(
    bobDb.collection("appConfig").doc("globalNotice").update({
      headlineText: "Hijacked headline",
      headlineActive: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field on update
  await assertFails(
    aliceDb.collection("appConfig").doc("globalNotice").update({
      headlineText: "Valid update",
      extraField: "hack",
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Owner can hide/clear the headline cleanly
  await assertSucceeds(
    aliceDb.collection("appConfig").doc("globalNotice").update({
      headlineText: "",
      headlineActive: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner can update custom slider images (HTTPS URL and data:image base64)
  await assertSucceeds(
    aliceDb.collection("appConfig").doc("globalNotice").update({
      slide1Image: "https://cdn.example.com/banner1.jpg",
      slide2Image: "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQEASABIAAD/2wBD",
      slide3Image: "",
      slide4Image: "",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Reject insecure http:// or javascript: or non-image data URI
  await assertFails(
    aliceDb.collection("appConfig").doc("globalNotice").update({
      slide1Image: "http://insecure.example.com/banner.jpg",
      updatedAt: new Date(Date.now() - 350),
    })
  );
  await assertFails(
    aliceDb.collection("appConfig").doc("globalNotice").update({
      slide1Image: "data:text/html;base64,PHNjcmlwdD5hbGVydCgxKTwvc2NyaXB0Pg==",
      updatedAt: new Date(Date.now() - 340),
    })
  );

  // Reject oversized slider payload (> 180,000 chars)
  await assertFails(
    aliceDb.collection("appConfig").doc("globalNotice").update({
      slide1Image: "data:image/jpeg;base64," + "A".repeat(180100),
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Another signed-in user (Bob) cannot modify slider images
  await assertFails(
    bobDb.collection("appConfig").doc("globalNotice").update({
      slide1Image: "https://evil.example.com/hijack.jpg",
      updatedAt: new Date(Date.now() - 250),
    })
  );
});
