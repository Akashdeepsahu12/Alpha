// Section scenes: chapter title cards, the numbers band, the tech-stack marquee,
// the download button and the footer sign-off.
import { Svg, F, C, RELEASE, frame, kicker, dotMatrix, dotLayout, litDots, star, heart, r1, EASE_IN_OUT } from '../kit.mjs';

export const CHAPTERS = [
  { slug: 'overview', word: 'OVERVIEW', title: 'What is Alpha?', sub: 'A fitness app built for two.' },
  { slug: 'screens', word: 'SCREENS', title: 'A look inside', sub: 'Dot-matrix numbers, liquid glass, live waveforms.' },
  { slug: 'features', word: 'FEATURES', title: 'Everything you share', sub: '…and nothing you don’t want to.' },
  { slug: 'pairing', word: 'PAIRING', title: 'Pair in seconds', sub: 'A code, a QR scan, or a tap of two phones.' },
  { slug: 'architecture', word: 'ARCHITECTURE', title: 'How it works', sub: 'Offline-first, with one source of truth.' },
  { slug: 'privacy', word: 'PRIVACY', title: 'Your data stays yours', sub: 'Read-only health access. Daily totals only.' },
  { slug: 'stack', word: 'TECH STACK', title: 'Built with', sub: 'Kotlin, Jetpack Compose and Firebase.' },
  { slug: 'install', word: 'INSTALL', title: 'Get the APK', sub: 'Sideload it on Android 10 or newer.' },
  { slug: 'build', word: 'BUILD', title: 'Build from source', sub: 'Clone it, add Firebase, run Gradle.' },
  { slug: 'next', word: 'ROADMAP', title: 'What’s next', sub: 'Releases, roadmap and credits.' },
];

// ---- chapter title card --------------------------------------------------------------
export function chapter(index) {
  const ch = CHAPTERS[index];
  const num = String(index + 1).padStart(2, '0');
  const W = 1200;
  const H = 210;
  const doc = new Svg(W, H, { title: ch.title, label: `Chapter ${index + 1}: ${ch.title} ${ch.sub}` });
  const fr = frame(doc, { rx: 24, flip: index % 2 === 1, glow: 0.85 });

  // Ghost word: a huge outlined copy of the chapter name drifting behind everything.
  const gSize = 230;
  const gTrack = -0.02;
  // Keep the drifting layer as small as possible: copies start at x = 0 and only cover
  // the card plus one unit of travel. Very wide animated layers stop the rest of an SVG
  // image painting in Chromium.
  const unit = doc.measure(F.display, ch.word, gSize, gTrack) + gSize * 0.55;
  const copies = Math.ceil(W / unit) + 1;
  let ghost = '';
  for (let i = 0; i < copies; i++) {
    ghost += doc.text(F.display, ch.word, { x: i * unit, y: 246, size: gSize, tracking: gTrack, stroke: C.cream, strokeWidth: 1.3 });
  }
  doc.style(`@keyframes drift{to{transform:translateX(-${r1(unit)}px)}}`, `.drift{animation:drift ${(unit / 24).toFixed(1)}s linear infinite}`);
  doc.add(`<g clip-path="url(#${fr.clip})"><g class="drift" opacity=".075">${ghost}</g></g>`);

  // Below the hero every frame, including frame 0, shows all the content: a browser may
  // hold an offscreen image's timeline at t = 0, so nothing here starts hidden.

  // Dot-matrix chapter number with a scanning shimmer.
  doc.style('@keyframes scan{0%,100%{opacity:1}7%{opacity:.22}18%{opacity:1}}', '.scan{animation:scan 5.5s ease-in-out infinite}');
  const dm = dotMatrix(num, {
    x: 60, y: 67, pitch: 11, r: 3.8, fill: C.lime, offOpacity: 0.12,
    colClass: () => 'scan', colStyle: (col) => `animation-delay:${(0.6 + col * 0.07).toFixed(2)}s`,
  });
  doc.add(dm.svg);
  doc.add(`<line x1="214" y1="58" x2="214" y2="152" stroke="${C.line}" stroke-width="1.5"/>`);

  // Kicker, title (a ripple runs through its letters every few seconds) and serif subtitle.
  const kick = doc.runs(
    [
      { font: F.mono, str: `CHAPTER ${num}  ·  `, size: 13, fill: C.mute, tracking: 0.2 },
      { font: F.mono, str: ch.word, size: 13, fill: C.lime, tracking: 0.2 },
    ],
    { x: 246, y: 80 },
  );
  doc.add(kick.svg);
  const tSize = 56;
  const lift = Math.round(0.085 * F.display.upm);
  doc.style(
    `@keyframes wave{0%,16%,100%{transform:translateY(0)}7%{transform:translateY(-${lift}px)}}`,
    `.wave{animation:wave 6s ${EASE_IN_OUT} infinite}`,
  );
  doc.add(
    doc.text(F.display, ch.title, {
      x: 246, y: 140, size: tSize, tracking: -0.03, fill: C.cream,
      each: (i) => ({ cls: 'wave', style: `animation-delay:${(1.2 + i * 0.045).toFixed(3)}s` }),
    }),
  );
  doc.add(doc.text(F.serif, ch.sub, { x: 247, y: 179, size: 25, fill: C.soft }));

  // Chapter progress: one dot per chapter, this one lit.
  doc.style('@keyframes now{0%,100%{opacity:1}50%{opacity:.35}}', '.now{animation:now 2.2s ease-in-out infinite}');
  let prog = '';
  CHAPTERS.forEach((_, i) => {
    const cx = 1136 - (CHAPTERS.length - 1 - i) * 18;
    if (i === index) prog += `<circle class="now" cx="${cx}" cy="75" r="4.5" fill="${C.lime}"/>`;
    else prog += `<circle cx="${cx}" cy="75" r="3.2" fill="${i < index ? C.cream : C.line}"${i < index ? ' opacity=".45"' : ''}/>`;
  });
  doc.add(prog);

  // A glint that runs along the bottom edge now and then.
  const gl = doc.uid('l');
  doc.def(`<linearGradient id="${gl}" x1="0" x2="1"><stop offset="0" stop-color="${C.lime}" stop-opacity="0"/><stop offset=".5" stop-color="${C.lime}" stop-opacity=".9"/><stop offset="1" stop-color="${C.lime}" stop-opacity="0"/></linearGradient>`);
  doc.style(`@keyframes glint{0%{transform:translateX(0)}55%,100%{transform:translateX(${W + 260}px)}}`, `.glint{animation:glint 8s ${EASE_IN_OUT} ${(1 + index * 0.9).toFixed(1)}s infinite}`);
  doc.add(`<g clip-path="url(#${fr.clip})"><rect class="glint" x="-260" y="${H - 2}" width="260" height="2" fill="url(#${gl})"/></g>`);

  doc.add(fr.border);
  return doc;
}

