// Install in four steps. Each step has a small looping illustration; a runner walks the track
// from step 1 to step 4 and lights each step as it arrives. Frame 0 is the finished track.
import { Svg, F, C, RELEASE, frame, kicker, litDots, check, heart, windowKeyframes, trackKeyframes, r1, EASE_IN_OUT } from '../kit.mjs';

export const INSTALL_STEPS = [
  ['Download', `Alpha-v${RELEASE.version}.apk, ${RELEASE.size}.`],
  ['Allow', 'Let your browser install apps.'],
  ['Sign in', 'Google, or explore the demo.'],
  ['Pair up', 'Code, QR scan or NFC tap.'],
];

export function install() {
  const W = 1200;
  const H = 340;
  const doc = new Svg(W, H, {
    title: 'Install in four steps',
    label: `Install in four steps: ${INSTALL_STEPS.map(([t, d], i) => `${i + 1}, ${t}: ${d}`).join(' ')}`,
  });
  const fr = frame(doc, { rx: 28 });
  doc.add(kicker(doc, 'INSTALL IN FOUR STEPS', { x: 56, y: 64 }));
  doc.add(doc.text(F.serif, 'About two minutes, start to finish.', { x: 1144, y: 66, size: 22, fill: C.soft, anchor: 'end' }));
  const center = 'transform-box:fill-box;transform-origin:center';

  const cellW = (W - 112) / INSTALL_STEPS.length;
  const cx = (i) => 56 + cellW * (i + 0.5);
  const iy = 142; // illustration centre line
  const trackY = 218;

  // ---- 1. download: the arrow drops into the phone while its bar fills ----------------------------
  doc.style(
    '@keyframes drop{0%,100%{transform:translateY(-5px)}50%{transform:translateY(4px)}}',
    `.drop{animation:drop 1.4s ${EASE_IN_OUT} infinite}`,
    '@keyframes fillBar{0%,30%{transform:scaleX(1)}36%{transform:scaleX(0)}88%,100%{transform:scaleX(1)}}',
    `.fillBar{animation:fillBar 3.6s ${EASE_IN_OUT} infinite;transform-box:fill-box;transform-origin:left center}`,
  );
  {
    const x = cx(0);
    doc.add(
      `<rect x="${r1(x - 24)}" y="${iy - 30}" width="48" height="78" rx="10" fill="${C.ink2}" stroke="${C.cream}" stroke-opacity=".35" stroke-width="2"/>`,
      `<rect x="${r1(x - 14)}" y="${iy + 28}" width="28" height="5" rx="2.5" fill="${C.ink3}"/>`,
      `<rect class="fillBar" x="${r1(x - 14)}" y="${iy + 28}" width="28" height="5" rx="2.5" fill="${C.lime}"/>`,
      `<g class="drop" fill="none" stroke="${C.lime}" stroke-width="4" stroke-linecap="round" stroke-linejoin="round"><path d="M${r1(x)} ${iy - 54}V${iy - 4}M${r1(x - 11)} ${iy - 15}L${r1(x)} ${iy - 4}L${r1(x + 11)} ${iy - 15}"/></g>`,
      doc.text(F.mono, 'APK', { x: x, y: iy + 18, size: 10, fill: C.cream, anchor: 'middle', tracking: 0.16, opacity: 0.7 }),
    );
  }

  // ---- 2. allow: the "unknown apps" switch flips on --------------------------------------------------
  {
    const x = cx(1);
    const TT = 4;
    doc.style(
      windowKeyframes('tgT', TT, 1.6, 2.6, { fill: C.ink3 }, { fill: C.lime }, 0.3),
      windowKeyframes('tgK', TT, 1.6, 2.6, { tx: -20, fill: C.mute }, { tx: 0, fill: C.ink }, 0.3),
      `.tgT{animation:tgT ${TT}s linear infinite}`,
      `.tgK{animation:tgK ${TT}s linear infinite}`,
    );
    doc.add(
      `<rect x="${r1(x - 96)}" y="${iy - 24}" width="192" height="48" rx="14" fill="${C.ink2}" stroke="${C.cream}" stroke-opacity=".1"/>`,
      doc.text(F.text, 'Unknown apps', { x: x - 80, y: iy + 5, size: 14.5, fill: C.cream }),
      `<rect class="tgT" x="${r1(x + 34)}" y="${iy - 12}" width="44" height="24" rx="12" fill="${C.lime}"/>`,
      `<circle class="tgK" cx="${r1(x + 66)}" cy="${iy}" r="9" fill="${C.ink}"/>`,
      doc.text(F.mono, 'SETTINGS › APPS', { x: x, y: iy - 38, size: 10, fill: C.mute, anchor: 'middle', tracking: 0.16 }),
    );
  }

  // ---- 3. sign in: an avatar gets its check -----------------------------------------------------------
  doc.style(
    '@keyframes badge{0%,62%,100%{transform:scale(1)}70%{transform:scale(1.3)}78%{transform:scale(.92)}86%{transform:scale(1)}}',
    `.badge{animation:badge 3.2s ease-in-out infinite;${center}}`,
  );
  {
    const x = cx(2);
    doc.add(
      `<circle cx="${r1(x)}" cy="${iy}" r="34" fill="${C.ink2}" stroke="${C.cream}" stroke-opacity=".35" stroke-width="2"/>`,
      `<circle cx="${r1(x)}" cy="${iy - 9}" r="11" fill="${C.cream}" opacity=".85"/>`,
      `<path d="M${r1(x - 20)} ${iy + 22}a20 17 0 0 1 40 0" fill="${C.cream}" opacity=".85"/>`,
      `<g class="badge"><circle cx="${r1(x + 26)}" cy="${iy + 24}" r="12" fill="${C.lime}"/>` +
        `<path d="${check(x + 26, iy + 24, 11)}" fill="none" stroke="${C.ink}" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"/></g>`,
    );
  }

  // ---- 4. pair up: two dots drift apart and meet again, with a heart between them ------------------------
  {
    const x = cx(3);
    const TT = 4;
    doc.style(
      trackKeyframes('meetL', TT, [[0, { tx: 0 }], [1.2, { tx: 0, ease: EASE_IN_OUT }], [1.9, { tx: -26 }], [2.6, { tx: -26, ease: EASE_IN_OUT }], [3.3, { tx: 0 }], [TT, { tx: 0 }]]),
      trackKeyframes('meetR', TT, [[0, { tx: 0 }], [1.2, { tx: 0, ease: EASE_IN_OUT }], [1.9, { tx: 26 }], [2.6, { tx: 26, ease: EASE_IN_OUT }], [3.3, { tx: 0 }], [TT, { tx: 0 }]]),
      windowKeyframes('meetH', TT, 3.35, 1.25 + TT, { opacity: 1, scale: 1 }, { opacity: 0, scale: 0.4 }, 0.3),
      `.meetL{animation:meetL ${TT}s infinite}`,
      `.meetR{animation:meetR ${TT}s infinite}`,
      `.meetH{animation:meetH ${TT}s linear infinite;${center}}`,
    );
    doc.add(
      `<line x1="${r1(x - 56)}" y1="${iy}" x2="${r1(x + 56)}" y2="${iy}" stroke="${C.cream}" stroke-opacity=".15" stroke-dasharray="2 5"/>`,
      `<g class="meetL"><circle cx="${r1(x - 28)}" cy="${iy}" r="20" fill="${C.lime}"/></g>`,
      `<g class="meetR"><circle cx="${r1(x + 28)}" cy="${iy}" r="20" fill="${C.pink}" fill-opacity=".9"/></g>`,
      `<path class="meetH" d="${heart(x, iy + 2, 24)}" fill="${C.cream}"/>`,
    );
  }

  // ---- the track: a runner walks it, lighting each step as it arrives --------------------------------------
  const T = 10;
  const x0 = cx(0);
  const span = cx(3) - cx(0);
  const at = [[1.25, 2.8], [3.5, 5.0], [5.7, 7.2], [7.9, T + 0.8]]; // runner holds at each step
  const runner = [
    [0, { tx: span, opacity: 1 }],
    [0.8, { tx: span, opacity: 1 }],
    [1.0, { tx: span, opacity: 0 }],
    [1.02, { tx: 0, opacity: 0 }],
    [1.25, { tx: 0, opacity: 1 }],
  ];
  for (let i = 0; i < 3; i++) {
    runner.push([at[i][1], { tx: i * cellW, opacity: 1, ease: EASE_IN_OUT }], [at[i + 1][0], { tx: (i + 1) * cellW, opacity: 1 }]);
  }
  runner.push([T, { tx: span, opacity: 1 }]);
  const progress = runner.map(([t, p]) => [t, { dash: 1 - p.tx / span, opacity: p.opacity, ease: p.ease }]);
  doc.style(
    trackKeyframes('run', T, runner),
    trackKeyframes('prog', T, progress),
    `.run{animation:run ${T}s infinite}`,
    `.prog{stroke-dasharray:1;animation:prog ${T}s infinite}`,
  );
  const halo = doc.uid('h');
  doc.def(`<radialGradient id="${halo}"><stop offset="0" stop-color="${C.lime}" stop-opacity=".55"/><stop offset="1" stop-color="${C.lime}" stop-opacity="0"/></radialGradient>`);
  // Drawn under the step nodes: while it holds at a step it glows around the node, between steps it is a dot on the line.
  doc.add(
    `<line x1="${r1(x0)}" y1="${trackY}" x2="${r1(x0 + span)}" y2="${trackY}" stroke="${C.cream}" stroke-opacity=".18" stroke-width="2" stroke-dasharray="2 6"/>`,
    `<path class="prog" d="M${r1(x0)} ${trackY}H${r1(x0 + span)}" pathLength="1" stroke="${C.lime}" stroke-width="3" stroke-linecap="round"/>`,
    `<g class="run"><circle cx="${r1(x0)}" cy="${trackY}" r="34" fill="url(#${halo})"/><circle cx="${r1(x0)}" cy="${trackY}" r="6" fill="${C.lime}"/></g>`,
  );
  const dp = 3.4;
  INSTALL_STEPS.forEach(([title, desc], i) => {
    const x = cx(i);
    const ring = `ring${i}`;
    doc.style(windowKeyframes(ring, T, at[i][0], at[i][1] + 0.3, { opacity: 1, scale: 1 }, { opacity: 0, scale: 0.7 }, 0.3), `.${ring}{animation:${ring} ${T}s linear infinite;${center}}`);
    const dots = litDots(String(i + 1))
      .map(({ c, r }) => `<circle cx="${r1(x - 2.5 * dp + c * dp + dp / 2)}" cy="${r1(trackY - 3.5 * dp + r * dp + dp / 2)}" r="1.25"/>`)
      .join('');
    doc.add(
      `<circle class="${ring}"${i === 3 ? '' : ' opacity="0"'} cx="${r1(x)}" cy="${trackY}" r="25" fill="none" stroke="${C.lime}" stroke-width="2"/>`,
      `<circle cx="${r1(x)}" cy="${trackY}" r="18" fill="${C.ink2}" stroke="${C.cream}" stroke-opacity=".25" stroke-width="1.5"/>`,
      `<g fill="${C.cream}">${dots}</g>`,
      doc.text(F.display, title, { x, y: trackY + 60, size: 24, fill: C.cream, anchor: 'middle', tracking: -0.02 }),
      doc.text(F.serif, desc, { x, y: trackY + 88, size: 17, fill: C.soft, anchor: 'middle' }),
    );
  });

  doc.add(fr.border);
  return doc;
}
