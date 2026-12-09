// What's new: the version's last digit is a reel that spins and lands on this release, the
// headline's underline redraws, and a highlight walks down the changelog lighting each check.
import { Svg, F, C, RELEASE, frame, kicker, dotLayout, litDots, star, check, smooth, windowKeyframes, trackKeyframes, r1, EASE_IN_OUT } from '../kit.mjs';

// One row per user-visible change in this release (the v2.1.0 row in Documentation/PLAN.md).
export const RELEASE_ROWS = [
  ['NEW', 'Updates inside the app', 'A newer version appears in Alpha. Hold to get it.'],
  ['NEW', 'Genuine updates only', 'An APK not signed with Alpha’s key is deleted.'],
  ['NEW', 'Settings, rebuilt', 'Your couple up top and a sliding four-tab bar.'],
  ['NEW', '“Saved” stays in view', 'The confirmation stays pinned while you scroll.'],
  ['FIX', 'Readable in light mode', 'Text contrast fixed in the shared Veri parts.'],
];
const HEADLINE = 'Updates, built in.';

export function release() {
  const W = 1200;
  const H = 440;
  const doc = new Svg(W, H, {
    title: `What’s new in Alpha ${RELEASE.version}`,
    label:
      `What’s new in Alpha ${RELEASE.version}: ${HEADLINE.toLowerCase()} ` +
      RELEASE_ROWS.map(([, t, d]) => `${t}: ${d}`).join(' ') +
      ` ${RELEASE.tests} unit tests, release-signed, ${RELEASE.size}.`,
  });
  const fr = frame(doc, { rx: 28 });
  const X = 56;
  doc.add(kicker(doc, `WHAT’S NEW · v${RELEASE.version}`, { x: X, y: 66 }));
  doc.add(doc.text(F.mono, `${RELEASE.date.toUpperCase()} · VERSION CODE ${RELEASE.code}`, { x: 1144, y: 66, size: 13, fill: C.mute, anchor: 'end', tracking: 0.16 }));

  // ---- version in dot-matrix; the last digit spins and lands again -------------------------
  const pitch = 15;
  const r = 5.2;
  const top = 104;
  const step = 10 * pitch;
  const { glyphs, cols } = dotLayout(RELEASE.version);
  const dots = (ch, ox = 0, oy = 0) =>
    litDots(ch).map(({ c, r: rr }) => `<circle cx="${r1(ox + c * pitch + pitch / 2)}" cy="${r1(oy + rr * pitch + pitch / 2)}" r="${r}"/>`).join('');
  let off = '';
  for (let c = 0; c < cols; c++) for (let rr = 0; rr < 7; rr++) off += `<circle cx="${r1(X + c * pitch + pitch / 2)}" cy="${r1(top + rr * pitch + pitch / 2)}" r="2"/>`;
  let ver = `<g fill="${C.cream}" opacity=".09">${off}</g>`;
  for (let d = 0; d <= 9; d++) doc.def(`<g id="rv${d}">${dots(String(d))}</g>`);
  const last = glyphs[glyphs.length - 1];
  const prev = String((Number(last.ch) + 9) % 10);
  const seq = [last.ch, '8', '1', '6', '4', '9', '0', prev, last.ch];
  doc.style(
    `@keyframes vreel{0%,52%{transform:translateY(0);animation-timing-function:cubic-bezier(.3,.1,.1,1)}78%,100%{transform:translateY(-${(seq.length - 1) * step}px)}}`,
    '.vreel{animation:vreel 10s infinite}',
  );
  let still = '';
  for (const g of glyphs.slice(0, -1)) still += dots(g.ch, X + g.col * pitch, top);
  ver += `<g fill="${C.cream}">${still}</g>`;
  const lx = X + last.col * pitch;
  const clip = doc.uid('c');
  doc.def(`<clipPath id="${clip}"><rect x="${r1(lx - 3)}" y="${top - 3}" width="${5 * pitch + 6}" height="${7 * pitch + 6}"/></clipPath>`);
  ver += `<g clip-path="url(#${clip})"><g class="vreel" fill="${C.lime}">${seq.map((d, s) => `<use href="#rv${d}" x="${r1(lx)}" y="${top + s * step}"/>`).join('')}</g></g>`;
  doc.add(ver);

  // Twinkling sparks beside the number.
  doc.style(
    '@keyframes tw{0%,100%{opacity:.3;transform:scale(.55)}50%{opacity:1;transform:scale(1)}}',
    '.tw{animation:tw 2.6s ease-in-out infinite;transform-box:fill-box;transform-origin:center}',
  );
  const vx = X + cols * pitch;
  doc.add(
    `<path class="tw" d="${star(vx + 30, 118, 10)}" fill="${C.lime}"/>`,
    `<path class="tw" style="animation-delay:-.9s" d="${star(vx + 56, 160, 6)}" fill="${C.cream}"/>`,
    `<path class="tw" style="animation-delay:-1.7s" d="${star(vx + 26, 198, 7)}" fill="${C.pink}"/>`,
  );
  doc.add(doc.text(F.mono, 'UPDATES v2.0.3 IN PLACE · SAME SIGNING KEY', { x: X, y: 244, size: 12, fill: C.mute, tracking: 0.16 }));

  // ---- headline with a hand-drawn underline that redraws ----------------------------------------
  const hSize = 56;
  const head = HEADLINE;
  const hw = doc.measure(F.serif, head, hSize);
  doc.add(doc.text(F.serif, head, { x: X, y: 306, size: hSize, fill: C.cream }));
  doc.style(
    '@keyframes ul{0%,66%{stroke-dashoffset:0;opacity:1}74%{stroke-dashoffset:0;opacity:0}74.1%{stroke-dashoffset:1;opacity:1}94%,100%{stroke-dashoffset:0;opacity:1}}',
    `.ul{stroke-dasharray:1;animation:ul 9s ${EASE_IN_OUT} infinite}`,
  );
  const ul = smooth([[X + 2, 323], [X + hw * 0.32, 318], [X + hw * 0.64, 324], [X + hw + 4, 317]]);
  doc.add(`<path class="ul" d="${ul}" pathLength="1" fill="none" stroke="${C.lime}" stroke-width="3.5" stroke-linecap="round"/>`);
  doc.add(
    doc.text(F.text, 'New versions arrive inside the app,', { x: X, y: 358, size: 19, fill: C.soft, tracking: -0.01 }),
    doc.text(F.text, 'and Settings is rebuilt for the two of you.', { x: X, y: 385, size: 19, fill: C.soft, tracking: -0.01 }),
    doc.text(F.mono, `${RELEASE.tests} UNIT TESTS · RELEASE-SIGNED · ${RELEASE.size.toUpperCase()}`, { x: X, y: 412, size: 12, fill: C.mute, tracking: 0.16 }),
  );
  doc.add(`<line x1="584" y1="100" x2="584" y2="410" stroke="${C.line}" stroke-dasharray="2 6"/>`);

  // ---- changelog: a highlight steps down the rows; each check lights while it is there ------------
  const X0 = 612;
  const X1 = 1144;
  const y0 = 96;
  const rowH = 63;
  const per = 2.5;
  const T = per * RELEASE_ROWS.length;
  const frames = [[0, { ty: 0 }]];
  RELEASE_ROWS.forEach((_, i) => {
    const next = i === RELEASE_ROWS.length - 1 ? 0 : (i + 1) * rowH;
    const hold = (i + 1) * per - (next ? 0.45 : 0.6);
    frames.push([hold, { ty: i * rowH, ease: EASE_IN_OUT }], [(i + 1) * per, { ty: next }]);
  });
  doc.style(trackKeyframes('hl', T, frames), `.hl{animation:hl ${T}s infinite}`);
  doc.add(
    `<g class="hl"><rect x="${X0}" y="${y0 + 4}" width="${X1 - X0}" height="${rowH - 8}" rx="16" fill="${C.cream}" fill-opacity=".05" stroke="${C.lime}" stroke-opacity=".3"/>` +
      `<rect x="${X0}" y="${y0 + 20}" width="3" height="${rowH - 40}" rx="1.5" fill="${C.lime}"/></g>`,
  );
  RELEASE_ROWS.forEach(([tag, title, detail], i) => {
    const top2 = y0 + i * rowH;
    const cy = top2 + rowH / 2;
    const cx = X0 + 32;
    const a = i * per + 0.25;
    const b = (i + 1) * per - 0.2;
    doc.style(
      windowKeyframes(`ck${i}`, T, a, b, { fill: C.lime }, { fill: C.ink2 }, 0.3),
      windowKeyframes(`ci${i}`, T, a, b, { opacity: 1 }, { opacity: 0 }, 0.3),
      `.ck${i}{animation:ck${i} ${T}s linear infinite}`,
      `.ci${i}{animation:ci${i} ${T}s linear infinite}`,
    );
    const color = tag === 'FIX' ? C.pink : C.lime;
    const tw = doc.measure(F.mono, tag, 10.5, 0.16);
    const cw = tw + 20;
    const chipX = X1 - 18 - cw;
    doc.add(
      `<circle class="ck${i}" cx="${cx}" cy="${r1(cy)}" r="14" fill="${C.ink2}" stroke="${C.lime}" stroke-opacity=".55" stroke-width="1.5"/>`,
      `<path d="${check(cx, cy, 13)}" fill="none" stroke="${C.lime}" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/>`,
      `<path class="ci${i}" opacity="0" d="${check(cx, cy, 13)}" fill="none" stroke="${C.ink}" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"/>`,
      doc.text(F.display, title, { x: X0 + 62, y: top2 + 29, size: 20, fill: C.cream, tracking: -0.01 }),
      doc.text(F.text, detail, { x: X0 + 62, y: top2 + 51, size: 15, fill: C.mute }),
      `<rect x="${r1(chipX)}" y="${top2 + 12}" width="${r1(cw)}" height="22" rx="11" fill="none" stroke="${color}" stroke-opacity=".7"/>`,
      doc.text(F.mono, tag, { x: chipX + 10, y: top2 + 27, size: 10.5, fill: color, tracking: 0.16 }),
    );
  });

  doc.add(fr.border);
  return doc;
}