// ---- numbers band with slot-machine reels ----------------------------------------------
export function stats() {
  const W = 1200;
  const H = 300;
  const items = [
    ['2', 'PEOPLE', 'PER COUPLE'],
    ['5', 'SHARING', 'TOGGLES'],
    ['0', 'WRITES TO', 'HEALTH CONNECT'],
    ['24H', 'INVITE CODE', 'LIFETIME'],
    ['8', 'CLOUD', 'FUNCTIONS'],
    [String(RELEASE.tests), 'UNIT TESTS', `IN ${RELEASE.suites} SUITES`],
  ];
  const doc = new Svg(W, H, {
    title: 'Alpha by the numbers',
    label: `By the numbers: 2 people per couple, 5 sharing toggles, 0 writes to Health Connect, 24-hour invite codes, 8 Cloud Functions, ${RELEASE.tests} unit tests in ${RELEASE.suites} suites.`,
  });
  const fr = frame(doc, { rx: 28, flip: true });
  doc.add(kicker(doc, 'BY THE NUMBERS', { x: 56, y: 68 }));
  doc.add(doc.text(F.serif, 'Small numbers, on purpose.', { x: 1144, y: 70, size: 22, fill: C.soft, anchor: 'end' }));

  const pitch = 10;
  const r = 3.5;
  const top = 106;
  const stepY = 10 * pitch;
  const spins = 8;
  // Each digit glyph is defined once and reused by every reel.
  for (let d = 0; d <= 9; d++) {
    const dots = litDots(String(d)).map(({ c, r: rr }) => `<circle cx="${c * pitch + pitch / 2}" cy="${rr * pitch + pitch / 2}" r="${r}"/>`).join('');
    doc.def(`<g id="dg${d}">${dots}</g>`);
  }
  doc.style(
    `@keyframes reel{0%{transform:translateY(0);animation-timing-function:cubic-bezier(.3,.1,.1,1)}22%,100%{transform:translateY(-${spins * stepY}px)}}`,
    '.reel{animation:reel 11s infinite both}',
  );
  let seed = 11;
  const rnd = () => {
    seed = (seed * 9301 + 49297) % 233280;
    return seed / 233280;
  };
  const cellW = (W - 112) / items.length;
  let svg = '';
  items.forEach(([value, l1, l2], i) => {
    const cx = 56 + cellW * (i + 0.5);
    const { glyphs, cols } = dotLayout(value);
    const x0 = cx - (cols * pitch) / 2;
    let off = '';
    for (let c = 0; c < cols; c++) {
      for (let rr = 0; rr < 7; rr++) off += `<circle cx="${r1(x0 + c * pitch + pitch / 2)}" cy="${r1(top + rr * pitch + pitch / 2)}" r="1.5"/>`;
    }
    svg += `<g fill="${C.cream}" opacity=".1">${off}</g>`;
    glyphs.forEach((g, j) => {
      const gx = x0 + g.col * pitch;
      if (!/[0-9]/.test(g.ch)) {
        const dots = litDots(g.ch).map(({ c, r: rr }) => `<circle cx="${r1(gx + c * pitch + pitch / 2)}" cy="${r1(top + rr * pitch + pitch / 2)}" r="${r}"/>`).join('');
        svg += `<g fill="${C.lime}">${dots}</g>`;
        return;
      }
      const seq = [g.ch];
      for (let s = 1; s < spins; s++) seq.push(String(Math.floor(rnd() * 10)));
      seq.push(g.ch);
      const clipId = doc.uid('c');
      doc.def(`<clipPath id="${clipId}"><rect x="${r1(gx - 2)}" y="${top - 2}" width="${5 * pitch + 4}" height="${7 * pitch + 4}"/></clipPath>`);
      const strip = seq.map((d, s) => `<use href="#dg${d}" x="${r1(gx)}" y="${top + s * stepY}"/>`).join('');
      const delay = (0.35 + i * 0.22 + j * 0.13).toFixed(2);
      svg += `<g clip-path="url(#${clipId})"><g class="reel" fill="${C.lime}" style="animation-delay:${delay}s">${strip}</g></g>`;
    });
    svg += doc.text(F.mono, l1, { x: cx, y: 218, size: 12.5, fill: C.cream, anchor: 'middle', tracking: 0.14, opacity: 0.85 });
    svg += doc.text(F.mono, l2, { x: cx, y: 238, size: 12.5, fill: C.mute, anchor: 'middle', tracking: 0.14 });
    if (i) svg += `<line x1="${r1(56 + cellW * i)}" y1="102" x2="${r1(56 + cellW * i)}" y2="244" stroke="${C.line}" stroke-dasharray="2 6"/>`;
  });
  doc.add(svg);
  doc.add(fr.border);
  return doc;
}

