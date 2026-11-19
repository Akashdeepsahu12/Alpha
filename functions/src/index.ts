import * as functions from 'firebase-functions';
import * as admin from 'firebase-admin';
import { randomInt } from 'crypto';

admin.initializeApp();
const db = admin.firestore();

/**
 * Expiration duration for 6-digit invite pairing codes.
 */
const INVITE_EXPIRATION_HOURS = 24;

/** Redeem attempts allowed per user per window (people mistype; scripts guess). */
const REDEEM_MAX_ATTEMPTS = 10;
const REDEEM_WINDOW_MS = 60 * 60 * 1000;

/**
 * Fixed-window counter stored at rateLimits/{key} (clients have no rules access to it).
 * Throws `resource-exhausted` once `max` calls happened inside the current window.
 */
export async function consumeRateLimit(key: string, max: number, windowMs: number, now = Date.now()): Promise<void> {
  const ref = db.collection('rateLimits').doc(key);
  const blockedFor = await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const decision = nextRateWindow(snap.exists ? (snap.data() as RateWindow) : null, max, windowMs, now);
    if (decision.blockedForMs > 0) return decision.blockedForMs;
    tx.set(ref, decision.window);
    return 0;
  });
  if (blockedFor > 0) {
    const minutes = Math.max(1, Math.ceil(blockedFor / 60000));
    throw new functions.https.HttpsError(
      'resource-exhausted',
      `Too many attempts. Try again in ${minutes} minute${minutes === 1 ? '' : 's'}.`
    );
  }
}

export type RateWindow = { windowStart: number; count: number };

/** Pure fixed-window decision, split out so it can be unit-tested without Firestore. */
export function nextRateWindow(
  current: RateWindow | null,
  max: number,
  windowMs: number,
  now: number
): { window: RateWindow; blockedForMs: number } {
  if (!current || now - current.windowStart >= windowMs) {
    return { window: { windowStart: now, count: 1 }, blockedForMs: 0 };
  }
  if (current.count >= max) {
    return { window: current, blockedForMs: current.windowStart + windowMs - now };
  }
  return { window: { windowStart: current.windowStart, count: current.count + 1 }, blockedForMs: 0 };
}

/**
 * Generates a 6-digit numeric pairing code (100000..999999) from a CSPRNG,
 * since the code alone authorizes joining a couple.
 */
export function generateInviteCode(): string {
  return randomInt(100000, 1000000).toString();
}

/**
 * =========================================================================
 * 1. CALLABLE: createInvite
 * Generates a unique 6-character invite code that expires in 24 hours,
 * creates the couples/{coupleId} document with caller as first member.
 * Only the server may write couples/{coupleId}.members.
 * =========================================================================
 */
