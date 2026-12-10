const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_iso_123";
const BOB_UID = "bob_iso_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validEntityPayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    entityType: "THEORY",
    title: "Isomorphic Category Bridge",
    summary: "Maps heterogeneous AI output formats into a unified graph schema.",
    rawContent: "Raw research notes captured from multiple AI sessions.",
    canonicalJson: "{\"schema\":\"isosync/v1\",\"entityType\":\"THEORY\"}",
    sourcePlatform: "GEMINI",
    sourceRef: "drive://category_bridge.md",
    sourceDevice: "Galaxy Tab A9",
    keyClaims: ["Preserves structural bijections across schemas"],
    tags: ["isomorphism", "schema", "sync"],
    linkedEntityIds: [],
    schemaVersion: 1,
    isomorphicConfidence: 0.94,
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

function validConnectorPayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    name: "Research Webhook Bridge",
    connectorType: "WEBHOOK",
    platformLabel: "Custom API",
    endpointUrl: "https://api.example.com/v1/sync",
    httpMethod: "POST",
    authHeaderName: "Authorization",
    localTokenConfigured: true,
    lastSyncStatus: "READY",
    lastLatencyMs: 0,
    lastSyncNote: "Configured on Galaxy S23",
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

function validSyncLogPayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    connectorName: "Isomorphic Normalizer",
    direction: "CONVERT",
    status: "SUCCESS",
    summary: "Normalized 1 Theory entity from Gemini.",
    deviceLabel: "Galaxy S9+",
    createdAt: timestamp,
  };
}

function validAutonomyEventPayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    actionType: "AUTO_MERGE",
    entityId: "ent_1",
    secondaryEntityId: "",
    title: "Merged updates into Isomorphic Category Bridge (v2)",
    detail: "Detected revised axioms in category_bridge.md and upgraded schema version.",
    sourceFile: "category_bridge.md",
    deviceLabel: "Galaxy S23",
    undone: false,
    rollbackJson: "{\"title\":\"Isomorphic Category Bridge\",\"schemaVersion\":1}",
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

function validAutonomyBriefingPayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    headline: "3 Cross-Platform Convergences & 1 Schema Tension Detected",
    convergences: ["Gemini and Claude notes align on bidirectional category mapping."],
    contradictions: ["Drive draft assumes eventual sync while API spec demands strict ordering."],
    knowledgeGaps: ["No explicit conflict resolution policy for concurrent tablet edits."],
    recommendedActions: ["Link Category Bridge Theory to Sync Architecture Project."],
    analyzedEntityCount: 6,
    deviceLabel: "Galaxy Tab A9",
    createdAt: timestamp,
  };
}

function validAgentMessagePayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    role: "AGENT",
    content: "Synthesized 3 projects and 2 theories across Gemini and Claude.",
    intentType: "QUERY",
    referencedEntityIds: ["ent_1"],
    actionSummary: "Vault Query",
    deviceLabel: "Galaxy S23",
    personaName: "Luminexus v2.0",
    createdAt: timestamp,
  };
}

function validPersonaProfilePayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    name: "Luminexus Custom",
    tagline: "Evocative co-creator with Resonance -> Action operational steps",
    instructionText: "Speak concisely and attach Resonance -> Action operational steps.",
    enableResonanceAction: true,
    enableMultiEntity: true,
    accentStyle: "INDIGO",
    createdAt: timestamp,
    updatedAt: timestamp,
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

test("Unauthenticated user cannot read or write any IsoSync collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("entities").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("entities").doc("ent_1").set(validEntityPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("connectors").doc("conn_1").set(validConnectorPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("sync_logs").doc("log_1").set(validSyncLogPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("autonomy_events").doc("ev_1").set(validAutonomyEventPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("autonomy_briefings").doc("br_1").set(validAutonomyBriefingPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("agent_messages").doc("msg_1").set(validAgentMessagePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("persona_profiles").doc("prof_1").set(validPersonaProfilePayload(ALICE_UID))
  );
});