// ---- tech-stack marquee -------------------------------------------------------------------
export function stack() {
  const W = 1200;
  const H = 236;
  const row1 = ['Kotlin 2.0', 'Jetpack Compose', 'Material 3', 'Room', 'Hilt', 'WorkManager', 'Glance', 'DataStore', 'Coroutines & Flow'];
  const row2 = ['Health Connect', 'Firebase Auth', 'Cloud Firestore', 'Cloud Functions', 'Cloud Messaging', 'App Check', 'Crashlytics', 'ZXing', 'NFC'];
  const doc = new Svg(W, H, {
    title: 'Tech stack',
    label: `Tech stack: ${row1.join(', ')}; ${row2.join(', ')}.`,
  });
  const fr = frame(doc, { rx: 28 });

  const sequence = (items, { font, size, tracking = 0, fill, y, sep, gap }) => {
    let x = 0;
    let svg = '';
    for (const item of items) {
      svg += doc.text(font, item, { x, y, size, tracking, fill });
      x += doc.measure(font, item, size, tracking) + gap;
      svg += sep(x);
      x += gap;
    }
    return { svg, width: x };
  };
  const capMid = (font, size, y) => y - ((font.capHeight / font.upm) * size) / 2;
  const s1y = 108;
  const s2y = 184;
  const a = sequence(row1, {
    font: F.display, size: 50, tracking: -0.02, fill: C.cream, y: s1y, gap: 30,
    sep: (x) => `<path d="${star(x, capMid(F.display, 50, s1y), 10)}" fill="${C.lime}"/>`,
  });
  const b = sequence(row2, {
    font: F.serif, size: 42, fill: C.soft, y: s2y, gap: 28,
    sep: (x) => `<circle cx="${r1(x)}" cy="${r1(capMid(F.serif, 42, s2y))}" r="4.5" fill="${C.pink}"/>`,
  });
  const repeat = (seq) => {
    let out = '';
    for (let k = 0; k * seq.width < W + seq.width; k++) out += `<g transform="translate(${r1(k * seq.width)} 0)">${seq.svg}</g>`;
    return out;
  };
  doc.style(
    `@keyframes left{to{transform:translateX(-${r1(a.width)}px)}}`,
    `@keyframes right{from{transform:translateX(-${r1(b.width)}px)}to{transform:translateX(0)}}`,
    `.mqA{animation:left ${(a.width / 46).toFixed(1)}s linear infinite}`,
    `.mqB{animation:right ${(b.width / 38).toFixed(1)}s linear infinite}`,
  );
  const fadeId = doc.uid('f');
  const maskId = doc.uid('m');
  doc.def(
    `<linearGradient id="${fadeId}" x1="0" x2="1"><stop offset="0" stop-color="#fff" stop-opacity="0"/><stop offset=".1" stop-color="#fff"/><stop offset=".9" stop-color="#fff"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient>`,
    `<mask id="${maskId}"><rect width="${W}" height="${H}" fill="url(#${fadeId})"/></mask>`,
  );
  doc.add(
    `<g clip-path="url(#${fr.clip})" mask="url(#${maskId})">` +
      `<g class="mqA">${repeat(a)}</g>` +
      `<g class="mqB" style="transform:translateX(-${r1(b.width)}px)">${repeat(b)}</g>` +
      '</g>',
  );
  doc.add(`<line x1="56" y1="${H / 2 + 8}" x2="${W - 56}" y2="${H / 2 + 8}" stroke="${C.line}" stroke-dasharray="2 7"/>`);
  doc.add(fr.border);
  return doc;
}

