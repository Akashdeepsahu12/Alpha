import { expect } from 'chai';
import { generateInviteCode, scoreChallenge } from '../src/index';

const A = 'alice';
const B = 'bob';
const day = (uid: string, date: string, steps: number, activeMinutes = 0) => ({ uid, date, steps, activeMinutes });

describe('scoreChallenge', () => {
  it('treats STEPS_RACE and TOTAL_STEPS the same: cumulative steps in the window', () => {
    const daily = [day(A, '2026-11-01', 9000), day(A, '2026-11-02', 9000), day(B, '2026-11-01', 12000), day(A, '2026-10-31', 99999)];
    for (const type of ['STEPS_RACE', 'TOTAL_STEPS']) {
      const r = scoreChallenge({ type, goal: 50000, start: '2026-11-01', end: '2026-11-07' }, [A, B], daily, '2026-11-03');
      expect(r.progress).to.deep.equal([18000, 12000]);
      expect(r.completed).to.equal(false);
      expect(r.winnerId).to.equal(null);
    }
  });

  it('a single big day no longer completes a 50k race', () => {
    const r = scoreChallenge({ type: 'TOTAL_STEPS', targetValue: 50000 }, [A, B], [day(A, '2026-11-01', 12000)], '2026-11-01');
    expect(r.completed).to.equal(false);
  });

  it('completes on goal and names the leader', () => {
    const r = scoreChallenge({ type: 'STEPS_RACE', goal: 20000 }, [A, B], [day(A, '2026-11-01', 21000), day(B, '2026-11-01', 5000)], '2026-11-01');
    expect(r).to.deep.equal({ progress: [21000, 5000], completed: true, winnerId: A });
  });

  it('completes after the end date and reports a tie', () => {
    const r = scoreChallenge({ type: 'STEPS_RACE', goal: 50000, end: '2026-11-02' }, [A, B], [day(A, '2026-11-01', 100), day(B, '2026-11-02', 100)], '2026-11-03');
    expect(r.completed).to.equal(true);
    expect(r.winnerId).to.equal('TIE');
  });

  it('scores the longest 30-minute active streak', () => {
    const daily = [day(A, '2026-11-01', 0, 30), day(A, '2026-11-02', 0, 45), day(A, '2026-11-03', 0, 10), day(A, '2026-11-04', 0, 31), day(B, '2026-11-01', 0, 60)];
    const r = scoreChallenge({ type: 'ACTIVE_MINUTES_STREAK', goal: 7 }, [A, B], daily, '2026-11-04');
    expect(r.progress).to.deep.equal([2, 1]);
  });
});

describe('generateInviteCode', () => {
  it('always yields six digits without a leading zero', () => {
    for (let i = 0; i < 2000; i++) {
      expect(generateInviteCode()).to.match(/^[1-9]\d{5}$/);
    }
  });
});

import { nextRateWindow, nudgeCooldownRemaining } from '../src/index';

describe('nextRateWindow (redeemInvite brute-force limiter)', () => {
  const HOUR = 60 * 60 * 1000;
  it('opens a fresh window on first use and after expiry', () => {
    expect(nextRateWindow(null, 10, HOUR, 1000)).to.deep.equal({ window: { windowStart: 1000, count: 1 }, blockedForMs: 0 });
    expect(nextRateWindow({ windowStart: 0, count: 10 }, 10, HOUR, HOUR)).to.deep.equal({ window: { windowStart: HOUR, count: 1 }, blockedForMs: 0 });
  });
  it('counts attempts inside the window', () => {
    expect(nextRateWindow({ windowStart: 0, count: 3 }, 10, HOUR, 5000).window.count).to.equal(4);
  });
  it('blocks the 11th attempt and reports the time left', () => {
    const d = nextRateWindow({ windowStart: 0, count: 10 }, 10, HOUR, 20 * 60 * 1000);
    expect(d.blockedForMs).to.equal(40 * 60 * 1000);
    expect(d.window.count).to.equal(10);
  });
});

describe('nudgeCooldownRemaining', () => {
  it('allows the first nudge and one sent after 60s', () => {
    expect(nudgeCooldownRemaining(0, 1_000_000)).to.equal(0);
    expect(nudgeCooldownRemaining(1_000_000, 1_060_000)).to.equal(0);
  });
  it('rounds the remaining wait up to whole seconds', () => {
    expect(nudgeCooldownRemaining(1_000_000, 1_000_500)).to.equal(60);
    expect(nudgeCooldownRemaining(1_000_000, 1_059_001)).to.equal(1);
  });
});