test("Owner can create, list, partially update, and delete KnowledgeEntity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const entRef = aliceDb.collection("users").doc(ALICE_UID).collection("entities").doc("ent_1");

  await assertSucceeds(entRef.set(validEntityPayload(ALICE_UID, created)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("entities").orderBy("updatedAt", "desc").get()
  );

  await assertSucceeds(
    entRef.update({
      title: "Isomorphic Category Bridge v2",
      tags: ["isomorphism", "sync", "verified"],
      schemaVersion: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    entRef.update({
      linkedEntityIds: ["ent_2"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    entRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  await assertFails(
    entRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("entities").doc("ent_bad").set({
      ...validEntityPayload(ALICE_UID, created),
      id: "ent_bad",
    })
  );

  await assertSucceeds(entRef.delete());
});

test("Cross-user isolation blocks Bob from reading or mutating Alice's collections", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("entities").doc("ent_alice").set(validEntityPayload(ALICE_UID));
    await db.collection("users").doc(ALICE_UID).collection("connectors").doc("conn_alice").set(validConnectorPayload(ALICE_UID));
    await db.collection("users").doc(ALICE_UID).collection("autonomy_events").doc("ev_alice").set(validAutonomyEventPayload(ALICE_UID));
    await db.collection("users").doc(ALICE_UID).collection("autonomy_briefings").doc("br_alice").set(validAutonomyBriefingPayload(ALICE_UID));
    await db.collection("users").doc(ALICE_UID).collection("agent_messages").doc("msg_alice").set(validAgentMessagePayload(ALICE_UID));
    await db.collection("users").doc(ALICE_UID).collection("persona_profiles").doc("prof_alice").set(validPersonaProfilePayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("entities").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("autonomy_events").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("autonomy_briefings").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("agent_messages").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("persona_profiles").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("persona_profiles").doc("prof_alice").update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("agent_messages").doc("msg_alice").delete()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("autonomy_events").doc("ev_alice").update({
      undone: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can manage ConnectorProfiles, SyncEventLogs, AutonomyEvents (with terminal Undo), and AutonomyBriefings", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  const connRef = aliceDb.collection("users").doc(ALICE_UID).collection("connectors").doc("conn_1");
  await assertSucceeds(connRef.set(validConnectorPayload(ALICE_UID, created)));
  await assertSucceeds(
    connRef.update({
      lastSyncStatus: "SYNCED",
      lastLatencyMs: 245,
      lastSyncNote: "HTTP 200 OK",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const logRef = aliceDb.collection("users").doc(ALICE_UID).collection("sync_logs").doc("log_1");
  await assertSucceeds(logRef.set(validSyncLogPayload(ALICE_UID, created)));
  await assertFails(logRef.update({ summary: "Tampered log" }));

  // AutonomyEvent: create, list, mark undone once, reject re-flip or rollback tampering
  const evRef = aliceDb.collection("users").doc(ALICE_UID).collection("autonomy_events").doc("ev_1");
  await assertSucceeds(evRef.set(validAutonomyEventPayload(ALICE_UID, created)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("autonomy_events").orderBy("createdAt", "desc").get()
  );
  // Reject tampering with rollbackJson
  await assertFails(
    evRef.update({
      rollbackJson: "{}",
      undone: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Valid terminal Undo transition (false -> true)
  await assertSucceeds(
    evRef.update({
      undone: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Reject reversing terminal undone state back to false
  await assertFails(
    evRef.update({
      undone: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // AutonomyBriefing: create, list, reject update, allow delete
  const brRef = aliceDb.collection("users").doc(ALICE_UID).collection("autonomy_briefings").doc("br_1");
  await assertSucceeds(brRef.set(validAutonomyBriefingPayload(ALICE_UID, created)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("autonomy_briefings").orderBy("createdAt", "desc").get()
  );
  await assertFails(brRef.update({ headline: "Tampered" }));
  await assertSucceeds(brRef.delete());

  // AgentMessage: create, list, reject invalid role / update, allow delete (Clear Thread)
  const msgRef = aliceDb.collection("users").doc(ALICE_UID).collection("agent_messages").doc("msg_1");
  await assertSucceeds(msgRef.set(validAgentMessagePayload(ALICE_UID, created)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("agent_messages").orderBy("createdAt", "desc").limit(40).get()
  );
  await assertFails(msgRef.update({ content: "Tampered history" }));
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("agent_messages").doc("msg_bad").set({
      ...validAgentMessagePayload(ALICE_UID, created),
      role: "SYSTEM",
    })
  );
  await assertSucceeds(msgRef.delete());

  // PersonaProfile: create, list, partial update, reject createdAt mutation or bad accent, delete
  const profRef = aliceDb.collection("users").doc(ALICE_UID).collection("persona_profiles").doc("prof_1");
  await assertSucceeds(profRef.set(validPersonaProfilePayload(ALICE_UID, created)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("persona_profiles").orderBy("updatedAt", "desc").get()
  );
  await assertSucceeds(
    profRef.update({
      name: "Luminexus v2.1",
      accentStyle: "EMERALD",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    profRef.update({
      accentStyle: "NEON_PINK",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    profRef.update({
      createdAt: new Date(Date.now() - 400),
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(profRef.delete());
});