// ---- download button --------------------------------------------------------------------------
export function download() {
  const W = 500;
  const H = 128;
  const doc = new Svg(W, H, { title: 'Download APK', label: `Download the Alpha APK: version ${RELEASE.version}, ${RELEASE.size}, Android 10 and newer` });
  const pill = doc.uid('c');
  const sh = doc.uid('s');
  doc.def(
    `<clipPath id="${pill}"><rect x="2" y="2" width="${W - 4}" height="${H - 4}" rx="${(H - 4) / 2}"/></clipPath>`,
    `<linearGradient id="${sh}" x1="0" x2="1"><stop offset="0" stop-color="#fff" stop-opacity="0"/><stop offset=".5" stop-color="#fff" stop-opacity=".7"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient>`,
  );
  doc.style(
    `@keyframes sh{0%{transform:translateX(0)}55%,100%{transform:translateX(${W + 260}px)}}`,
    `.sh{animation:sh 3.8s ${EASE_IN_OUT} .8s infinite}`,
    '@keyframes bob{0%,100%{transform:translateY(-4px)}50%{transform:translateY(5px)}}',
    `.bob{animation:bob 1.5s ${EASE_IN_OUT} infinite}`,
    '@keyframes ring{0%{stroke-dashoffset:1;opacity:1}70%{stroke-dashoffset:0;opacity:1}88%,100%{stroke-dashoffset:0;opacity:0}}',
    '.ring{stroke-dasharray:1;animation:ring 2.6s cubic-bezier(.4,0,.2,1) infinite}',
  );
  doc.add(
    `<rect x="2" y="2" width="${W - 4}" height="${H - 4}" rx="${(H - 4) / 2}" fill="${C.cream}"/>`,
    `<g clip-path="url(#${pill})"><g class="sh"><rect x="-200" y="-10" width="150" height="${H + 20}" fill="url(#${sh})" transform="skewX(-20)"/></g></g>`,
    `<circle cx="64" cy="64" r="48" fill="${C.ink}"/>`,
    `<circle cx="64" cy="64" r="38" fill="none" stroke="${C.cream}" stroke-opacity=".12" stroke-width="3"/>`,
    `<circle class="ring" cx="64" cy="64" r="38" fill="none" stroke="${C.lime}" stroke-width="3" stroke-linecap="round" pathLength="1" transform="rotate(-90 64 64)"/>`,
    `<g class="bob" fill="none" stroke="${C.lime}" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"><path d="M64 46V76M52 65L64 77L76 65"/></g>`,
    `<path d="M50 88H78" stroke="${C.cream}" stroke-width="4" stroke-linecap="round" opacity=".55"/>`,
    doc.text(F.display, 'Download APK', { x: 134, y: 63, size: 34, fill: C.ink, tracking: -0.02 }),
    doc.text(F.mono, `v${RELEASE.version} · ${RELEASE.size.toUpperCase()} · ANDROID 10+`, { x: 135, y: 94, size: 15, fill: '#4A4F4C', tracking: 0.1 }),
  );
  return doc;
}

