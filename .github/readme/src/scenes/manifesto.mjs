// The idea, set as type: the leaderboard line gets struck through, the promise below ripples
// letter by letter, a heartbeat runs under "pulse", and a big dot-matrix 2 keeps time.
import { Svg, F, C, frame, kicker, dotMatrix, r1, EASE_IN_OUT } from '../kit.mjs';

export function manifesto() {
  const W = 1200;
  const H = 400;
  const doc = new Svg(W, H, {
    title: 'A shared daily pulse',
    label: 'Not a leaderboard against strangers. A shared daily pulse: two people, one number.',
  });
  const fr = frame(doc, { rx: 28, flip: true });
  const X = 72;
  const T = 8;
  doc.add(kicker(doc, 'THE IDEA', { x: X, y: 70 }));
  doc.add(doc.text(F.serif, 'Fitness, made for two.', { x: 1128, y: 72, size: 22, fill: C.soft, anchor: 'end' }));

  // ---- what Alpha is not: struck through, one line after the other ----------------------------
  // Starts drawn (frame 0 is complete), fades, then redraws from the left.
  doc.style(
    '@keyframes strike{0%,58%{stroke-dashoffset:0;opacity:1}64%{stroke-dashoffset:0;opacity:0}64.1%{stroke-dashoffset:1;opacity:1}80%,100%{stroke-dashoffset:0;opacity:1}}',
    `.strike{stroke-dasharray:1;animation:strike ${T}s ${EASE_IN_OUT} infinite}`,
  );
  const aSize = 54;
  const xMid = aSize * (F.display.xHeight / F.display.upm) * 0.55;
  [['Not a leaderboard', 148], ['against strangers.', 210]].forEach(([str, y], i) => {
    const w = doc.measure(F.display, str, aSize, -0.02);
    doc.add(doc.text(F.display, str, { x: X, y, size: aSize, fill: C.mute, tracking: -0.02 }));
    doc.add(
      `<path class="strike" style="animation-delay:${(i * 0.35).toFixed(2)}s" d="M${X - 6} ${r1(y - xMid + 2)}L${r1(X + w + 8)} ${r1(y - xMid - 2)}" ` +
        `pathLength="1" fill="none" stroke="${C.pink}" stroke-width="5" stroke-linecap="round"/>`,
    );
  });

  // ---- what it is: a ripple runs through the letters, "pulse." in lime --------------------------
  const bSize = 80;
  const by = 318;
  const lead = 'A shared daily ';
  const word = 'pulse.';
  const lw = doc.measure(F.serif, lead, bSize);
  const pw = doc.measure(F.serif, word, bSize);
  const lift = Math.round(0.07 * F.serif.upm);
  doc.style(
    `@keyframes rip{0%,14%,100%{transform:translateY(0)}6%{transform:translateY(-${lift}px)}}`,
    `.rip{animation:rip ${T}s ${EASE_IN_OUT} infinite}`,
  );
  const ripple = (offset) => (i) => ({ cls: 'rip', style: `animation-delay:${(2.4 + (offset + i) * 0.05).toFixed(3)}s` });
  doc.add(doc.text(F.serif, lead, { x: X, y: by, size: bSize, fill: C.cream, each: ripple(0) }));
  doc.add(doc.text(F.serif, word, { x: X + lw, y: by, size: bSize, fill: C.lime, each: ripple(lead.replace(/\s/g, '').length) }));

  // Heartbeat under "pulse.": a faint trace with a bright segment sweeping along it.
  const hx0 = X + lw - 6;
  const hx1 = X + lw + pw + 26;
  const hy = by + 34;
  const mid = (hx0 + hx1) / 2;
  const ecg = `M${r1(hx0)} ${hy}H${r1(mid - 34)}l8 -6l7 6l6 0l6 -26l8 44l7 -26l5 8H${r1(hx1)}`;
  doc.style('@keyframes ecg{to{stroke-dashoffset:-1}}', '.ecg{stroke-dasharray:.26 .74;animation:ecg 2.4s linear infinite}');
  doc.add(
    `<path d="${ecg}" fill="none" stroke="${C.lime}" stroke-opacity=".22" stroke-width="2.5" stroke-linejoin="round" stroke-linecap="round"/>`,
    `<path class="ecg" d="${ecg}" pathLength="1" fill="none" stroke="${C.lime}" stroke-width="3" stroke-linejoin="round" stroke-linecap="round"/>`,
  );

  // ---- the big 2 from the app's Y / 2 / P toggle: shimmering columns and a soft beat ------------
  const pitch = 22;
  const twoX = 990;
  doc.style(
    '@keyframes scan{0%,100%{opacity:1}7%{opacity:.25}18%{opacity:1}}',
    '.scan{animation:scan 5s ease-in-out infinite}',
    '@keyframes thump{0%,40%,100%{transform:scale(1)}8%{transform:scale(1.05)}17%{transform:scale(1)}26%{transform:scale(1.03)}}',
    '.thump{animation:thump 1.6s ease-in-out infinite;transform-box:fill-box;transform-origin:center}',
  );
  const two = dotMatrix('2', {
    x: twoX, y: 104, pitch, r: 7.6, fill: C.lime, offOpacity: 0.1,
    colClass: () => 'scan', colStyle: (col) => `animation-delay:${(0.4 + col * 0.09).toFixed(2)}s`,
  });
  doc.add(`<g class="thump">${two.svg}</g>`);
  const cx = twoX + two.width / 2;
  doc.add(
    doc.text(F.mono, 'TWO PEOPLE', { x: cx, y: 300, size: 12.5, fill: C.cream, anchor: 'middle', tracking: 0.18, opacity: 0.85 }),
    doc.text(F.mono, 'ONE NUMBER', { x: cx, y: 321, size: 12.5, fill: C.mute, anchor: 'middle', tracking: 0.18 }),
  );
  if (hx1 > twoX - 40) throw new Error(`manifesto: heartbeat (${r1(hx1)}) runs into the 2 (${twoX})`);

  doc.add(fr.border);
  return doc;
}
