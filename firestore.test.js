const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_cmd_1";
const BOB_UID = "bob_op_2";
const CHARLIE_UID = "charlie_outsider_3";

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

test("Unauthenticated users are blocked from all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("operations").get());
  await assertFails(unauthDb.collection("operation_invites").doc("CRT101").get());
});

test("Operator profile: owner create, partial update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      callsign: "Alpha-1",
      displayName: "Commander Alice",
      role: "COMMANDER",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Custom role title, customRoles, and custom 10-codes / alerts allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      callsign: "Alpha-Lead",
      role: "Entry Breacher",
      customRoles: ["Commander", "Entry Breacher", "Shield"],
      statusCodes: { PATROLLING: "10-23", ALERT: "10-33" },
      statusLabels: { PATROLLING: "Yard Sweep", ALERT: "Code Red" },
      quickRadioCodes: [{ code: "10-97", label: "Arrived on scene", type: "STATUS_UPDATE" }],
      alertBannerTitle: "LOCKDOWN — HOLD ALL GATES",
      alertBroadcastBody: "ALL UNITS: Lockdown initiated.",
      alertStandDownBody: "ALL UNITS: Lockdown lifted.",
      alertPresets: [{ code: "LOCK", title: "Facility Lockdown", message: "Secure all cell blocks." }],
      activeOperationId: "op_1",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Unknown status key in statusCodes rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      statusCodes: { UNKNOWN_STATUS: "10-99" },
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Too-short role rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "X",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read/write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      callsign: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Future timestamp rejected
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      callsign: "Bravo-2",
      displayName: "Operator Bob",
      role: "Shield Operator",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: past,
    })
  );
});