// ---- footer sign-off ------------------------------------------------------------------------------
export function footer() {
  const W = 1200;
  const H = 300;
  const doc = new Svg(W, H, { title: 'Made for two', label: 'Made for two. Alpha, CoupleFit, MIT licence, 2026.' });
  const fr = frame(doc, { rx: 28, flip: true });

  const y = 104;
  const size = 96;
  const k = size / 100;
  const cy = y + 22 * k;
  const left = 600 - 50 * k;
  const right = 600 + 50 * k;
  const lime = `M64 ${y}H318l12-24l14 50l12-38l9 12H${r1(left)}`;
  const pink = `M${W - 64} ${y}H${W - 318}l-12-24l-14 50l-12-38l-9 12H${r1(right)}`;
  const grad = doc.uid('h');
  doc.def(`<linearGradient id="${grad}" x1="0" x2="1"><stop offset="0" stop-color="${C.lime}"/><stop offset="1" stop-color="${C.pink}"/></linearGradient>`);
  const T = 8;
  // The loop starts on the finished frame (lines drawn, heart filled), beats, fades out,
  // then redraws, so frame 0 is always complete.
  doc.style(
    '@keyframes drawL{0%,62%{stroke-dashoffset:0;opacity:1}70%{stroke-dashoffset:0;opacity:0}70.1%{stroke-dashoffset:1;opacity:1}88%,100%{stroke-dashoffset:0;opacity:1}}',
    '@keyframes drawH{0%,62%{stroke-dashoffset:0;opacity:1}70%{stroke-dashoffset:0;opacity:0}70.1%,80%{stroke-dashoffset:1;opacity:1}94%,100%{stroke-dashoffset:0;opacity:1}}',
    '@keyframes fillH{0%,62%{opacity:1}70%,92%{opacity:0}100%{opacity:1}}',
    '@keyframes beatH{0%,4%{transform:scale(1)}9%{transform:scale(1.12)}14%{transform:scale(1)}19%{transform:scale(1.07)}24%,100%{transform:scale(1)}}',
    `.drawL{stroke-dasharray:1;animation:drawL ${T}s ${EASE_IN_OUT} infinite}`,
    `.drawH{stroke-dasharray:1;animation:drawH ${T}s ${EASE_IN_OUT} infinite}`,
    `.fillH{animation:fillH ${T}s ease-in-out infinite}`,
    `.beatH{animation:beatH ${T}s ease-in-out infinite;transform-box:fill-box;transform-origin:center}`,
  );
  const hp = heart(600, cy, size);
  doc.add(
    `<path class="drawL" d="${lime}" pathLength="1" fill="none" stroke="${C.lime}" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/>`,
    `<path class="drawL" d="${pink}" pathLength="1" fill="none" stroke="${C.pink}" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/>`,
    `<g class="beatH"><path class="fillH" d="${hp}" fill="url(#${grad})"/>` +
      `<path class="drawH" d="${hp}" pathLength="1" fill="none" stroke="url(#${grad})" stroke-width="3" stroke-linejoin="round"/></g>`,
  );
  doc.add(doc.text(F.serif, 'Made for two.', { x: 600, y: 236, size: 62, fill: C.cream, anchor: 'middle' }));
  doc.add(doc.text(F.mono, 'ALPHA · COUPLEFIT · MIT LICENSE · 2026', { x: 600, y: 274, size: 13, fill: C.mute, anchor: 'middle', tracking: 0.22 }));
  doc.add(fr.border);
  return doc;
}
