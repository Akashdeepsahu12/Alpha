import * as fs from 'fs';
import * as path from 'path';
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import type { RulesTestEnvironment } from '@firebase/rules-unit-testing';
import {
  doc, getDoc, setDoc, updateDoc, arrayUnion, writeBatch, collection, query, where, getDocs,
  serverTimestamp, Timestamp,
} from 'firebase/firestore';

/**
 * Evaluates firestore.rules in the Firestore emulator. Run through
 * `firebase emulators:exec --only firestore "npm test"`; skipped when no emulator is running.
 */
const emulator = process.env.FIRESTORE_EMULATOR_HOST;
const suite = emulator ? describe : describe.skip;

suite('firestore.rules', function () {
  this.timeout(20000);
  let env: RulesTestEnvironment;

  const ALICE = 'alice';
  const BOB = 'bob';
  const EVE = 'eve';
  const CAROL = 'carol'; // signed in, never paired, no profile yet
  const HOUR = 60 * 60 * 1000;
  const LINKED = 'cpl_linked';
  const INVITING = 'cpl_inviting';

  before(async () => {
    const [host, port] = emulator!.split(':');
    env = await initializeTestEnvironment({
      projectId: 'alpha-rules-test',
      // Resolved from the working directory (functions/): under Node 22+ ts-node may load this file
      // as an ES module, where __dirname does not exist.
      firestore: { host, port: Number(port), rules: fs.readFileSync(path.resolve(process.cwd(), '..', 'firestore.rules'), 'utf8') },
    });
  });

  after(async () => env.cleanup());

  beforeEach(async () => {
    await env.clearFirestore();
    // Server-written state, as the Cloud Functions would leave it.
    await env.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'couples', LINKED), { members: [ALICE, BOB], status: 'LINKED', createdBy: ALICE, inviteCode: '111111' });
      await setDoc(doc(db, 'couples', INVITING), { members: [EVE], status: 'INVITING', createdBy: EVE, inviteCode: '222222' });
      await setDoc(doc(db, 'invites', '222222'), { code: '222222', coupleId: INVITING, createdBy: EVE, status: 'PENDING', expiresAt: Timestamp.fromMillis(Date.now() + HOUR) });
      await setDoc(doc(db, 'couples', 'cpl_old'), { members: [EVE], status: 'INVITING', createdBy: EVE, inviteCode: '555555' });
      await setDoc(doc(db, 'invites', '555555'), { code: '555555', coupleId: 'cpl_old', createdBy: EVE, status: 'PENDING', expiresAt: Timestamp.fromMillis(Date.now() - HOUR) });
      await setDoc(doc(db, 'users', ALICE), { uid: ALICE, coupleId: LINKED, partnerId: BOB, status: 'LINKED' });
      await setDoc(doc(db, 'users', BOB), { uid: BOB, coupleId: LINKED, partnerId: ALICE, status: 'LINKED' });
      await setDoc(doc(db, 'users', EVE), { uid: EVE, coupleId: INVITING, status: 'INVITING' });
      await setDoc(doc(db, 'users', ALICE, 'sharedView', '2026-11-19'), { steps: 4200 });
    });
  });

  const as = (uid: string) => env.authenticatedContext(uid).firestore();

  // Redemption exactly as CoupleLinkManager.redeemInviteDirect writes it.
  const redeem = (uid: string, code: string, coupleId: string, creator: string, overrides: { members?: string[]; creatorPartner?: string } = {}) => {
    const db = as(uid);
    const b = writeBatch(db);
    b.update(doc(db, 'invites', code), { status: 'REDEEMED', redeemedBy: uid, redeemedAt: serverTimestamp() });
    b.update(doc(db, 'couples', coupleId), { members: overrides.members ?? [creator, uid], status: 'LINKED', linkedAt: serverTimestamp() });
    b.set(doc(db, 'users', uid), { uid, coupleId, partnerId: creator, status: 'LINKED', updatedAt: serverTimestamp() }, { merge: true });
    b.update(doc(db, 'users', creator), { partnerId: overrides.creatorPartner ?? uid, coupleId, status: 'LINKED', updatedAt: serverTimestamp() });
    return b.commit();
  };

  // Invite creation exactly as CoupleLinkManager.createInviteDirect writes it.
  const openInvite = (uid: string, code: string, coupleId: string, members: string[] = [uid]) => {
    const db = as(uid);
    const b = writeBatch(db);
    b.set(doc(db, 'invites', code), { code, coupleId, createdBy: uid, createdAt: serverTimestamp(), expiresAt: Timestamp.fromMillis(Date.now() + 24 * HOUR), status: 'PENDING' });
    b.set(doc(db, 'couples', coupleId), { id: coupleId, members, status: 'INVITING', inviteCode: code, createdBy: uid, createdAt: serverTimestamp() });
    b.set(doc(db, 'users', uid), { uid, coupleId, status: 'INVITING', updatedAt: serverTimestamp() }, { merge: true });
    return b.commit();
  };

  describe('pairing protocol (Spark: no Cloud Functions)', () => {
    it('an unpaired user opens an invite and an empty couple for themselves', async () => {
      await assertSucceeds(openInvite(CAROL, '444444', 'cpl_carol'));
    });

    it("an invite must be backed by the creator's own empty couple", async () => {
      await assertFails(openInvite(CAROL, '444444', 'cpl_carol', [CAROL, ALICE]));
      await assertFails(setDoc(doc(as(CAROL), 'invites', '444444'), { code: '444444', coupleId: LINKED, createdBy: CAROL, status: 'PENDING', expiresAt: Timestamp.fromMillis(Date.now() + HOUR) }));
      await assertFails(openInvite(CAROL, '044444', 'cpl_carol'));
    });

    it('a paired user cannot open a new couple', async () => {
      await assertFails(openInvite(ALICE, '666666', 'cpl_alice2'));
    });

    it('redeeming a pending invite links exactly the creator and the redeemer', async () => {
      await assertSucceeds(redeem(CAROL, '222222', INVITING, EVE));
      await assertSucceeds(getDoc(doc(as(CAROL), 'users', EVE)));
      await assertSucceeds(setDoc(doc(as(CAROL), 'couples', INVITING, 'daily', `${CAROL}_2026-11-19`), { userId: CAROL, steps: 10 }));
    });

    it('redemption cannot be split up or forged', async () => {
      await assertFails(updateDoc(doc(as(CAROL), 'invites', '222222'), { status: 'REDEEMED', redeemedBy: CAROL }));
      await assertFails(updateDoc(doc(as(CAROL), 'couples', INVITING), { members: arrayUnion(CAROL), status: 'LINKED' }));
      await assertFails(redeem(CAROL, '222222', INVITING, EVE, { members: [EVE, CAROL, ALICE] }));
      await assertFails(redeem(CAROL, '222222', INVITING, EVE, { creatorPartner: ALICE }));
    });

    it('expired invites, own invites and already-paired redeemers are refused', async () => {
      await assertFails(redeem(CAROL, '555555', 'cpl_old', EVE));
      await assertFails(redeem(EVE, '222222', INVITING, EVE));
      await assertFails(redeem(BOB, '222222', INVITING, EVE));
    });

    it('codes can be looked up one at a time but never listed', async () => {
      await assertSucceeds(getDoc(doc(as(BOB), 'invites', '222222')));
      await assertFails(getDocs(query(collection(as(BOB), 'invites'), where('status', '==', 'PENDING'))));
      await assertFails(getDocs(query(collection(as(BOB), 'invites'), where('createdBy', '==', EVE))));
      await assertSucceeds(getDocs(query(collection(as(EVE), 'invites'), where('createdBy', '==', EVE))));
    });

    it('a stranger cannot join a half-full couple', async () => {
      await assertFails(updateDoc(doc(as(BOB), 'couples', INVITING), { members: arrayUnion(BOB), status: 'LINKED' }));
    });

    it('a member cannot add a third person', async () => {
      await assertFails(updateDoc(doc(as(ALICE), 'couples', LINKED), { members: [ALICE, BOB, EVE] }));
    });

    it('a member may merge display metadata', async () => {
      await assertSucceeds(setDoc(doc(as(ALICE), 'couples', LINKED), { memberNames: { [ALICE]: 'Alice' } }, { merge: true }));
    });

    it('unlinking clears both pointers and closes the couple; strangers cannot', async () => {
      await assertFails(updateDoc(doc(as(EVE), 'users', ALICE), { partnerId: null, coupleId: null, status: 'UNLINKED' }));
      const db = as(ALICE);
      const b = writeBatch(db);
      b.update(doc(db, 'users', ALICE), { partnerId: null, coupleId: null, status: 'UNLINKED', updatedAt: serverTimestamp() });
      b.update(doc(db, 'users', BOB), { partnerId: null, coupleId: null, status: 'UNLINKED', updatedAt: serverTimestamp() });
      b.update(doc(db, 'couples', LINKED), { status: 'UNLINKED', unlinkedAt: serverTimestamp() });
      await assertSucceeds(b.commit());
      await assertFails(getDoc(doc(as(BOB), 'couples', LINKED, 'daily', `${ALICE}_2026-11-19`)));
    });
  });

  describe('profiles', () => {
    it('nobody can point another user at themselves', async () => {
      await assertFails(updateDoc(doc(as(EVE), 'users', ALICE), { partnerId: EVE, coupleId: INVITING, status: 'LINKED' }));
    });

    it('an owner cannot claim a couple they are not in', async () => {
      await assertFails(updateDoc(doc(as(EVE), 'users', EVE), { coupleId: LINKED, partnerId: ALICE }));
    });

    it('an owner can rewrite link fields the couple backs and edit other fields', async () => {
      await assertSucceeds(setDoc(doc(as(ALICE), 'users', ALICE), { coupleId: LINKED, partnerId: BOB, status: 'LINKED' }, { merge: true }));
      await assertSucceeds(setDoc(doc(as(ALICE), 'users', ALICE), { displayName: 'Alice', fcmToken: 't' }, { merge: true }));
    });

    it('partners read each other; strangers do not', async () => {
      await assertSucceeds(getDoc(doc(as(BOB), 'users', ALICE)));
      await assertSucceeds(getDoc(doc(as(BOB), 'users', ALICE, 'sharedView', '2026-11-19')));
      await assertFails(getDoc(doc(as(EVE), 'users', ALICE)));
      await assertFails(getDoc(doc(as(EVE), 'users', ALICE, 'sharedView', '2026-11-19')));
    });

    it('sharedView is writable only by its owner', async () => {
      await assertSucceeds(setDoc(doc(as(ALICE), 'users', ALICE, 'sharedView', '2026-11-20'), { steps: 10 }));
      await assertFails(setDoc(doc(as(BOB), 'users', ALICE, 'sharedView', '2026-11-20'), { steps: 10 }));
    });
  });

  describe('shared health space', () => {
    it('linked members write only their own daily doc', async () => {
      await assertSucceeds(setDoc(doc(as(ALICE), 'couples', LINKED, 'daily', `${ALICE}_2026-11-19`), { userId: ALICE, steps: 5000 }));
      await assertFails(setDoc(doc(as(ALICE), 'couples', LINKED, 'daily', `${BOB}_2026-11-19`), { userId: BOB, steps: 5000 }));
    });

    it('outsiders cannot write into or read a couple', async () => {
      await assertFails(setDoc(doc(as(EVE), 'couples', LINKED, 'daily', `${EVE}_2026-11-19`), { userId: EVE, steps: 5000 }));
      await assertFails(getDoc(doc(as(EVE), 'couples', LINKED, 'daily', `${ALICE}_2026-11-19`)));
    });

    it('step counts are bounded', async () => {
      await assertFails(setDoc(doc(as(ALICE), 'couples', LINKED, 'daily', `${ALICE}_2026-11-19`), { userId: ALICE, steps: 999999 }));
    });

    it('nudges go only to the partner and start PENDING', async () => {
      await assertSucceeds(setDoc(doc(as(ALICE), 'couples', LINKED, 'nudges', 'n1'), { senderUid: ALICE, recipientUid: BOB, status: 'PENDING', message: 'Go!' }));
      await assertFails(setDoc(doc(as(ALICE), 'couples', LINKED, 'nudges', 'n2'), { senderUid: ALICE, recipientUid: EVE, status: 'PENDING' }));
      await assertFails(setDoc(doc(as(ALICE), 'couples', LINKED, 'nudges', 'n3'), { senderUid: ALICE, recipientUid: BOB, status: 'SENT' }));
    });

    it('only the recipient marks a nudge SEEN', async () => {
      await assertSucceeds(setDoc(doc(as(ALICE), 'couples', LINKED, 'nudges', 'n4'), { senderUid: ALICE, recipientUid: BOB, status: 'PENDING' }));
      await assertFails(updateDoc(doc(as(ALICE), 'couples', LINKED, 'nudges', 'n4'), { status: 'SEEN' }));
      await assertSucceeds(updateDoc(doc(as(BOB), 'couples', LINKED, 'nudges', 'n4'), { status: 'SEEN', seenAt: serverTimestamp() }));
    });

    it('members create challenges but cannot score them', async () => {
      const ref = doc(as(ALICE), 'couples', LINKED, 'challenges', 'c1');
      await assertSucceeds(setDoc(ref, { coupleId: LINKED, createdBy: ALICE, type: 'STEPS_RACE', goal: 50000, status: 'ACTIVE', winnerUserId: null }));
      await assertFails(updateDoc(ref, { status: 'COMPLETED', winnerUserId: ALICE }));
    });

    it('milestones are read-only for members', async () => {
      await assertFails(setDoc(doc(as(ALICE), 'couples', LINKED, 'milestones', 'm1'), { title: 'fake' }));
    });
  });

  describe('server-only limiter state', () => {
    it('nobody can read or reset the redeem attempt counter', async () => {
      await assertFails(getDoc(doc(as(EVE), 'rateLimits', `redeem_${EVE}`)));
      await assertFails(setDoc(doc(as(EVE), 'rateLimits', `redeem_${EVE}`), { windowStart: 0, count: 0 }));
    });

    it('a member cannot reset their own nudge cooldown', async () => {
      await assertFails(setDoc(doc(as(ALICE), 'couples', LINKED, 'nudgeState', ALICE), { lastSentAt: 0 }));
      await assertFails(getDoc(doc(as(ALICE), 'couples', LINKED, 'nudgeState', ALICE)));
    });
  });
});