export const createInvite = functions.https.onCall(async (data, context) => {
  if (!context.auth) {
    throw new functions.https.HttpsError(
      'unauthenticated',
      'User must be authenticated to create a couple invite.'
    );
  }

  const callerUid = context.auth.uid;

  try {
    // 1. Check if user already has an active, linked couple
    const callerDoc = await db.collection('users').doc(callerUid).get();
    const callerData = callerDoc.data();
    if (callerData?.partnerId && callerData?.coupleId) {
      const existingCouple = await db.collection('couples').doc(callerData.coupleId).get();
      if (existingCouple.exists && existingCouple.data()?.status === 'LINKED') {
        throw new functions.https.HttpsError(
          'failed-precondition',
          'You are already linked to an active couple. Unlink first before creating a new invite.'
        );
      }
    }

    // 2. Generate unique 6-character invite code
    let code = '';
    let isUnique = false;
    let attempts = 0;

    while (!isUnique && attempts < 10) {
      code = generateInviteCode();
      const existingInvite = await db.collection('invites').doc(code).get();
      if (!existingInvite.exists) {
        isUnique = true;
      }
      attempts++;
    }

    if (!isUnique) {
      throw new functions.https.HttpsError(
        'internal',
        'Failed to generate unique invite code. Please try again.'
      );
    }

    const coupleId = `cpl_${Date.now()}_${callerUid.substring(0, 5)}`;
    const now = Date.now();
    const expiresAtMillis = now + INVITE_EXPIRATION_HOURS * 60 * 60 * 1000;
    const expiresAtTimestamp = admin.firestore.Timestamp.fromMillis(expiresAtMillis);

    // Only the newest invite stays redeemable; older pending ones (and their empty couples) retire.
    const stalePending = await db.collection('invites')
      .where('createdBy', '==', callerUid)
      .where('status', '==', 'PENDING')
      .get();

    const batch = db.batch();
    for (const stale of stalePending.docs) {
      batch.update(stale.ref, { status: 'REPLACED', replacedAt: admin.firestore.FieldValue.serverTimestamp() });
      const staleCoupleId = stale.data().coupleId;
      if (staleCoupleId) {
        batch.set(db.collection('couples').doc(staleCoupleId), { status: 'CANCELLED' }, { merge: true });
      }
    }

    // 3. Store invite record in invites/{code}
    const inviteRef = db.collection('invites').doc(code);
    batch.set(inviteRef, {
      code,
      coupleId,
      createdBy: callerUid,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
      expiresAt: expiresAtTimestamp,
      status: 'PENDING',
    });

    // 4. Create couples/{coupleId} with caller as initial member
    // ONLY server writes to couples/{coupleId}.members
    const coupleRef = db.collection('couples').doc(coupleId);
    batch.set(coupleRef, {
      id: coupleId,
      members: [callerUid],
      status: 'INVITING',
      inviteCode: code,
      createdBy: callerUid,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
      expiresAt: expiresAtTimestamp,
    });

    // 5. Update caller's user record
    const userRef = db.collection('users').doc(callerUid);
    batch.set(
      userRef,
      {
        uid: callerUid,
        coupleId: coupleId,
        status: 'INVITING',
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    await batch.commit();

    return {
      success: true,
      coupleId,
      inviteCode: code,
      expiresAt: expiresAtMillis,
      inviteUrl: `https://couplefit.app/invite/${code}`,
    };
  } catch (error: any) {
    console.error('Error in createInvite:', error);
    if (error instanceof functions.https.HttpsError) throw error;
    throw new functions.https.HttpsError('internal', error.message || 'Internal error');
  }
});

/**
 * =========================================================================
 * 2. CALLABLE: redeemInvite
 * Validates the 6-character code, verifies it is not expired, checks
 * that the couple has < 2 members, and atomically adds caller to members.
 * Enforces maximum 2 members per couple.
 * =========================================================================
 */
export const redeemInvite = functions.https.onCall(async (data, context) => {
  if (!context.auth) {
    throw new functions.https.HttpsError(
      'unauthenticated',
      'User must be authenticated to redeem an invite code.'
    );
  }

  const callerUid = context.auth.uid;
  const inputCode = data?.code;

  if (!inputCode || typeof inputCode !== 'string' || inputCode.trim().length !== 6) {
    throw new functions.https.HttpsError(
      'invalid-argument',
      'A valid 6-character invite code is required.'
    );
  }

  const code = inputCode.trim().toUpperCase();
  if (!/^\d{6}$/.test(code)) {
    throw new functions.https.HttpsError('invalid-argument', 'Invite codes are 6 digits.');
  }

  // A 6-digit code is the only secret protecting a couple, so guessing must be expensive.
  await consumeRateLimit(`redeem_${callerUid}`, REDEEM_MAX_ATTEMPTS, REDEEM_WINDOW_MS);

  return db.runTransaction(async (transaction) => {
    // 1. Fetch invite document
    const inviteRef = db.collection('invites').doc(code);
    const inviteDoc = await transaction.get(inviteRef);

    if (!inviteDoc.exists) {
      throw new functions.https.HttpsError('not-found', 'Invalid invite code.');
    }

    const inviteData = inviteDoc.data()!;

    // 2. Check if already redeemed
    if (inviteData.status !== 'PENDING') {
      throw new functions.https.HttpsError(
        'failed-precondition',
        'This invite code has already been redeemed.'
      );
    }

    // 3. Check expiration (24 hours limit)
    const expiresAt = inviteData.expiresAt.toMillis();
    if (Date.now() > expiresAt) {
      throw new functions.https.HttpsError(
        'failed-precondition',
        'This invite code has expired. Please ask your partner to generate a new invite.'
      );
    }

    const coupleId = inviteData.coupleId;
    const creatorUid = inviteData.createdBy;

    // 4. Cannot join your own invite
    if (callerUid === creatorUid) {
      throw new functions.https.HttpsError(
        'invalid-argument',
        'You cannot redeem your own invite code.'
      );
    }

    // 5. Fetch couple document
    const coupleRef = db.collection('couples').doc(coupleId);
    const coupleDoc = await transaction.get(coupleRef);

    if (!coupleDoc.exists) {
      throw new functions.https.HttpsError(
        'not-found',
        'The couple group associated with this invite no longer exists.'
      );
    }

    const coupleData = coupleDoc.data()!;
    const currentMembers: string[] = coupleData.members || [];

    // 6. Enforce MAX 2 members strictly on the server: a third user cannot join
    if (currentMembers.length >= 2) {
      throw new functions.https.HttpsError(
        'failed-precondition',
        'This couple already has the maximum of 2 members. A third user cannot join.'
      );
    }

    if (coupleData.status !== 'INVITING') {
      throw new functions.https.HttpsError('failed-precondition', 'This invite is no longer active.');
    }

    // 7. Neither side may already be linked to someone else
    const callerUserRef = db.collection('users').doc(callerUid);
    const creatorUserRef = db.collection('users').doc(creatorUid);
    const [callerUserDoc, creatorUserDoc] = await Promise.all([
      transaction.get(callerUserRef),
      transaction.get(creatorUserRef),
    ]);
    if (callerUserDoc.exists && callerUserDoc.data()?.partnerId) {
      throw new functions.https.HttpsError(
        'failed-precondition',
        'You are already linked to another partner. Please unlink first.'
      );
    }
    if (creatorUserDoc.exists && creatorUserDoc.data()?.partnerId) {
      throw new functions.https.HttpsError(
        'failed-precondition',
        'Your partner has already linked with someone else. Ask them for a new invite.'
      );
    }

    // The redeemer may have an invite of their own waiting; it must not stay redeemable once
    // they are linked (all reads happen before the first write in a transaction).
    const callerPending = await transaction.get(
      db.collection('invites').where('createdBy', '==', callerUid).where('status', '==', 'PENDING')
    );
    for (const stale of callerPending.docs) {
      transaction.update(stale.ref, { status: 'REPLACED', replacedAt: admin.firestore.FieldValue.serverTimestamp() });
      const staleCoupleId = stale.data().coupleId;
      if (staleCoupleId && staleCoupleId !== coupleId) {
        transaction.set(db.collection('couples').doc(staleCoupleId), { status: 'CANCELLED' }, { merge: true });
      }
    }

    // 8. Atomic transaction execution:
    // Update couple members to [creatorUid, callerUid]
    const updatedMembers = [creatorUid, callerUid];
    transaction.update(coupleRef, {
      members: updatedMembers,
      status: 'LINKED',
      linkedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    // Mark invite redeemed
    transaction.update(inviteRef, {
      status: 'REDEEMED',
      redeemedBy: callerUid,
      redeemedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    // Update both user profiles with coupleId and partnerId
    transaction.set(
      callerUserRef,
      {
        uid: callerUid,
        coupleId: coupleId,
        partnerId: creatorUid,
        status: 'LINKED',
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    transaction.set(
      creatorUserRef,
      {
        uid: creatorUid,
        coupleId: coupleId,
        partnerId: callerUid,
        status: 'LINKED',
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    return {
      success: true,
      coupleId,
      partnerId: creatorUid,
      message: 'Successfully linked with your partner!',
    };
  });
});

/**
 * =========================================================================
 * 3. CALLABLE: unlinkCouple
 * Atomically severs the link between partners and resets their status.
 * =========================================================================
 */
export const unlinkCouple = functions.https.onCall(async (data, context) => {
  if (!context.auth) {
    throw new functions.https.HttpsError(
      'unauthenticated',
      'User must be authenticated to unlink.'
    );
  }

  const callerUid = context.auth.uid;
  const callerUserRef = db.collection('users').doc(callerUid);

  return db.runTransaction(async (transaction) => {
    const callerDoc = await transaction.get(callerUserRef);
    if (!callerDoc.exists) {
      return { success: true, message: 'User profile not found.' };
    }

    const { coupleId } = callerDoc.data()!;
    if (!coupleId) {
      return { success: true, message: 'No active couple link found.' };
    }

    const coupleRef = db.collection('couples').doc(coupleId);
    const coupleDoc = await transaction.get(coupleRef);
    const members: string[] = coupleDoc.exists ? coupleDoc.data()?.members || [] : [];
    const isMember = members.includes(callerUid);
    const partnerUid = isMember ? members.find((m) => m !== callerUid) : undefined;
    const partnerRef = partnerUid ? db.collection('users').doc(partnerUid) : null;
    const partnerDoc = partnerRef ? await transaction.get(partnerRef) : null;

    const cleared = {
      coupleId: null,
      partnerId: null,
      status: 'UNLINKED',
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    };
    transaction.update(callerUserRef, cleared);

    // Only touch the partner and couple when the caller really belongs to that couple.
    if (isMember) {
      if (partnerRef && partnerDoc?.exists && partnerDoc.data()?.coupleId === coupleId) {
        transaction.update(partnerRef, cleared);
      }
      transaction.update(coupleRef, {
        status: 'UNLINKED',
        unlinkedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    }

    return { success: true, status: 'UNLINKED' };
  });
});

/**
 * =========================================================================
 * 3b. CALLABLE: deleteUserData
 * Complete GDPR/CCPA & Google Play User Data Deletion compliance.
 * Permanently removes user's profile, health aggregates, nudges, and unlinks.
 * =========================================================================
 */
export const deleteUserData = functions.https.onCall(async (data, context) => {
  if (!context.auth) {
    throw new functions.https.HttpsError(
      'unauthenticated',
      'User must be authenticated to delete data.'
    );
  }

  const callerUid = context.auth.uid;
  const userRef = db.collection('users').doc(callerUid);
  const userDoc = await userRef.get();
  const coupleId: string | undefined = userDoc.data()?.coupleId;
  const writer = db.bulkWriter();

  if (coupleId) {
    const coupleRef = db.collection('couples').doc(coupleId);
    const coupleDoc = await coupleRef.get();
    const members: string[] = coupleDoc.data()?.members || [];

    if (members.includes(callerUid)) {
      writer.update(coupleRef, {
        members: admin.firestore.FieldValue.arrayRemove(callerUid),
        status: 'UNLINKED',
        unlinkedAt: admin.firestore.FieldValue.serverTimestamp(),
      });

      const partnerUid = members.find((m) => m !== callerUid);
      if (partnerUid) {
        const partnerRef = db.collection('users').doc(partnerUid);
        const partnerDoc = await partnerRef.get();
        if (partnerDoc.data()?.coupleId === coupleId) {
          writer.update(partnerRef, {
            partnerId: null,
            coupleId: null,
            status: 'UNLINKED',
            updatedAt: admin.firestore.FieldValue.serverTimestamp(),
          });
          const fcmToken = partnerDoc.data()?.fcmToken;
          if (fcmToken) {
            try {
              await admin.messaging().send({
                token: fcmToken,
                notification: {
                  title: 'Couple link ended',
                  body: 'Your partner deleted their account and unlinked.',
                },
              });
            } catch (e) {
              console.warn('Failed to notify partner during deletion', e);
            }
          }
        }
      }

    }
  }

  // Health aggregates and nudges the caller wrote into ANY couple space, including couples they
  // left earlier (unlinking keeps those docs). Collection-group queries need the COLLECTION_GROUP
  // field overrides declared in firestore.indexes.json.
  const [dailySnap, nudgesSnap, invitesSnap] = await Promise.all([
    db.collectionGroup('daily').where('userId', '==', callerUid).get(),
    db.collectionGroup('nudges').where('senderUid', '==', callerUid).get(),
    db.collection('invites').where('createdBy', '==', callerUid).get(),
  ]);
  dailySnap.docs.forEach((d) => writer.delete(d.ref));
  nudgesSnap.docs.forEach((d) => writer.delete(d.ref));
  invitesSnap.docs.forEach((d) => writer.delete(d.ref));
  writer.delete(db.collection('rateLimits').doc(`redeem_${callerUid}`));
  await writer.close();

  // Profile plus every subcollection under it (sharedView).
  await db.recursiveDelete(userRef);

  return { success: true, message: 'All user data permanently deleted.' };
});

/**
 * =========================================================================
 * 4. FIRESTORE TRIGGER: onDailyAggregateWritten (onDailyAggregateUpdated)
 * Detects goal crossings (e.g., rings closed, 10k steps, 15k steps, 30 active mins,
 * 500 calories) and notifies the partner via FCM, once per day per milestone.
 * Also evaluates active couple challenges and milestone history.
 * Document: couples/{coupleId}/daily/{docId}
 * =========================================================================
 */
export const onDailyAggregateUpdated = functions.firestore
  .document('couples/{coupleId}/daily/{docId}')
  .onWrite(async (change, context) => {
    if (!change.after.exists) return null;

    const coupleId = context.params.coupleId;
    const docId = context.params.docId;
    const beforeData = change.before.exists ? change.before.data()! : {};
    const afterData = change.after.data()!;

    // docId is formatted as {uid}_{date}
    const parts = docId.split('_');
    if (parts.length < 2) return null;
    const userUid = afterData.userId || parts[0];
    const dateStr = afterData.dateStr || parts.slice(1).join('_');

    // Avoid self-triggering loops if only notifiedMilestones or metadata changed
    const beforeSteps = Number(beforeData.steps || 0);
    const afterSteps = Number(afterData.steps || 0);
    const beforeActive = Number(beforeData.activeMinutes || 0);
    const afterActive = Number(afterData.activeMinutes || 0);
    const beforeCalories = Number(beforeData.calories || 0);
    const afterCalories = Number(afterData.calories || 0);

    const metricsChanged =
      beforeSteps !== afterSteps ||
      beforeActive !== afterActive ||
      beforeCalories !== afterCalories;

    // This trigger writes notifiedMilestones back onto the same doc, which fires it again.
    // Milestones and scoring only depend on metric changes, so that echo can stop here.
    if (change.before.exists && !metricsChanged) return null;

    try {
      const coupleDoc = await db.collection('couples').doc(coupleId).get();
      if (!coupleDoc.exists) return null;

      const members: string[] = coupleDoc.data()?.members || [];
      if (members.length < 2 || coupleDoc.data()?.status !== 'LINKED') return null;
      // Rules already restrict writers, but never notify a couple about a non-member's doc.
      if (!members.includes(userUid) || !docId.startsWith(`${userUid}_`)) return null;

      const partnerUid = members.find((m) => m !== userUid);

      // -----------------------------------------------------------------------
      // A. DETECT GOAL CROSSINGS (Once per day per milestone)
      // -----------------------------------------------------------------------
      const notifiedMilestones: Record<string, any> = afterData.notifiedMilestones || {};
      const newMilestonesToNotify: Array<{
        key: string;
        title: string;
        body: string;
        type: string;
      }> = [];

      // Fetch user's display name for personalization
      let userName = 'Your partner';
      try {
        const userDoc = await db.collection('users').doc(userUid).get();
        if (userDoc.exists && userDoc.data()?.displayName) {
          userName = userDoc.data()!.displayName;
        }
      } catch (e) {
        console.warn('Could not fetch user displayName', e);
      }

      // 1. Step Goal: 10,000 steps
      if (beforeSteps < 10000 && afterSteps >= 10000 && !notifiedMilestones['STEP_GOAL_10K']) {
        newMilestonesToNotify.push({
          key: 'STEP_GOAL_10K',
          title: '🎉 10,000 Steps Reached!',
          body: `${userName} just crushed 10,000 steps today!`,
          type: 'STEPS_10K',
        });
      }

      // 2. High Step Goal: 15,000 steps
      if (beforeSteps < 15000 && afterSteps >= 15000 && !notifiedMilestones['STEP_GOAL_15K']) {
        newMilestonesToNotify.push({
          key: 'STEP_GOAL_15K',
          title: '🔥 15,000 Steps Milestone!',
          body: `${userName} reached 15,000 steps today! Blazing speed!`,
          type: 'STEPS_15K',
        });
      }

      // 3. Active Minutes: 30 minutes
      if (beforeActive < 30 && afterActive >= 30 && !notifiedMilestones['ACTIVE_MINUTES_30']) {
        newMilestonesToNotify.push({
          key: 'ACTIVE_MINUTES_30',
          title: '⚡ 30 Active Minutes!',
          body: `${userName} reached their 30 active minutes goal!`,
          type: 'ACTIVE_30',
        });
      }

      // 4. Calorie Burn: 500 calories
      if (beforeCalories < 500 && afterCalories >= 500 && !notifiedMilestones['CALORIES_500']) {
        newMilestonesToNotify.push({
          key: 'CALORIES_500',
          title: '💥 500 Calories Burned!',
          body: `${userName} just burned 500 active calories!`,
          type: 'CALORIES_500',
        });
      }

      // 5. Triple Crown: All 3 activity rings closed
      const wasAllClosed = beforeSteps >= 10000 && beforeActive >= 30 && beforeCalories >= 500;
      const isAllClosed = afterSteps >= 10000 && afterActive >= 30 && afterCalories >= 500;
      if (!wasAllClosed && isAllClosed && !notifiedMilestones['RINGS_CLOSED']) {
        newMilestonesToNotify.push({
          key: 'RINGS_CLOSED',
          title: '🏆 All Activity Rings Closed!',
          body: `${userName} closed all 3 activity rings today! A complete sweep!`,
          type: 'ALL_RINGS_CLOSED',
        });
      }

      // If any milestones were newly crossed, send push notification and record in notifiedMilestones
      if (newMilestonesToNotify.length > 0 && partnerUid) {
        let partnerFcmToken: string | null = null;
        try {
          const partnerDoc = await db.collection('users').doc(partnerUid).get();
          partnerFcmToken = partnerDoc.data()?.fcmToken || null;
        } catch (e) {
          console.warn('Could not fetch partner FCM token', e);
        }

        const milestoneUpdates: Record<string, any> = {};
        const milestoneBatch = db.batch();

        for (const m of newMilestonesToNotify) {
          milestoneUpdates[`notifiedMilestones.${m.key}`] = admin.firestore.FieldValue.serverTimestamp();

          // Also save milestone celebration record for couple feed/history
          const milestoneDocId = `${dateStr}_${userUid}_${m.key}`;
          const milestoneDocRef = db.collection('couples').doc(coupleId)
            .collection('milestones').doc(milestoneDocId);
          milestoneBatch.set(
            milestoneDocRef,
            {
              id: milestoneDocId,
              userId: userUid,
              partnerId: partnerUid,
              dateStr,
              milestoneKey: m.key,
              type: m.type,
              title: m.title,
              body: m.body,
              achievedAt: admin.firestore.FieldValue.serverTimestamp(),
            },
            { merge: true }
          );

          if (partnerFcmToken) {
            try {
              await admin.messaging().send({
                token: partnerFcmToken,
                notification: {
                  title: m.title,
                  body: m.body,
                },
                android: {
                  priority: 'high',
                  notification: {
                    channelId: 'channel_milestones',
                    icon: 'ic_notification',
                    color: '#A6CFB8',
                    sound: 'default',
                  },
                },
                data: {
                  type: 'MILESTONE',
                  coupleId,
                  userUid,
                  dateStr,
                  milestoneKey: m.key,
                },
              });
              console.log(`[FCM] Sent milestone ${m.key} notification to partner ${partnerUid}`);
            } catch (fcmErr) {
              console.error(`[FCM] Failed to send milestone notification:`, fcmErr);
            }
          }
        }

        // Atomically flag milestones on daily doc to prevent any duplicate notifications
        milestoneBatch.update(change.after.ref, milestoneUpdates);
        await milestoneBatch.commit();
      }

      // -----------------------------------------------------------------------
      // B. SCORE ACTIVE COUPLE CHALLENGES
      // -----------------------------------------------------------------------
      if (!metricsChanged) return null;

      await evaluateCoupleChallenges(coupleId, members);

      // Read both members' daily docs for dateStr
      const [docUserA, docUserB] = await Promise.all([
        db.collection('couples').doc(coupleId).collection('daily').doc(`${members[0]}_${dateStr}`).get(),
        db.collection('couples').doc(coupleId).collection('daily').doc(`${members[1]}_${dateStr}`).get(),
      ]);
      const combinedSteps = Number(docUserA.data()?.steps || 0) + Number(docUserB.data()?.steps || 0);

      // Combined 20k Steps Milestone
      if (combinedSteps >= 20000) {
        const combinedMilestoneId = `steps_20k_${dateStr}`;
        const milestoneRef = db.collection('couples').doc(coupleId)
          .collection('milestones').doc(combinedMilestoneId);
        await milestoneRef.set(
          {
            id: combinedMilestoneId,
            type: 'COMBINED_STEPS',
            threshold: 20000,
            achievedAt: admin.firestore.FieldValue.serverTimestamp(),
            title: '20,000 Combined Steps',
            celebratoryMessage: 'Crushed 20,000 steps together today! 🚀',
          },
          { merge: true }
        );
      }

      return null;
    } catch (e) {
      console.error('Error in onDailyAggregateUpdated:', e);
      return null;
    }
  });

/**
 * =========================================================================
 * 5. FIRESTORE TRIGGER: onNudgeCreated (onDocumentCreated on couples/{cid}/nudges/{nid})
 * Sends a push notification to the partner with server-side rate limit enforcement.
 * Rate limit: Enforced in the function, not the client (60s cooldown per sender).
 * =========================================================================
 */
const NUDGE_COOLDOWN_SECONDS = 60;

/** Seconds the sender still has to wait (0 = may send now). */
export function nudgeCooldownRemaining(lastSentAtMs: number, nowMs: number): number {
  const elapsed = (nowMs - lastSentAtMs) / 1000;
  return elapsed >= NUDGE_COOLDOWN_SECONDS ? 0 : Math.ceil(NUDGE_COOLDOWN_SECONDS - elapsed);
}

export const onNudgeCreated = functions.firestore
  .document('couples/{coupleId}/nudges/{nudgeId}')
  .onCreate(async (snap, context) => {
    const coupleId = context.params.coupleId;
    const nudgeId = context.params.nudgeId;
    const nudge = snap.data();
    if (!nudge) return null;

    const senderUid = nudge.senderUid;
    if (!senderUid) {
      console.warn(`[Nudge] Missing senderUid in nudge ${nudgeId}`);
      return null;
    }

    try {
      // 1. Only members of a linked couple can nudge, and only their partner.
      const coupleDoc = await db.collection('couples').doc(coupleId).get();
      const members: string[] = coupleDoc.data()?.members || [];
      if (coupleDoc.data()?.status !== 'LINKED' || !members.includes(senderUid)) {
        await snap.ref.update({
          status: 'FAILED',
          reason: 'Sender is not in a linked couple.',
          processedAt: admin.firestore.FieldValue.serverTimestamp(),
        });
        return null;
      }

      // 2. Server-side cooldown. A per-sender state doc updated in a transaction makes two nudges
      // created in the same instant race safely, and needs no composite index (the old
      // senderUid+status+createdAt query failed outright without one, so no nudge was delivered).
      const stateRef = db.collection('couples').doc(coupleId).collection('nudgeState').doc(senderUid);
      const waitRemaining = await db.runTransaction(async (tx) => {
        const state = await tx.get(stateRef);
        const last: number = state.data()?.lastSentAt?.toMillis?.() ?? 0;
        const wait = nudgeCooldownRemaining(last, Date.now());
        if (wait === 0) tx.set(stateRef, { lastSentAt: admin.firestore.FieldValue.serverTimestamp() }, { merge: true });
        return wait;
      });
      if (waitRemaining > 0) {
        console.warn(`[Nudge Rate Limit] Sender ${senderUid} throttled. Must wait ${waitRemaining}s.`);
        await snap.ref.update({
          status: 'RATE_LIMITED',
          reason: `Please wait ${waitRemaining}s before sending another nudge.`,
          processedAt: admin.firestore.FieldValue.serverTimestamp(),
        });
        return null;
      }

      // 3. The recipient is always the other member, whatever the client claimed.
      const recipientUid = members.find((m) => m !== senderUid);

      if (!recipientUid) {
        console.warn(`[Nudge] No recipient partner found for nudge ${nudgeId}`);
        await snap.ref.update({
          status: 'FAILED',
          reason: 'No recipient partner linked.',
          processedAt: admin.firestore.FieldValue.serverTimestamp(),
        });
        return null;
      }

      // 3. Fetch recipient's FCM token
      const recipientDoc = await db.collection('users').doc(recipientUid).get();
      const fcmToken = recipientDoc.data()?.fcmToken;

      const senderName = nudge.senderName || 'Your partner';
      const notificationTitle = `${senderName} sent you a nudge! ❤️`;
      const notificationBody = nudge.message || "Time to get active and close your rings! 🏃";

      if (fcmToken) {
        try {
          await admin.messaging().send({
            token: fcmToken,
            notification: {
              title: notificationTitle,
              body: notificationBody,
            },
            android: {
              priority: 'high',
              notification: {
                channelId: 'channel_nudges',
                icon: 'ic_notification',
                color: '#DC308F',
                sound: 'default',
              },
            },
            data: {
              type: 'NUDGE',
              coupleId,
              nudgeId,
              senderUid,
              message: notificationBody,
            },
          });
          console.log(`[FCM] Successfully delivered nudge ${nudgeId} to ${recipientUid}`);
        } catch (fcmErr) {
          console.error(`[FCM] Error sending nudge message:`, fcmErr);
        }
      } else {
        console.warn(`[Nudge] Recipient ${recipientUid} has no registered fcmToken.`);
      }

      // 4. Mark nudge as SENT
      await snap.ref.update({
        status: 'SENT',
        processedAt: admin.firestore.FieldValue.serverTimestamp(),
      });

      return null;
    } catch (e) {
      console.error(`Error processing nudge ${nudgeId}:`, e);
      return null;
    }
  });

// NOTE: the old aliases `onCriticalAlertCreated` and `onDailyAggregateWritten` were removed.
// Every exported name deploys as its own function, so each alias registered a second trigger on
// the same documents and every nudge / milestone push was delivered twice. The next deploy will
// offer to delete the two orphaned functions; accept it.

/**
 * =========================================================================
 * 6. SCHEDULED CLOUD FUNCTION: evaluateChallengesScheduled (Phase 5)
 * Runs periodically to score all active couple challenges from daily docs
 * (steps race, active-minutes streak), updates side-by-side progress, and declares winners.
 * =========================================================================
 */
type DailyInfo = { date: string; steps: number; activeMinutes: number };

/**
 * Pure scoring for one challenge. STEPS_RACE and TOTAL_STEPS both mean cumulative steps inside
 * the challenge window; ACTIVE_MINUTES_STREAK is the longest run of days with >= 30 active minutes.
 */
export function scoreChallenge(
  ch: { type?: string; goal?: number; targetValue?: number; start?: string; startDate?: string; end?: string; endDate?: string },
  members: [string, string],
  daily: Array<DailyInfo & { uid: string }>,
  todayStr: string
): { progress: [number, number]; completed: boolean; winnerId: string | null } {
  const type = ch.type || 'STEPS_RACE';
  const goal = Number(ch.goal ?? ch.targetValue ?? (type === 'ACTIVE_MINUTES_STREAK' ? 7 : 50000));
  const startDate = ch.start || ch.startDate || '';
  const endDate = ch.end || ch.endDate || '';
  const inWindow = daily.filter((d) => (!startDate || d.date >= startDate) && (!endDate || d.date <= endDate));

  const score = (uid: string): number => {
    const docs = inWindow.filter((d) => d.uid === uid).sort((a, b) => a.date.localeCompare(b.date));
    if (type === 'ACTIVE_MINUTES_STREAK') {
      let run = 0;
      let best = 0;
      for (const d of docs) {
        run = d.activeMinutes >= 30 ? run + 1 : 0;
        best = Math.max(best, run);
      }
      return best;
    }
    return docs.reduce((acc, d) => acc + d.steps, 0);
  };

  const progress: [number, number] = [score(members[0]), score(members[1])];
  const completed = progress[0] >= goal || progress[1] >= goal || (!!endDate && todayStr > endDate);
  let winnerId: string | null = null;
  if (completed) {
    winnerId = progress[0] > progress[1] ? members[0] : progress[1] > progress[0] ? members[1] : 'TIE';
  }
  return { progress, completed, winnerId };
}

/** Scores every ACTIVE challenge of one couple and notifies both members when one finishes. */
export async function evaluateCoupleChallenges(coupleId: string, members: string[]): Promise<number> {
  if (members.length < 2) return 0;
  const pair: [string, string] = [members[0], members[1]];
  const coupleRef = db.collection('couples').doc(coupleId);
  const challengesSnap = await coupleRef.collection('challenges').where('status', '==', 'ACTIVE').get();
  if (challengesSnap.empty) return 0;

  // Read only the days some active challenge can count. Every challenge with a start date
  // bounds the query; one without a start date needs the full history.
  const starts = challengesSnap.docs.map((c) => (c.data().start || c.data().startDate || '') as string);
  const earliest = starts.every((s) => s) ? starts.reduce((a, b) => (a < b ? a : b)) : '';
  const dailyQuery = earliest
    ? coupleRef.collection('daily').where('dateStr', '>=', earliest)
    : coupleRef.collection('daily');
  const dailySnap = await dailyQuery.get();
  const daily = dailySnap.docs.map((d) => {
    const data = d.data();
    const parts = d.id.split('_');
    return {
      uid: data.userId || parts[0],
      date: data.dateStr || parts.slice(1).join('_'),
      steps: Number(data.steps || 0),
      activeMinutes: Number(data.activeMinutes || 0),
    };
  });
  const todayStr = new Date().toISOString().split('T')[0];

  for (const chDoc of challengesSnap.docs) {
    const ch = chDoc.data();
    const { progress, completed, winnerId } = scoreChallenge(ch, pair, daily, todayStr);
    const update: Record<string, any> = {
      [`progress.${pair[0]}`]: progress[0],
      [`progress.${pair[1]}`]: progress[1],
      lastEvaluatedAt: admin.firestore.FieldValue.serverTimestamp(),
    };
    if (completed) {
      update.status = 'COMPLETED';
      update.winnerUserId = winnerId;
      update.completedAt = admin.firestore.FieldValue.serverTimestamp();
    }
    await chDoc.ref.update(update);

    if (completed) {
      const label = ch.type === 'ACTIVE_MINUTES_STREAK' ? 'Active Streak' : 'Steps Race';
      for (const uid of pair) {
        try {
          const fcmToken = (await db.collection('users').doc(uid).get()).data()?.fcmToken;
          if (!fcmToken) continue;
          const outcome = winnerId === uid ? 'You won' : winnerId === 'TIE' ? "It's a tie in" : 'Your partner won';
          await admin.messaging().send({
            token: fcmToken,
            notification: { title: 'Challenge finished', body: `${outcome} the ${label} challenge.` },
            android: { priority: 'high', notification: { channelId: 'channel_milestones', icon: 'ic_notification', color: '#A6CFB8' } },
          });
        } catch (e) {
          console.error('Failed to notify challenge completion', e);
        }
      }
    }
  }
  return challengesSnap.size;
}

export async function runChallengeEvaluation() {
  const couplesSnap = await db.collection('couples').where('status', '==', 'LINKED').get();
  let totalEvaluated = 0;
  for (const coupleDoc of couplesSnap.docs) {
    totalEvaluated += await evaluateCoupleChallenges(coupleDoc.id, coupleDoc.data()?.members || []);
  }
  return { success: true, evaluated: totalEvaluated };
}

export const evaluateChallengesScheduled = functions.pubsub
  .schedule('every 1 hours')
  .onRun(async () => {
    return await runChallengeEvaluation();
  });

/** On-demand refresh of the caller's own couple only. */
export const evaluateChallengesNow = functions.https.onCall(async (data, context) => {
  if (!context.auth) {
    throw new functions.https.HttpsError('unauthenticated', 'Sign in to refresh challenges.');
  }
  const coupleId = (await db.collection('users').doc(context.auth.uid).get()).data()?.coupleId;
  if (!coupleId) return { success: true, evaluated: 0 };
  const coupleDoc = await db.collection('couples').doc(coupleId).get();
  const members: string[] = coupleDoc.data()?.members || [];
  if (coupleDoc.data()?.status !== 'LINKED' || !members.includes(context.auth.uid)) {
    throw new functions.https.HttpsError('permission-denied', 'You are not in a linked couple.');
  }
  return { success: true, evaluated: await evaluateCoupleChallenges(coupleId, members) };
});

