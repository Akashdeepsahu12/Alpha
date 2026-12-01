// Build and test, as a terminal session: commands type themselves, the test bar fills while
// the suite grid lights up, the count spins to its total and the release build succeeds.
// Frame 0 shows the finished session; the loop clears the screen and replays it.
import { Svg, F, C, RELEASE, frame, kicker, dotLayout, litDots, windowKeyframes, trackKeyframes, r1 } from '../kit.mjs';

export function terminal() {
  const W = 1200;
  const H = 480;
  const doc = new Svg(W, H, {
    title: 'Build and test',
    label:
      `Build from source: git clone, then ./gradlew testDebugUnitTest runs ${RELEASE.tests} unit tests in ${RELEASE.suites} suites with none failing, ` +
      `and ./gradlew assembleRelease builds the R8-minified ${RELEASE.size} APK.`,
  });
  const fr = frame(doc, { rx: 28, flip: true });
  doc.add(kicker(doc, 'BUILD & TEST', { x: 56, y: 64 }));
  doc.add(doc.text(F.serif, 'Green before every release.', { x: 1144, y: 66, size: 22, fill: C.soft, anchor: 'end' }));

  const T = 18;
  const CLEAR = 1.6;
  const END = T + CLEAR; // windows that run to END wrap round and cover frame 0
  const anim = (name, kf) => {
    doc.style(kf, `.${name}{animation:${name} ${T}s linear infinite}`);
    return name;
  };

  // ---- terminal window -------------------------------------------------------------------------
  const TX = 56;
  const TY = 92;
  const TW = 760;
  const TH = 352;
  doc.add(
    `<rect x="${TX}" y="${TY}" width="${TW}" height="${TH}" rx="18" fill="${C.ink2}" stroke="${C.cream}" stroke-opacity=".09"/>`,
    `<line x1="${TX}" y1="${TY + 38}" x2="${TX + TW}" y2="${TY + 38}" stroke="${C.cream}" stroke-opacity=".07"/>`,
    `<circle cx="${TX + 22}" cy="${TY + 19}" r="5.5" fill="${C.pink}"/><circle cx="${TX + 40}" cy="${TY + 19}" r="5.5" fill="${C.lime}"/><circle cx="${TX + 58}" cy="${TY + 19}" r="5.5" fill="${C.cream}" opacity=".3"/>`,
    doc.text(F.mono, '~/Alpha — gradle', { x: TX + TW / 2, y: TY + 24, size: 12, fill: C.mute, anchor: 'middle', tracking: 0.06 }),
  );
  const clip = doc.uid('c');
  doc.def(`<clipPath id="${clip}"><rect x="${TX}" y="${TY + 39}" width="${TW}" height="${TH - 39}" rx="18"/></clipPath>`);

  const size = 15.5;
  const cw = (F.mono.advance(F.mono.glyph(97)) / F.mono.upm) * size;
  const x0 = TX + 28;
  const cmdX = x0 + 2 * cw;
  const lh = 27;
  const y = (i) => TY + 38 + 32 + i * lh;
  const lines = [
    { kind: 'cmd', text: 'git clone https://github.com/Akashdeepsahu12/Alpha.git', at: 2.0 },
    { kind: 'cmd', text: './gradlew testDebugUnitTest', at: 4.1 },
    { kind: 'out', text: '> Task :app:testDebugUnitTest', at: 5.3 },
    { kind: 'bar', at: 5.4 },
    { kind: 'ok', text: `${RELEASE.tests} passed · 0 failed · ${RELEASE.suites} suites`, at: 8.4 },
    { kind: 'cmd', text: './gradlew assembleRelease', at: 9.0 },
    { kind: 'out', text: '> Task :app:minifyReleaseWithR8', at: 10.1 },
    { kind: 'win', text: `BUILD SUCCESSFUL in ${RELEASE.buildTime}`, at: 11.6 },
    { kind: 'apk', text: `app-release.apk · ${RELEASE.size} · minified`, at: 12.0 },
  ];
  const cps = 0.032;
  let body = '';
  let covers = '';
  lines.forEach((ln, i) => {
    const by = y(i);
    if (ln.kind === 'cmd') {
      // The prompt appears when the line starts; the command is uncovered one character at a time.
      const w = ln.text.length * cw;
      const end = ln.at + ln.text.length * cps;
      body += `<g class="${anim(`p${i}`, windowKeyframes(`p${i}`, T, ln.at, END, { opacity: 1 }, { opacity: 0 }, 0.04))}">${doc.text(F.mono, '$', { x: x0, y: by, size, fill: C.lime })}</g>`;
      body += doc.text(F.mono, ln.text, { x: cmdX, y: by, size, fill: C.cream });
      doc.style(
        trackKeyframes(`cv${i}`, T, [
          [0, { tx: 0 }],
          [CLEAR - 0.02, { tx: 0 }],
          [CLEAR, { tx: -(w + 6) }],
          [ln.at, { tx: -(w + 6), ease: `steps(${ln.text.length},end)` }],
          [end, { tx: 0 }],
          [T, { tx: 0 }],
        ]),
        `.cv${i}{animation:cv${i} ${T}s infinite}`,
      );
      const caret = anim(`k${i}`, windowKeyframes(`k${i}`, T, ln.at, end + 0.35, { opacity: 1 }, { opacity: 0 }, 0.04));
      covers +=
        `<g class="cv${i}"><rect x="${r1(cmdX + w + 3)}" y="${by - 19}" width="${r1(w + 18)}" height="26" fill="${C.ink2}"/>` +
        `<rect class="${caret}" opacity="0" x="${r1(cmdX + w + 4)}" y="${by - 15}" width="${r1(cw - 1)}" height="19" rx="1.5" fill="${C.lime}"/></g>`;
      return;
    }
    if (ln.kind === 'bar') {
      // Test progress: cells fill one by one, then the count lands.
      const n = 30;
      const cell = 9;
      const gap = 3;
      const fill0 = ln.at + 0.1;
      const per = 2.7 / n;
      let cells = '';
      for (let c = 0; c < n; c++) {
        const name = anim(`b${c}`, windowKeyframes(`b${c}`, T, fill0 + c * per, END, { fill: C.lime }, { fill: C.ink3 }, 0.06));
        cells += `<rect class="${name}" x="${r1(x0 + c * (cell + gap))}" y="${by - 13}" width="${cell}" height="14" rx="2" fill="${C.lime}"/>`;
      }
      const done = anim('bDone', windowKeyframes('bDone', T, fill0 + 2.75, END, { opacity: 1 }, { opacity: 0 }, 0.1));
      body +=
        `<g class="${anim('bar', windowKeyframes('bar', T, ln.at, END, { opacity: 1 }, { opacity: 0 }, 0.06))}">${cells}` +
        `<g class="${done}">${doc.text(F.mono, '100%', { x: x0 + n * (cell + gap) + 12, y: by, size, fill: C.lime })}</g></g>`;
      return;
    }
    const color = { out: C.mute, ok: C.cream, win: C.lime, apk: C.cream }[ln.kind];
    let inner = '';
    if (ln.kind === 'ok' || ln.kind === 'apk') {
      const mark = ln.kind === 'ok' ? '✓' : '→';
      inner = doc.text(F.mono, mark, { x: x0, y: by, size, fill: C.lime }) + doc.text(F.mono, ln.text, { x: cmdX, y: by, size, fill: color });
    } else {
      inner = doc.text(F.mono, ln.text, { x: x0, y: by, size, fill: color });
    }
    body += `<g class="${anim(`o${i}`, windowKeyframes(`o${i}`, T, ln.at, END, { opacity: 1 }, { opacity: 0 }, 0.05))}">${inner}</g>`;
  });
  // Final prompt with a blinking block caret.
  const last = y(lines.length);
  doc.style('@keyframes blink{0%,55%{opacity:1}56%,100%{opacity:0}}', '.blink{animation:blink 1.05s linear infinite}');
  body +=
    `<g class="${anim('pEnd', windowKeyframes('pEnd', T, 12.3, END, { opacity: 1 }, { opacity: 0 }, 0.04))}">` +
    doc.text(F.mono, '$', { x: x0, y: last, size, fill: C.lime }) +
    `<rect class="blink" x="${r1(cmdX + 1)}" y="${last - 15}" width="${r1(cw - 1)}" height="19" rx="1.5" fill="${C.lime}"/></g>`;
  doc.add(`<g clip-path="url(#${clip})">${body}${covers}</g>`);

  // ---- right panel: suites light up, then the total spins and lands ---------------------------------
  const PX = 840;
  const PW = 304;
  doc.add(
    `<rect x="${PX}" y="${TY}" width="${PW}" height="${TH}" rx="18" fill="${C.ink2}" stroke="${C.cream}" stroke-opacity=".09"/>`,
    doc.text(F.mono, 'TEST SUITES', { x: PX + 24, y: TY + 36, size: 11, fill: C.mute, tracking: 0.18 }),
    doc.text(F.mono, `${RELEASE.suites} / ${RELEASE.suites}`, { x: PX + PW - 24, y: TY + 36, size: 11, fill: C.lime, anchor: 'end', tracking: 0.18 }),
  );
  const gc = 9;
  const gr = Math.ceil(RELEASE.suites / gc);
  const cell = 22;
  const gap = 7;
  const gx0 = PX + (PW - (gc * (cell + gap) - gap)) / 2;
  const gy0 = TY + 56;
  // A fixed shuffle, so suites finish out of order like a parallel test run.
  const order = Array.from({ length: RELEASE.suites }, (_, i) => i);
  let seed = 5;
  for (let i = order.length - 1; i > 0; i--) {
    seed = (seed * 9301 + 49297) % 233280;
    const j = Math.floor((seed / 233280) * (i + 1));
    [order[i], order[j]] = [order[j], order[i]];
  }
  let grid = '';
  for (let k = 0; k < gc * gr; k++) {
    const x = gx0 + (k % gc) * (cell + gap);
    const yy = gy0 + Math.floor(k / gc) * (cell + gap);
    if (k >= RELEASE.suites) {
      grid += `<rect x="${r1(x)}" y="${yy}" width="${cell}" height="${cell}" rx="5" fill="none" stroke="${C.cream}" stroke-opacity=".08"/>`;
      continue;
    }
    const t = 5.5 + (order[k] / RELEASE.suites) * 2.7;
    const name = anim(`s${k}`, windowKeyframes(`s${k}`, T, t, END, { fill: C.lime }, { fill: C.ink3 }, 0.12));
    grid += `<rect class="${name}" x="${r1(x)}" y="${yy}" width="${cell}" height="${cell}" rx="5" fill="${C.lime}"/>`;
  }
  doc.add(grid);

  // Total in dot-matrix; every digit is a reel that spins while the tests run.
  const total = String(RELEASE.tests);
  const pitch = 11;
  const step = 10 * pitch;
  const { glyphs, cols } = dotLayout(total);
  const tx = PX + (PW - cols * pitch) / 2;
  const ty = gy0 + gr * (cell + gap) + 18;
  for (let d = 0; d <= 9; d++) {
    doc.def(`<g id="tn${d}">${litDots(String(d)).map(({ c, r }) => `<circle cx="${r1(c * pitch + pitch / 2)}" cy="${r1(r * pitch + pitch / 2)}" r="3.8"/>`).join('')}</g>`);
  }
  let off = '';
  for (let c = 0; c < cols; c++) for (let r = 0; r < 7; r++) off += `<circle cx="${r1(tx + c * pitch + pitch / 2)}" cy="${r1(ty + r * pitch + pitch / 2)}" r="1.6"/>`;
  let reels = `<g fill="${C.cream}" opacity=".1">${off}</g>`;
  const spins = 9;
  const a = (5.5 / T) * 100;
  const b = (8.4 / T) * 100;
  doc.style(
    `@keyframes tReel{0%,${a.toFixed(2)}%{transform:translateY(0);animation-timing-function:cubic-bezier(.3,.1,.1,1)}${b.toFixed(2)}%,100%{transform:translateY(-${spins * step}px)}}`,
    `.tReel{animation:tReel ${T}s infinite}`,
  );
  let s2 = 3;
  glyphs.forEach((g, j) => {
    const gx = tx + g.col * pitch;
    const seq = [g.ch];
    for (let s = 1; s < spins; s++) {
      s2 = (s2 * 9301 + 49297) % 233280;
      seq.push(String(Math.floor((s2 / 233280) * 10)));
    }
    seq.push(g.ch);
    const cid = doc.uid('c');
    doc.def(`<clipPath id="${cid}"><rect x="${r1(gx - 2)}" y="${r1(ty - 2)}" width="${5 * pitch + 4}" height="${7 * pitch + 4}"/></clipPath>`);
    reels += `<g clip-path="url(#${cid})"><g class="tReel" fill="${C.lime}" style="animation-delay:${(j * 0.12).toFixed(2)}s">${seq.map((d, s) => `<use href="#tn${d}" x="${r1(gx)}" y="${r1(ty + s * step)}"/>`).join('')}</g></g>`;
  });
  doc.add(reels);
  doc.add(doc.text(F.mono, 'UNIT TESTS · 0 FAILED', { x: PX + PW / 2, y: ty + 7 * pitch + 30, size: 11, fill: C.cream, anchor: 'middle', tracking: 0.18, opacity: 0.85 }));

  doc.add(fr.border);
  return doc;
}