test("Operations & invites: creation, invite get-only, self-join, and outsider denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("operations").doc("op_1").set({
      name: "West Perimeter Patrol",
      joinCode: "CRT482",
      commanderUid: ALICE_UID,
      memberUids: [ALICE_UID],
      squadNames: ["Alpha Squad", "Bravo Squad"],
      roleNames: ["Commander", "Entry Breacher", "Shield"],
      activeAlert: false,
      centerLat: 37.7749,
      centerLng: -122.4194,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Commander updates operation roleNames and 10-codes / alert presets
  await assertSucceeds(
    aliceDb.collection("operations").doc("op_1").update({
      roleNames: ["Commander", "Entry Breacher", "Perimeter Lead"],
      statusCodes: { PATROLLING: "10-8", RESPONDING: "10-39", HOLDING: "10-6", ALERT: "10-33", OFF_DUTY: "10-7" },
      statusLabels: { PATROLLING: "Patrolling", RESPONDING: "Code 3", HOLDING: "Holding", ALERT: "Assist", OFF_DUTY: "Standby" },
      quickRadioCodes: [{ code: "10-4", label: "Copy", type: "TEXT" }],
      alertBannerTitle: "CUSTOM ALERT BANNER",
      alertBroadcastBody: "Emergency deployed",
      alertStandDownBody: "Emergency cleared",
      alertPresets: [{ code: "10-33", title: "Officer Assist", message: "Respond immediately." }],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("operation_invites").doc("CRT482").set({
      joinCode: "CRT482",
      operationId: "op_1",
      operationName: "West Perimeter Patrol",
      commanderUid: ALICE_UID,
      createdAt: past,
    })
  );

  // Invite list query must fail (no scraping)
  await assertFails(bobDb.collection("operation_invites").get());
  // Invite get by exact code succeeds
  await assertSucceeds(bobDb.collection("operation_invites").doc("CRT482").get());

  // Unfiltered operations query fails
  await assertFails(bobDb.collection("operations").get());

  // Bob self-joins op_1
  await assertSucceeds(
    bobDb.collection("operations").doc("op_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Joined member Bob can activate a custom alert preset by default (canTriggerAlerts defaults true)
  await assertSucceeds(
    bobDb.collection("operations").doc("op_1").update({
      activeAlert: true,
      activeAlertLabel: "10-33 · Officer Assist",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Non-commander Bob cannot rewrite shared quickRadioCodes or memberPermissions without rights
  await assertFails(
    bobDb.collection("operations").doc("op_1").update({
      quickRadioCodes: [{ code: "10-99", label: "Override", type: "TEXT" }],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("operations").doc("op_1").update({
      memberPermissions: {
        [BOB_UID]: { canManageZones: true, canTriggerAlerts: true, canSendComms: true, canEditCodes: true, canManageTeams: true },
      },
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Commander Alice restricts Bob's alerts and grants Bob delegated code-edit + team-management rights
  await assertSucceeds(
    aliceDb.collection("operations").doc("op_1").update({
      memberPermissions: {
        [BOB_UID]: {
          canManageZones: false,
          canTriggerAlerts: false,
          canSendComms: false,
          canEditCodes: true,
          canManageTeams: true,
        },
      },
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Now Bob cannot toggle emergency alerts, but CAN update squads & shared quickRadioCodes
  await assertFails(
    bobDb.collection("operations").doc("op_1").update({
      activeAlert: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("operations").doc("op_1").update({
      squadNames: ["Alpha Squad", "Bravo Squad", "Charlie Squad"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("operations").doc("op_1").update({
      quickRadioCodes: [{ code: "10-20", label: "Report Position", type: "TEXT" }],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob can query operations where he is a member
  await assertSucceeds(
    bobDb.collection("operations").where("memberUids", "array-contains", BOB_UID).get()
  );

  // Outsider Charlie cannot read existing op_1 or spoof commanderUid
  await assertFails(charlieDb.collection("operations").doc("op_1").get());
  // Reading a non-existent/deleted operation ID resolves cleanly without permission crash
  await assertSucceeds(bobDb.collection("operations").doc("op_missing_123").get());
  await assertFails(
    charlieDb.collection("operations").doc("op_1").update({
      commanderUid: CHARLIE_UID,
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Commander removes Bob from operation and clears Bob's permission entry
  await assertSucceeds(
    aliceDb.collection("operations").doc("op_1").update({
      memberUids: [ALICE_UID],
      memberPermissions: {},
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("operations").doc("op_1").get());
});

test("Units, patrol zones, and comms: member workflows, query alignment, and ghost field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("operations").doc("op_1").set({
      name: "Sector 4 Ops",
      joinCode: "CRT999",
      commanderUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      squadNames: ["Alpha Squad", "Bravo Squad"],
      activeAlert: false,
      centerLat: 37.7749,
      centerLng: -122.4194,
      createdAt: past,
      updatedAt: past,
    });
  });

  // Bob publishes his own unit telemetry with custom role title
  await assertSucceeds(
    bobDb.collection("operations").doc("op_1").collection("units").doc(BOB_UID).set({
      userId: BOB_UID,
      operationId: "op_1",
      memberUids: [ALICE_UID, BOB_UID],
      callsign: "Bravo-2",
      squadName: "Bravo Squad",
      role: "Entry Breacher",
      status: "PATROLLING",
      latitude: 37.7751,
      longitude: -122.4191,
      accuracyMeters: 5.5,
      headingDegrees: 90.0,
      speedMps: 1.4,
      batteryPercent: 86,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Commander assigns Bob's squad and custom role
  await assertSucceeds(
    aliceDb.collection("operations").doc("op_1").collection("units").doc(BOB_UID).update({
      squadName: "Alpha Squad",
      role: "Shield Lead",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field 'id' rejected
  await assertFails(
    aliceDb.collection("operations").doc("op_1").collection("units").doc(ALICE_UID).set({
      id: ALICE_UID,
      userId: ALICE_UID,
      operationId: "op_1",
      memberUids: [ALICE_UID, BOB_UID],
      callsign: "Alpha-1",
      squadName: "Alpha Squad",
      role: "COMMANDER",
      status: "PATROLLING",
      latitude: 37.7749,
      longitude: -122.4194,
      accuracyMeters: 4.0,
      headingDegrees: 0.0,
      speedMps: 0.0,
      batteryPercent: 95,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Alice creates a patrol zone and assigns it to Bravo Squad
  await assertSucceeds(
    aliceDb.collection("operations").doc("op_1").collection("zones").doc("zone_north").set({
      operationId: "op_1",
      createdByUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      name: "North Yard Perimeter",
      assignedTeam: "Bravo Squad",
      priority: "ELEVATED",
      zoneStatus: "ACTIVE",
      shapeType: "CIRCLE",
      centerLat: 37.7760,
      centerLng: -122.4180,
      radiusMeters: 250,
      polygonLats: [],
      polygonLngs: [],
      colorHex: "#F59E0B",
      instructions: "Maintain visual on Gate B.",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Bob updates zone status to CLEARED
  await assertSucceeds(
    bobDb.collection("operations").doc("op_1").collection("zones").doc("zone_north").update({
      zoneStatus: "CLEARED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice sends a comms message
  await assertSucceeds(
    aliceDb.collection("operations").doc("op_1").collection("messages").doc("msg_1").set({
      operationId: "op_1",
      senderUid: ALICE_UID,
      senderCallsign: "Alpha-1",
      senderSquad: "Alpha Squad",
      targetChannel: "Bravo Squad",
      messageType: "TEXT",
      body: "Bravo Squad, sweep North Yard Perimeter.",
      latitude: 37.7760,
      longitude: -122.4180,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: past,
    })
  );

  // Filtered member queries succeed; unfiltered list fails; outsider fails
  await assertSucceeds(
    bobDb.collection("operations").doc("op_1").collection("units").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("operations").doc("op_1").collection("zones").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("operations").doc("op_1").collection("messages").where("memberUids", "array-contains", BOB_UID).get()
  );

  await assertFails(
    bobDb.collection("operations").doc("op_1").collection("zones").get()
  );
  await assertFails(
    charlieDb.collection("operations").doc("op_1").collection("zones").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    charlieDb.collection("operations").doc("op_1").collection("zones").doc("zone_north").get()
  );
  await assertFails(
    charlieDb.collection("operations").doc("op_1").collection("zones").doc("zone_north").update({
      zoneStatus: "CLEARED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Non-commander Bob cannot delete the operation, invite, or Alice's zone
  await assertFails(bobDb.collection("operations").doc("op_1").delete());
  await assertFails(
    bobDb.collection("operations").doc("op_1").collection("zones").doc("zone_north").delete()
  );

  // Restrict Bob's zone and comms permissions; verify writes are blocked
  await assertSucceeds(
    aliceDb.collection("operations").doc("op_1").update({
      memberPermissions: {
        [BOB_UID]: {
          canManageZones: false,
          canTriggerAlerts: false,
          canSendComms: false,
          canEditCodes: false,
          canManageTeams: false,
        },
      },
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("operations").doc("op_1").collection("zones").doc("zone_bob_blocked").set({
      operationId: "op_1",
      createdByUid: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      name: "Unauthorized Zone",
      assignedTeam: "Bravo Squad",
      priority: "ROUTINE",
      zoneStatus: "ACTIVE",
      shapeType: "CIRCLE",
      centerLat: 37.775,
      centerLng: -122.419,
      radiusMeters: 100,
      polygonLats: [],
      polygonLngs: [],
      colorHex: "#3B82F6",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    bobDb.collection("operations").doc("op_1").collection("zones").doc("zone_north").update({
      zoneStatus: "ACTIVE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("operations").doc("op_1").collection("messages").doc("msg_bob_blocked").set({
      operationId: "op_1",
      senderUid: BOB_UID,
      senderCallsign: "Bravo-2",
      senderSquad: "Alpha Squad",
      targetChannel: "ALL",
      messageType: "TEXT",
      body: "Trying to send while restricted.",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: past,
    })
  );

  // Commander Alice deletes subcollections first, then operation (matching CertRepository.deleteOperation)
  await assertSucceeds(
    aliceDb.collection("operations").doc("op_1").collection("units").doc(BOB_UID).delete()
  );
  await assertSucceeds(
    aliceDb.collection("operations").doc("op_1").collection("zones").doc("zone_north").delete()
  );
  await assertSucceeds(
    aliceDb.collection("operations").doc("op_1").collection("messages").doc("msg_1").delete()
  );
  await assertSucceeds(aliceDb.collection("operations").doc("op_1").delete());
});

test("Multi-team simulation: 4 squads, tiered co-admin/handler/watch rights, comms, polygon zones, and team limits", async () => {
  const CMD_UID = "cmd_alpha_1";
  const COADMIN_UID = "coadmin_bravo_2";
  const K9_UID = "handler_k9_3";
  const WATCH_UID = "watch_perim_4";
  const OUTSIDER_UID = "outsider_5";

  const cmdDb = testEnv.authenticatedContext(CMD_UID).firestore();
  const coadminDb = testEnv.authenticatedContext(COADMIN_UID).firestore();
  const k9Db = testEnv.authenticatedContext(K9_UID).firestore();
  const watchDb = testEnv.authenticatedContext(WATCH_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // 1. Commander creates multi-team operation + invite
  await assertSucceeds(
    cmdDb.collection("operations").doc("op_multi").set({
      name: "Metro Facility Patrol",
      joinCode: "CRT774",
      commanderUid: CMD_UID,
      memberUids: [CMD_UID],
      squadNames: ["Alpha Squad", "Bravo Squad", "K9 Unit", "Perimeter Unit"],
      roleNames: ["Commander", "Team Lead", "K9 Handler", "Tower Watch"],
      activeAlert: false,
      centerLat: 35.4676,
      centerLng: -97.5164,
      createdAt: past,
      updatedAt: past,
    })
  );

  // 2. Three operators join sequentially via code
  await assertSucceeds(
    coadminDb.collection("operations").doc("op_multi").update({
      memberUids: [CMD_UID, COADMIN_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    k9Db.collection("operations").doc("op_multi").update({
      memberUids: [CMD_UID, COADMIN_UID, K9_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    watchDb.collection("operations").doc("op_multi").update({
      memberUids: [CMD_UID, COADMIN_UID, K9_UID, WATCH_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const allMembers = [CMD_UID, COADMIN_UID, K9_UID, WATCH_UID];

  // 3. Commander assigns tiered rights: Co-Admin (full), K9 (standard default), Watch-Only (restricted)
  await assertSucceeds(
    cmdDb.collection("operations").doc("op_multi").update({
      memberPermissions: {
        [COADMIN_UID]: { canManageZones: true, canTriggerAlerts: true, canSendComms: true, canEditCodes: true, canManageTeams: true },
        [WATCH_UID]: { canManageZones: false, canTriggerAlerts: false, canSendComms: false, canEditCodes: false, canManageTeams: false },
      },
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // 4. All units publish telemetry in their squads
  for (const [db, uid, cs, sq, rl] of [
    [cmdDb, CMD_UID, "ALPHA-1", "Alpha Squad", "Commander"],
    [coadminDb, COADMIN_UID, "BRAVO-LEAD", "Bravo Squad", "Team Lead"],
    [k9Db, K9_UID, "K9-REX", "K9 Unit", "K9 Handler"],
    [watchDb, WATCH_UID, "TOWER-4", "Perimeter Unit", "Tower Watch"],
  ]) {
    await assertSucceeds(
      db.collection("operations").doc("op_multi").collection("units").doc(uid).set({
        userId: uid,
        operationId: "op_multi",
        memberUids: allMembers,
        callsign: cs,
        squadName: sq,
        role: rl,
        status: "PATROLLING",
        latitude: 35.4676,
        longitude: -97.5164,
        accuracyMeters: 6.0,
        headingDegrees: 45.0,
        speedMps: 1.1,
        batteryPercent: 90,
        createdAt: past,
        updatedAt: past,
      })
    );
  }

  // 5. Co-Admin adds a 5th team (Charlie Squad), reassigns K9 unit, edits 10-codes, creates a polygon zone
  await assertSucceeds(
    coadminDb.collection("operations").doc("op_multi").update({
      squadNames: ["Alpha Squad", "Bravo Squad", "K9 Unit", "Perimeter Unit", "Charlie Squad"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    coadminDb.collection("operations").doc("op_multi").collection("units").doc(K9_UID).update({
      squadName: "Charlie Squad",
      role: "Entry Breacher",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    coadminDb.collection("operations").doc("op_multi").update({
      statusCodes: { PATROLLING: "10-23", ALERT: "10-33" },
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    coadminDb.collection("operations").doc("op_multi").collection("zones").doc("poly_1").set({
      operationId: "op_multi",
      createdByUid: COADMIN_UID,
      memberUids: allMembers,
      name: "South Yard Quad",
      assignedTeam: "Charlie Squad",
      priority: "CRITICAL",
      zoneStatus: "ACTIVE",
      shapeType: "POLYGON",
      centerLat: 35.4670,
      centerLng: -97.5160,
      radiusMeters: 200,
      polygonLats: [35.4665, 35.4675, 35.4675, 35.4665],
      polygonLngs: [-97.5165, -97.5165, -97.5155, -97.5155],
      colorHex: "#EF4444",
      createdAt: past,
      updatedAt: past,
    })
  );

  // 6. K9 Handler (Standard) can send GPS comms & clear zone, but CANNOT add squads or edit memberPermissions
  await assertSucceeds(
    k9Db.collection("operations").doc("op_multi").collection("messages").doc("msg_k9").set({
      operationId: "op_multi",
      senderUid: K9_UID,
      senderCallsign: "K9-REX",
      senderSquad: "Charlie Squad",
      targetChannel: "Charlie Squad",
      messageType: "CHECK_IN",
      body: "Sweeping South Yard Quad now",
      latitude: 35.4670,
      longitude: -97.5160,
      memberUids: allMembers,
      createdAt: past,
    })
  );
  await assertSucceeds(
    k9Db.collection("operations").doc("op_multi").collection("zones").doc("poly_1").update({
      zoneStatus: "CLEARED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    k9Db.collection("operations").doc("op_multi").update({
      squadNames: ["Alpha Squad", "Bravo Squad", "K9 Unit", "Perimeter Unit", "Charlie Squad", "Rogue Squad"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // 7. Watch-Only member can update own GPS status, but CANNOT send comms, manage zones, or trigger alerts
  await assertSucceeds(
    watchDb.collection("operations").doc("op_multi").collection("units").doc(WATCH_UID).update({
      status: "HOLDING",
      batteryPercent: 84,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    watchDb.collection("operations").doc("op_multi").collection("messages").doc("msg_watch_denied").set({
      operationId: "op_multi",
      senderUid: WATCH_UID,
      senderCallsign: "TOWER-4",
      senderSquad: "Perimeter Unit",
      targetChannel: "ALL HANDS",
      messageType: "TEXT",
      body: "Unauthorized comms",
      memberUids: allMembers,
      createdAt: past,
    })
  );
  await assertFails(
    watchDb.collection("operations").doc("op_multi").update({
      activeAlert: true,
      activeAlertLabel: "Denied Alert",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // 8. Backend 12-team cap rejected (13 squads must fail)
  await assertFails(
    cmdDb.collection("operations").doc("op_multi").update({
      squadNames: Array.from({ length: 13 }, (_, i) => `Squad ${i + 1}`),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // 8b. Patrol Route (2+ waypoints) with expanded hex colors succeeds; 1-point route & 2-point polygon fail
  await assertSucceeds(
    coadminDb.collection("operations").doc("op_multi").collection("zones").doc("route_1").set({
      operationId: "op_multi",
      createdByUid: COADMIN_UID,
      memberUids: allMembers,
      name: "Perimeter Rd Patrol",
      assignedTeam: "Bravo Squad",
      priority: "ELEVATED",
      zoneStatus: "ACTIVE",
      shapeType: "ROUTE",
      centerLat: 35.4680,
      centerLng: -97.5155,
      radiusMeters: 100,
      polygonLats: [35.4670, 35.4690],
      polygonLngs: [-97.5160, -97.5150],
      colorHex: "#F97316",
      instructions: "Patrol east perimeter road between Gates 1 and 2.",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    coadminDb.collection("operations").doc("op_multi").collection("zones").doc("route_bad").set({
      operationId: "op_multi",
      createdByUid: COADMIN_UID,
      memberUids: allMembers,
      name: "Single Point Route",
      assignedTeam: "Bravo Squad",
      priority: "ROUTINE",
      zoneStatus: "ACTIVE",
      shapeType: "ROUTE",
      centerLat: 35.4680,
      centerLng: -97.5155,
      radiusMeters: 100,
      polygonLats: [35.4670],
      polygonLngs: [-97.5160],
      colorHex: "#EC4899",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    coadminDb.collection("operations").doc("op_multi").collection("zones").doc("poly_bad").set({
      operationId: "op_multi",
      createdByUid: COADMIN_UID,
      memberUids: allMembers,
      name: "Two Point Polygon",
      assignedTeam: "Bravo Squad",
      priority: "ROUTINE",
      zoneStatus: "ACTIVE",
      shapeType: "POLYGON",
      centerLat: 35.4680,
      centerLng: -97.5155,
      radiusMeters: 100,
      polygonLats: [35.4670, 35.4690],
      polygonLngs: [-97.5160, -97.5150],
      colorHex: "#A855F7",
      createdAt: past,
      updatedAt: past,
    })
  );

  // 9. Outsider denied everything, and removing Watch-Only cuts off their reads immediately
  await assertFails(outsiderDb.collection("operations").doc("op_multi").get());
  await assertSucceeds(
    cmdDb.collection("operations").doc("op_multi").update({
      memberUids: [CMD_UID, COADMIN_UID, K9_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(watchDb.collection("operations").doc("op_multi").get());
  await assertFails(watchDb.collection("operations").doc("op_multi").collection("zones").doc("poly_1").get());
});

