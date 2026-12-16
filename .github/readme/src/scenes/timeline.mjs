// Releases and roadmap: the shipped line redraws from 2.0.0 to today, the current release
// beats, the road ahead marches toward "next", and the planned items light up in turn.
import { Svg, F, C, RELEASE, frame, kicker, windowKeyframes, r1, EASE_IN_OUT } from '../kit.mjs';

// Shipped releases (Documentation/PLAN.md, section 2) and the planned work from
// Documentation/TASKS.md (SET-FAKE-02, TROPHY-01).
export const RELEASES = [
  ['2.0.0', 'OCT 22', 'Live couple sync'],
  ['2.0.1', 'OCT 22', 'First public APK'],
  ['2.0.2', 'DEC 2', 'Sign-in fixed'],
  ['2.0.3', 'DEC 2', 'Honest by default'],
  ['2.1.0', 'DEC 10', 'In-app updates'],
  [RELEASE.version, 'DEC 17', 'Simpler pairing'],
];
export const PLANNED = ['Biometric app lock', 'Notification settings', 'Imperial units', 'Data export', 'Trophies', 'Sync cadence'];

export function timeline() {
  const W = 1200;
  const H = 400;
  const doc = new Svg(W, H, {
    title: 'Releases and roadmap',
    label:
      'Releases and roadmap: ' +
      RELEASES.map(([v, d, s]) => `${v} on ${d.toLowerCase()}, ${s.toLowerCase()}`).join('; ') +
      `. Planned, not yet in the app: ${PLANNED.join(', ').toLowerCase()}.`,
  });
  const fr = frame(doc, { rx: 28, flip: true });
  doc.add(kicker(doc, 'RELEASES & ROADMAP', { x: 56, y: 64 }));
  doc.add(doc.text(F.serif, 'Shipped, and what’s next.', { x: 1144, y: 66, size: 22, fill: C.soft, anchor: 'end' }));
  const center = 'transform-box:fill-box;transform-origin:center';

  const nodes = [...RELEASES, ['Next', 'PLANNED', 'Settings that work']];
  const lineY = 200;
  const x = (i) => 120 + (i * 960) / (nodes.length - 1); // spread across the card, however many nodes
  const now = RELEASES.length - 1;

  // ---- the line: shipped part redraws now and then; the future part marches ---------------------
  doc.style(
    '@keyframes grow{0%,70%{stroke-dashoffset:0;opacity:1}76%{stroke-dashoffset:0;opacity:0}76.1%{stroke-dashoffset:1;opacity:1}96%,100%{stroke-dashoffset:0;opacity:1}}',
    `.grow{stroke-dasharray:1;animation:grow 10s ${EASE_IN_OUT} infinite}`,
    '@keyframes march{to{stroke-dashoffset:-14}}',
    '.march{animation:march 1.1s linear infinite}',
    '@keyframes comet{to{stroke-dashoffset:-1}}',
    '.comet{stroke-dasharray:.08 .92;animation:comet 3.2s linear infinite}',
  );
  const past = `M${x(0)} ${lineY}H${x(now)}`;
  doc.add(
    `<path d="${past}" stroke="${C.cream}" stroke-opacity=".18" stroke-width="3" stroke-linecap="round"/>`,
    `<path class="grow" d="${past}" pathLength="1" stroke="${C.lime}" stroke-opacity=".75" stroke-width="3" stroke-linecap="round"/>`,
    `<path class="comet" d="${past}" pathLength="1" stroke="${C.cream}" stroke-width="3" stroke-linecap="round"/>`,
    `<path class="march" d="M${x(now) + 14} ${lineY}H${x(now + 1) - 14}" stroke="${C.cream}" stroke-opacity=".4" stroke-width="2.5" stroke-dasharray="6 8" stroke-linecap="round"/>`,
  );

  // ---- nodes --------------------------------------------------------------------------------------
  const halo = doc.uid('h');
  doc.def(`<radialGradient id="${halo}"><stop offset="0" stop-color="${C.lime}" stop-opacity=".6"/><stop offset="1" stop-color="${C.lime}" stop-opacity="0"/></radialGradient>`);
  doc.style(
    '@keyframes beat{0%,46%,100%{transform:scale(1)}8%{transform:scale(1.3)}17%{transform:scale(1)}26%{transform:scale(1.15)}}',
    `.beat{animation:beat 1.4s ease-in-out infinite;${center}}`,
    '@keyframes turn{to{transform:rotate(360deg)}}',
    `.turn{animation:turn 9s linear infinite;${center}}`,
  );
  nodes.forEach(([ver, date, line], i) => {
    const cx = x(i);
    const isNow = i === now;
    const isNext = i === nodes.length - 1;
    const verFill = isNow ? C.lime : isNext ? C.mute : C.cream;
    if (isNow) {
      doc.add(
        `<circle class="beat" cx="${cx}" cy="${lineY}" r="30" fill="url(#${halo})"/>`,
        `<circle cx="${cx}" cy="${lineY}" r="10" fill="${C.lime}"/>`,
      );
    } else if (isNext) {
      doc.add(`<circle class="turn" cx="${cx}" cy="${lineY}" r="10" fill="${C.ink}" stroke="${C.cream}" stroke-opacity=".6" stroke-width="2" stroke-dasharray="3.5 3.5"/>`);
    } else {
      doc.add(`<circle cx="${cx}" cy="${lineY}" r="7" fill="${C.cream}" opacity=".85"/>`);
    }
    const dateRun = isNow
      ? doc.runs(
          [
            { font: F.mono, str: `${date} · `, size: 11, fill: C.mute, tracking: 0.18 },
            { font: F.mono, str: 'NOW', size: 11, fill: C.lime, tracking: 0.18 },
          ],
          { x: cx, y: 126, anchor: 'middle' },
        ).svg
      : doc.text(F.mono, date, { x: cx, y: 126, size: 11, fill: C.mute, anchor: 'middle', tracking: 0.18 });
    doc.add(
      dateRun,
      doc.text(F.display, ver, { x: cx, y: 170, size: 34, fill: verFill, anchor: 'middle', tracking: -0.02 }),
      doc.text(F.serif, line, { x: cx, y: 248, size: 18, fill: isNow ? C.cream : C.soft, anchor: 'middle' }),
    );
  });

  // ---- planned items, lit one at a time ------------------------------------------------------------
  doc.add(doc.text(F.mono, 'PLANNED · NOT IN THE APP YET', { x: 600, y: 300, size: 11, fill: C.mute, anchor: 'middle', tracking: 0.2 }));
  const size = 11.5;
  const tr = 0.14;
  const widths = PLANNED.map((p) => doc.measure(F.mono, p.toUpperCase(), size, tr) + 28);
  const gap = 10;
  let cx = 600 - (widths.reduce((a, b) => a + b, 0) + gap * (PLANNED.length - 1)) / 2;
  const per = 1.5;
  const T = per * PLANNED.length;
  PLANNED.forEach((p, i) => {
    const name = `pl${i}`;
    doc.style(windowKeyframes(name, T, i * per, (i + 1) * per, { opacity: 1 }, { opacity: 0 }, 0.35), `.${name}{animation:${name} ${T}s linear infinite}`);
    const w = widths[i];
    const label = p.toUpperCase();
    doc.add(
      `<rect x="${r1(cx)}" y="318" width="${r1(w)}" height="32" rx="16" fill="${C.ink2}" stroke="${C.cream}" stroke-opacity=".12"/>`,
      doc.text(F.mono, label, { x: cx + w / 2, y: 338.5, size, fill: C.soft, anchor: 'middle', tracking: tr }),
      `<g class="${name}"${i ? ' opacity="0"' : ''}><rect x="${r1(cx)}" y="318" width="${r1(w)}" height="32" rx="16" fill="${C.lime}" fill-opacity=".1" stroke="${C.lime}" stroke-width="1.5"/>` +
        doc.text(F.mono, label, { x: cx + w / 2, y: 338.5, size, fill: C.lime, anchor: 'middle', tracking: tr }) +
        '</g>',
    );
    cx += w + gap;
  });

  doc.add(fr.border);
  return doc;
}
