const { readFileSync } = require("node:fs");
const { after, before, beforeEach, describe, it } = require("node:test");
const assert = require("node:assert/strict");
const {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} = require("@firebase/rules-unit-testing");
const {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
} = require("firebase/firestore");

const PROJECT_ID = "gen-lang-client-0952063672";
const DATABASE_ID = "ai-studio-android-winnex-887e5561-e7ce-4e76-8c0b-434bc3c61ed0";
const OWNER_EMAIL = "thetmyozin1@gmail.com";
const SECOND_ADMIN_EMAIL = "osai2552@gmail.com";

let testEnv;

function validUser(overrides = {}) {
  return {
    displayName: "Player One",
    email: "player1@gmail.com",
    role: "player",
    pointBalance: 0,
    active: true,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

function validMatch(overrides = {}) {
  return {
    league: "Premier League",
    homeTeam: "Arsenal",
    awayTeam: "Chelsea",
    kickoffAt: Date.now() + 86_400_000,
    status: "scheduled",
    settlementVersion: 0,
    bodyLine: -0.5,
    mmOddsLabel: "0-90",
    ouLine: 2.5,
    overOdds: 1.9,
    underOdds: 1.9,
    homeOdds: 1.9,
    awayOdds: 1.9,
    baseMaxCap: 25_000,
    homeExposure: 0,
    awayExposure: 0,
    overExposure: 0,
    underExposure: 0,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

function validSlip(userId, matchIds, overrides = {}) {
  const legs = matchIds.map((mId, i) => ({
    id: `leg_${i}`,
    matchId: mId,
    marketType: "body",
    selection: "home",
    lockedLine: -0.5,
    lockedOdds: 1.9,
    legOutcome: "pending",
    matchLabel: "Arsenal vs Chelsea",
  }));
  return {
    userId,
    userDisplayName: "Player One",
    betType: matchIds.length > 1 ? "mix" : "body",
    stakePoints: 1000,
    lockedMultiplier: 1.9 ** matchIds.length,
    maxPayoutCap: 500_000,
    potentialPayout: Math.min(Math.round(1000 * 1.9 ** matchIds.length), 500_000),
    actualPayout: 0,
    status: "pending",
    idempotencyKey: `idem-${userId}-${Date.now()}`,
    matchIds,
    legs,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

before(async () => {
  const rules = readFileSync("firestore.rules", "utf8");
  const [host, portStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host,
      port: Number(portStr),
      rules,
      databaseId: DATABASE_ID,
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  await testEnv?.cleanup();
});

describe("Winnex Firestore zero-trust security rules", () => {
  it("denies all unauthenticated reads and writes", async () => {
    const anonDb = testEnv.unauthenticatedContext().firestore();
    await assertFails(getDocs(collection(anonDb, "matches")));
    await assertFails(getDoc(doc(anonDb, "users", "u1")));
    await assertFails(setDoc(doc(anonDb, "users", "u1"), validUser()));
    await assertFails(getDocs(collection(anonDb, "slips")));
    await assertFails(getDocs(collection(anonDb, "ledger")));
    await assertFails(getDocs(collection(anonDb, "auditLogs")));
  });

  it("blocks email spoofing when email_verified is false for both owner emails", async () => {
    const spooferCtx = testEnv.authenticatedContext("spoofer", {
      email: OWNER_EMAIL,
      email_verified: false,
    });
    const spooferDb = spooferCtx.firestore();

    await assertFails(
      setDoc(doc(spooferDb, "users", "spoofer"), validUser({ email: OWNER_EMAIL, role: "admin" })),
    );
    await assertFails(
      setDoc(doc(spooferDb, "admins", "spoofer"), {
        email: OWNER_EMAIL,
        grantedBy: "spoofer",
        createdAt: serverTimestamp(),
      }),
    );
    await assertFails(setDoc(doc(spooferDb, "matches", "m1"), validMatch()));

    const spoofer2Db = testEnv
      .authenticatedContext("spoofer2", { email: SECOND_ADMIN_EMAIL, email_verified: false })
      .firestore();
    await assertFails(
      setDoc(doc(spoofer2Db, "users", "spoofer2"), validUser({ email: SECOND_ADMIN_EMAIL, role: "admin" })),
    );
  });

  it("allows both bootstrapped verified owner emails to register as admin and create matches", async () => {
    const ownerDb = testEnv
      .authenticatedContext("ownerUid", { email: OWNER_EMAIL, email_verified: true })
      .firestore();

    await assertSucceeds(
      setDoc(doc(ownerDb, "users", "ownerUid"), validUser({
        displayName: "Club Owner",
        email: OWNER_EMAIL,
        role: "admin",
        pointBalance: 0,
      })),
    );
    await assertSucceeds(
      setDoc(doc(ownerDb, "admins", "ownerUid"), {
        email: OWNER_EMAIL,
        grantedBy: "ownerUid",
        createdAt: serverTimestamp(),
      }),
    );
    await assertSucceeds(setDoc(doc(ownerDb, "matches", "m1"), validMatch()));

    const secondAdminDb = testEnv
      .authenticatedContext("osaiUid", { email: SECOND_ADMIN_EMAIL, email_verified: true })
      .firestore();
    await assertSucceeds(
      setDoc(doc(secondAdminDb, "users", "osaiUid"), validUser({
        displayName: "Co-Owner Admin",
        email: SECOND_ADMIN_EMAIL,
        role: "admin",
        pointBalance: 0,
      })),
    );
    await assertSucceeds(
      setDoc(doc(secondAdminDb, "admins", "osaiUid"), {
        email: SECOND_ADMIN_EMAIL,
        grantedBy: "osaiUid",
        createdAt: serverTimestamp(),
      }),
    );
    await assertSucceeds(setDoc(doc(secondAdminDb, "matches", "m2"), validMatch()));
  });

  it("prevents players from self-escalating role or initial point balance or adding ghost/id fields", async () => {
    const p1Db = testEnv
      .authenticatedContext("p1", { email: "p1@gmail.com", email_verified: true })
      .firestore();

    // Valid signup
    await assertSucceeds(setDoc(doc(p1Db, "users", "p1"), validUser()));

    // Self-escalate role on create
    const p2Db = testEnv
      .authenticatedContext("p2", { email: "p2@gmail.com", email_verified: true })
      .firestore();
    await assertFails(setDoc(doc(p2Db, "users", "p2"), validUser({ role: "admin" })));
    await assertFails(setDoc(doc(p2Db, "users", "p2"), validUser({ pointBalance: 50_000 })));
    await assertFails(setDoc(doc(p2Db, "users", "p2"), validUser({ id: "p2" })));
    await assertFails(setDoc(doc(p2Db, "users", "p2"), validUser({ ghost: true })));

    // Self-escalate on update
    await assertFails(updateDoc(doc(p1Db, "users", "p1"), { role: "admin", updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(p1Db, "users", "p1"), { pointBalance: 99999, updatedAt: serverTimestamp() }));
  });

  it("allows player to update only displayName and denies cross-user profile/slip/ledger access", async () => {
    const ownerDb = testEnv
      .authenticatedContext("ownerUid", { email: OWNER_EMAIL, email_verified: true })
      .firestore();
    const p1Db = testEnv
      .authenticatedContext("p1", { email: "p1@gmail.com", email_verified: true })
      .firestore();
    const p2Db = testEnv
      .authenticatedContext("p2", { email: "p2@gmail.com", email_verified: true })
      .firestore();

    await assertSucceeds(setDoc(doc(p1Db, "users", "p1"), validUser()));
    await assertSucceeds(setDoc(doc(p2Db, "users", "p2"), validUser({ email: "p2@gmail.com", displayName: "P2" })));

    // Player 1 can update own displayName
    await assertSucceeds(
      updateDoc(doc(p1Db, "users", "p1"), { displayName: "New Name", updatedAt: serverTimestamp() }),
    );

    // Cross-user isolation
    await assertFails(getDoc(doc(p1Db, "users", "p2")));
    await assertFails(getDocs(collection(p1Db, "users")));
    await assertSucceeds(getDocs(collection(ownerDb, "users")));
    await assertFails(getDocs(collection(p1Db, "auditLogs")));
    await assertFails(deleteDoc(doc(p1Db, "users", "p1")));
  });

  it("enforces atomic player slip placement (1-leg & 10-leg mix) and blocks tampering", async () => {
    const ownerDb = testEnv
      .authenticatedContext("ownerUid", { email: OWNER_EMAIL, email_verified: true })
      .firestore();
    const p1Db = testEnv
      .authenticatedContext("p1", { email: "p1@gmail.com", email_verified: true })
      .firestore();
    const p2Db = testEnv
      .authenticatedContext("p2", { email: "p2@gmail.com", email_verified: true })
      .firestore();

    // Seed player + 10 matches + admin point grant
    await assertSucceeds(setDoc(doc(p1Db, "users", "p1"), validUser()));
    await assertSucceeds(
      updateDoc(doc(ownerDb, "users", "p1"), { pointBalance: 10_000, updatedAt: serverTimestamp() }),
    );
    const matchIds = Array.from({ length: 10 }, (_, i) => `m${i + 1}`);
    for (const mId of matchIds) {
      await assertSucceeds(setDoc(doc(ownerDb, "matches", mId), validMatch()));
    }

    // Tamper 1: player cannot tamper match exposure directly outside a slip transaction
    await assertFails(
      updateDoc(doc(p1Db, "matches", "m1"), { homeExposure: 500, updatedAt: serverTimestamp() }),
    );
    // Tamper 2: player cannot tamper odds
    await assertFails(
      updateDoc(doc(p1Db, "matches", "m1"), { homeOdds: 50.0, updatedAt: serverTimestamp() }),
    );
    // Tamper 3: player cannot submit a free slip without deducting balance
    await assertFails(setDoc(doc(p1Db, "slips", "free1"), validSlip("p1", ["m1"])));
    // Tamper 4: player cannot deduct 0 or inflate balance via lastSlipId
    await assertFails(
      runTransaction(p1Db, async (tx) => {
        tx.update(doc(p1Db, "users", "p1"), {
          pointBalance: 10_000,
          lastSlipId: "badSlip1",
          updatedAt: serverTimestamp(),
        });
        tx.set(doc(p1Db, "slips", "badSlip1"), validSlip("p1", ["m1"]));
      }),
    );

    // Valid 1-leg atomic slip placement
    await assertSucceeds(
      runTransaction(p1Db, async (tx) => {
        tx.update(doc(p1Db, "users", "p1"), {
          pointBalance: 9_000,
          lastSlipId: "slip1",
          updatedAt: serverTimestamp(),
        });
        tx.set(doc(p1Db, "slips", "slip1"), validSlip("p1", ["m1"]));
        tx.set(doc(p1Db, "ledger", "led1"), {
          userId: "p1",
          entryType: "pick_entry",
          deltaPoints: -1000,
          refId: "slip1",
          note: "Placed BODY slip",
          idempotencyKey: "led-slip1",
          createdAt: serverTimestamp(),
        });
        tx.update(doc(p1Db, "matches", "m1"), {
          homeExposure: 1000,
          updatedAt: serverTimestamp(),
        });
      }),
    );

    // Valid 10-leg mix parlay atomic placement (ensures rule read limit is NOT exceeded)
    await assertSucceeds(
      runTransaction(p1Db, async (tx) => {
        tx.update(doc(p1Db, "users", "p1"), {
          pointBalance: 8_000,
          lastSlipId: "slipMix10",
          updatedAt: serverTimestamp(),
        });
        tx.set(doc(p1Db, "slips", "slipMix10"), validSlip("p1", matchIds));
        tx.set(doc(p1Db, "ledger", "ledMix10"), {
          userId: "p1",
          entryType: "pick_entry",
          deltaPoints: -1000,
          refId: "slipMix10",
          note: "Placed MIX slip",
          idempotencyKey: "led-slipMix10",
          createdAt: serverTimestamp(),
        });
        for (const mId of matchIds) {
          tx.update(doc(p1Db, "matches", mId), {
            homeExposure: mId === "m1" ? 2000 : 1000,
            updatedAt: serverTimestamp(),
          });
        }
      }),
    );

    // Client query parity: player can list ONLY own slips/ledger
    const ownSlips = await assertSucceeds(
      getDocs(query(collection(p1Db, "slips"), where("userId", "==", "p1"))),
    );
    assert.equal(ownSlips.size, 2);
    await assertFails(getDocs(collection(p1Db, "slips")));
    await assertFails(getDoc(doc(p2Db, "slips", "slip1")));
    await assertFails(getDocs(query(collection(p2Db, "ledger"), where("userId", "==", "p1"))));

    // Immutability: players cannot update or delete slips or ledger
    await assertFails(updateDoc(doc(p1Db, "slips", "slip1"), { status: "won", updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(doc(p1Db, "slips", "slip1")));
    await assertFails(deleteDoc(doc(p1Db, "ledger", "led1")));

    // Admin settlement & audit log
    await assertSucceeds(
      updateDoc(doc(ownerDb, "matches", "m1"), {
        status: "finished",
        homeScore: 2,
        awayScore: 1,
        settlementVersion: 1,
        updatedAt: serverTimestamp(),
      }),
    );
    await assertSucceeds(
      updateDoc(doc(ownerDb, "slips", "slip1"), {
        status: "won",
        actualPayout: 1900,
        updatedAt: serverTimestamp(),
      }),
    );
    await assertSucceeds(
      setDoc(doc(ownerDb, "auditLogs", "aud1"), {
        adminUserId: "ownerUid",
        action: "settle_match",
        targetId: "m1",
        payload: "{\"slips\":1}",
        createdAt: serverTimestamp(),
      }),
    );
    await assertFails(updateDoc(doc(ownerDb, "auditLogs", "aud1"), { action: "tamper" }));
    await assertFails(deleteDoc(doc(ownerDb, "auditLogs", "aud1")));
  });
});
