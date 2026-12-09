// Shared building blocks for the README artwork: palette, fonts, an SVG document
// builder that outlines text, the dot-matrix typeface, card frames and motion helpers.
//
// Motion rules used across every scene:
//   - Elements are fully visible in their static (un-animated) state, so the
//     prefers-reduced-motion rule below can switch every animation off safely.
//   - Entrances use an expo-out curve; loops use ease-in-out or linear.
import { existsSync } from 'node:fs';
import { loadFont } from './font.mjs';

export const C = {
  ink: '#121413',
  ink2: '#171A19',
  ink3: '#262928',
  line: '#2E3230',
  mute: '#8C918E',
  soft: '#A7ABA4',
  cream: '#EEEAE0',
  lime: '#E3F23C',
  pink: '#E0409A',
  green: '#3F6152',
  wine: '#5A0B36',
};

export const EASE_OUT = 'cubic-bezier(.16,1,.3,1)';
export const EASE_IN_OUT = 'cubic-bezier(.65,0,.35,1)';

// ---- release facts -------------------------------------------------------------
// The numbers the artwork repeats, in one place. Check them against the build and
// `app/src/test` on every release (see .agents/skills/alpha-release/SKILL.md).
export const RELEASE = {
  version: '2.1.0',
  code: 6,
  date: 'Dec 10, 2026',
  size: '36 MB',
  tests: 290,
  suites: 47,
  buildTime: '8m 8s', // `assembleRelease` on the release machine, 2026-12-02
};

// ---- fonts -------------------------------------------------------------------
// All four families are openly licensed (Inter, JetBrains Mono, Noto Serif: SIL OFL 1.1)
// and ship with Android Studio, so no download is needed to rebuild the artwork.
const STUDIO = process.env.ANDROID_STUDIO_DIR ?? 'C:/Program Files/Android/Android Studio';
const FONT_FILES = {
  display: ['s', `${STUDIO}/jbr/lib/fonts/Inter-SemiBold.otf`],
  text: ['r', `${STUDIO}/jbr/lib/fonts/Inter-Regular.otf`],
  serif: ['i', `${STUDIO}/plugins/design-tools/resources/layoutlib/data/fonts/NotoSerif-Italic.ttf`],
  mono: ['m', `${STUDIO}/jbr/lib/fonts/JetBrainsMono-Medium.ttf`],
};
export const F = {};
for (const [name, [key, file]] of Object.entries(FONT_FILES)) {
  if (!existsSync(file)) {
    throw new Error(`Font not found: ${file}\nSet ANDROID_STUDIO_DIR to your Android Studio install folder.`);
  }
  F[name] = loadFont(file, key);
}

// ---- small utilities ---------------------------------------------------------
export const r1 = (n) => String(Math.round(n * 10) / 10);
export const r2 = (n) => String(Math.round(n * 100) / 100);
export const esc = (s) =>
  s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
export const pct = (t, T) => `${+((t / T) * 100).toFixed(3)}%`;

const hex = (c) => [1, 3, 5].map((i) => parseInt(c.slice(i, i + 2), 16));
export function mix(a, b, t) {
  const A = hex(a);
  const B = hex(b);
  return '#' + A.map((v, i) => Math.round(v + (B[i] - v) * t).toString(16).padStart(2, '0')).join('');
}

/** Smooth path through points (Catmull-Rom converted to cubic Beziers). */
export function smooth(pts, tension = 1) {
  let d = `M${r1(pts[0][0])} ${r1(pts[0][1])}`;
  for (let i = 0; i < pts.length - 1; i++) {
    const p0 = pts[i - 1] ?? pts[i];
    const p1 = pts[i];
    const p2 = pts[i + 1];
    const p3 = pts[i + 2] ?? p2;
    const c1 = [p1[0] + ((p2[0] - p0[0]) / 6) * tension, p1[1] + ((p2[1] - p0[1]) / 6) * tension];
    const c2 = [p2[0] - ((p3[0] - p1[0]) / 6) * tension, p2[1] - ((p3[1] - p1[1]) / 6) * tension];
    d += `C${r1(c1[0])} ${r1(c1[1])} ${r1(c2[0])} ${r1(c2[1])} ${r1(p2[0])} ${r1(p2[1])}`;
  }
  return d.replace(/ -/g, '-');
}

/** Four-point star used as a separator glyph. */
export const star = (cx, cy, r) =>
  `M${r1(cx)} ${r1(cy - r)}Q${r1(cx + r * 0.16)} ${r1(cy - r * 0.16)} ${r1(cx + r)} ${r1(cy)}` +
  `Q${r1(cx + r * 0.16)} ${r1(cy + r * 0.16)} ${r1(cx)} ${r1(cy + r)}` +
  `Q${r1(cx - r * 0.16)} ${r1(cy + r * 0.16)} ${r1(cx - r)} ${r1(cy)}` +
  `Q${r1(cx - r * 0.16)} ${r1(cy - r * 0.16)} ${r1(cx)} ${r1(cy - r)}Z`;

/** Heart centred on (cx, cy), roughly `s` wide. */
export const heart = (cx, cy, s) => {
  const k = s / 100;
  const P = (x, y) => `${r1(cx + x * k)} ${r1(cy + y * k)}`;
  return `M${P(0, 34)}C${P(-12, 24)} ${P(-50, -2)} ${P(-50, -22)}C${P(-50, -40)} ${P(-36, -50)} ${P(-24, -50)}` +
    `C${P(-12, -50)} ${P(-4, -42)} ${P(0, -32)}C${P(4, -42)} ${P(12, -50)} ${P(24, -50)}` +
    `C${P(36, -50)} ${P(50, -40)} ${P(50, -22)}C${P(50, -2)} ${P(12, 24)} ${P(0, 34)}Z`;
};

/** Check mark centred on (cx, cy), `s` wide, for stroking. */
export const check = (cx, cy, s) =>
  `M${r1(cx - s * 0.5)} ${r1(cy + s * 0.02)}L${r1(cx - s * 0.14)} ${r1(cy + s * 0.36)}L${r1(cx + s * 0.52)} ${r1(cy - s * 0.34)}`;

// ---- timed windows -----------------------------------------------------------
/**
 * Keyframes for a property set that is "on" during [a, b) seconds of a T-second loop
 * and "off" otherwise, with `f`-second crossfades centred on each edge (wraps around).
 * Supported keys: opacity, fill, tx, ty, scale (numbers or #hex colours).
 */
export function windowKeyframes(name, T, a, b, on, off, f = 0.3) {
  const level = (t) => {
    let best = 0;
    for (const s of [-T, 0, T]) {
      const A = a + s;
      const B = b + s;
      let v = 0;
      if (t >= A - f / 2 && t <= B + f / 2) {
        v = 1;
        if (t < A + f / 2) v = Math.min(v, (t - (A - f / 2)) / f);
        if (t > B - f / 2) v = Math.min(v, (B + f / 2 - t) / f);
      }
      best = Math.max(best, v);
    }
    return Math.max(0, Math.min(1, best));
  };
  const times = new Set([0, T]);
  for (const t of [a - f / 2, a + f / 2, b - f / 2, b + f / 2]) {
    const m = ((t % T) + T) % T;
    times.add(m);
  }
  const frames = [...times].sort((x, y) => x - y).map((t) => `${pct(t, T)}{${style(on, off, level(t))}}`);
  return `@keyframes ${name}{${frames.join('')}}`;
}

/** windowKeyframes for several [a, b) windows of one loop (crossfades merge where they meet). */
export function windowsKeyframes(name, T, wins, on, off, f = 0.3) {
  const level = (t) => {
    let best = 0;
    for (const [a, b] of wins) {
      for (const s of [-T, 0, T]) {
        const A = a + s;
        const B = b + s;
        if (t < A - f / 2 || t > B + f / 2) continue;
        let v = 1;
        if (t < A + f / 2) v = Math.min(v, (t - (A - f / 2)) / f);
        if (t > B - f / 2) v = Math.min(v, (B + f / 2 - t) / f);
        best = Math.max(best, v);
      }
    }
    return Math.max(0, Math.min(1, best));
  };
  const times = new Set([0, T]);
  for (const [a, b] of wins) {
    for (const t of [a - f / 2, a + f / 2, b - f / 2, b + f / 2]) times.add(((t % T) + T) % T);
  }
  const frames = [...times].sort((x, y) => x - y).map((t) => `${pct(t, T)}{${style(on, off, level(t))}}`);
  return `@keyframes ${name}{${frames.join('')}}`;
}

/**
 * Keyframes from explicit [t, props] pairs of a T-second loop. Props: opacity, fill, tx, ty,
 * scale, rotate (deg), dash (stroke-dashoffset) and ease (timing of the segment that starts there).
 * Give t = 0 and t = T yourself so the loop closes on purpose.
 */
export function trackKeyframes(name, T, frames) {
  const body = frames
    .map(([t, p]) => {
      const out = [];
      if (p.opacity !== undefined) out.push(`opacity:${r2(p.opacity)}`);
      if (p.fill !== undefined) out.push(`fill:${p.fill}`);
      if (p.dash !== undefined) out.push(`stroke-dashoffset:${r2(p.dash)}`);
      const tf = [];
      if (p.tx !== undefined) tf.push(`translateX(${r1(p.tx)}px)`);
      if (p.ty !== undefined) tf.push(`translateY(${r1(p.ty)}px)`);
      if (p.scale !== undefined) tf.push(`scale(${r2(p.scale)})`);
      if (p.rotate !== undefined) tf.push(`rotate(${r1(p.rotate)}deg)`);
      if (tf.length) out.push(`transform:${tf.join(' ')}`);
      if (p.ease) out.push(`animation-timing-function:${p.ease}`);
      return `${pct(t, T)}{${out.join(';')}}`;
    })
    .join('');
  return `@keyframes ${name}{${body}}`;
}

function style(on, off, k) {
  const v = {};
  for (const key of Object.keys(on)) {
    const A = off[key];
    const B = on[key];
    v[key] = typeof B === 'string' ? mix(A, B, k) : A + (B - A) * k;
  }
  const out = [];
  if (v.opacity !== undefined) out.push(`opacity:${r2(v.opacity)}`);
  if (v.fill !== undefined) out.push(`fill:${v.fill}`);
  const tf = [];
  if (v.tx !== undefined) tf.push(`translateX(${r1(v.tx)}px)`);
  if (v.ty !== undefined) tf.push(`translateY(${r1(v.ty)}px)`);
  if (v.scale !== undefined) tf.push(`scale(${r2(v.scale)})`);
  if (tf.length) out.push(`transform:${tf.join(' ')}`);
  return out.join(';');
}

// ---- dot-matrix typeface -----------------------------------------------------
// 5x7 LED glyphs, the same construction as the counter on the app's Today screen.
const G = {
  0: ['.###.', '#...#', '#..##', '#.#.#', '##..#', '#...#', '.###.'],
  1: ['..#..', '.##..', '..#..', '..#..', '..#..', '..#..', '.###.'],
  2: ['.###.', '#...#', '....#', '...#.', '..#..', '.#...', '#####'],
  3: ['#####', '...#.', '..#..', '...#.', '....#', '#...#', '.###.'],
  4: ['...#.', '..##.', '.#.#.', '#..#.', '#####', '...#.', '...#.'],
  5: ['#####', '#....', '####.', '....#', '....#', '#...#', '.###.'],
  6: ['..##.', '.#...', '#....', '####.', '#...#', '#...#', '.###.'],
  7: ['#####', '....#', '...#.', '..#..', '.#...', '.#...', '.#...'],
  8: ['.###.', '#...#', '#...#', '.###.', '#...#', '#...#', '.###.'],
  9: ['.###.', '#...#', '#...#', '.####', '....#', '...#.', '.##..'],
  H: ['#...#', '#...#', '#...#', '#####', '#...#', '#...#', '#...#'],
  K: ['#...#', '#..#.', '#.#..', '##...', '#.#..', '#..#.', '#...#'],
  ',': ['..', '..', '..', '..', '##', '.#', '#.'],
  '.': ['.', '.', '.', '.', '.', '.', '#'],
  ' ': ['..', '..', '..', '..', '..', '..', '..'],
};
export const DOT_GLYPHS = G;

/** Column layout of a dot-matrix string: [{ ch, col, width }] with a one-column gap. */
export function dotLayout(str) {
  const out = [];
  let col = 0;
  for (const ch of str) {
    const g = G[ch];
    if (!g) throw new Error(`dot-matrix: no glyph for "${ch}"`);
    out.push({ ch, col, width: g[0].length });
    col += g[0].length + 1;
  }
  return { glyphs: out, cols: col - 1 };
}

/** Lit dots of one glyph as [{ c, r }] relative to its top-left cell. */
export const litDots = (ch) => {
  const out = [];
  G[ch].forEach((row, r) => [...row].forEach((v, c) => v === '#' && out.push({ c, r })));
  return out;
};

/**
 * Renders a dot-matrix string. Returns { svg, width, height, cols }. Lit dots are
 * grouped by absolute column so callers can stagger column-level animation.
 */
export function dotMatrix(str, { x, y, pitch, r, fill, off = true, offR = r * 0.42, offOpacity = 0.1, offFill = C.cream, colClass, colStyle }) {
  const { glyphs, cols } = dotLayout(str);
  const cx = (c) => r1(x + c * pitch + pitch / 2);
  const cy = (rr) => r1(y + rr * pitch + pitch / 2);
  let offSvg = '';
  if (off) {
    for (let c = 0; c < cols; c++) for (let rr = 0; rr < 7; rr++) offSvg += `<circle cx="${cx(c)}" cy="${cy(rr)}" r="${r1(offR)}"/>`;
    offSvg = `<g fill="${offFill}" opacity="${offOpacity}">${offSvg}</g>`;
  }
  const byCol = new Map();
  for (const g of glyphs) {
    for (const { c, r: rr } of litDots(g.ch)) {
      const col = g.col + c;
      if (!byCol.has(col)) byCol.set(col, '');
      byCol.set(col, byCol.get(col) + `<circle cx="${cx(col)}" cy="${cy(rr)}" r="${r1(r)}"/>`);
    }
  }
  let onSvg = '';
  for (const [col, dots] of [...byCol].sort((p, q) => p[0] - q[0])) {
    const cls = colClass ? ` class="${colClass(col)}"` : '';
    const st = colStyle ? ` style="${colStyle(col, cols)}"` : '';
    onSvg += cls || st ? `<g${cls}${st}>${dots}</g>` : dots;
  }
  return { svg: `${offSvg}<g fill="${fill}">${onSvg}</g>`, width: cols * pitch, height: 7 * pitch, cols };
}

// ---- document ------------------------------------------------------------------
const BASE_CSS =
  '@media (prefers-reduced-motion:reduce){*{animation:none!important;transition:none!important}}';

export class Svg {
  constructor(w, h, { title, label }) {
    this.w = w;
    this.h = h;
    this.title = title;
    this.label = label ?? title;
    this.glyphs = new Map();
    this.defs = [];
    this.css = new Set();
    this.parts = [];
    this.n = 0;
  }

  uid(prefix = 'u') {
    // The underscore keeps these apart from glyph ids (font key + base-36 glyph number):
    // "s2" was both the download button's shimmer gradient and Inter's "A", so the shimmer
    // resolved to a glyph path and never painted.
    this.n += 1;
    return `${prefix}_${this.n.toString(36)}`;
  }

  style(...rules) {
    for (const r of rules) this.css.add(r);
    return this;
  }

  def(...s) {
    this.defs.push(...s);
    return this;
  }

  add(...s) {
    this.parts.push(...s);
    return this;
  }

  glyphId(font, gid) {
    const id = font.key + gid.toString(36);
    if (!this.glyphs.has(id)) this.glyphs.set(id, `<path id="${id}" d="${font.path(gid)}"/>`);
    return id;
  }

  measure(font, str, size, tracking = 0) {
    return font.layout(str, { size, tracking }).width;
  }

  /**
   * Outlined text. `each(i, glyph, layout)` may return { cls, style } to wrap a letter
   * in its own group for animation (transform units are font units).
   */
  text(font, str, o) {
    const { size, tracking = 0 } = o;
    const L = font.layout(str, { size, tracking });
    let x = o.x;
    if (o.anchor === 'middle') x -= L.width / 2;
    else if (o.anchor === 'end') x -= L.width;
    const s = L.scale;
    const attrs = [`transform="translate(${r2(x)} ${r2(o.y)}) scale(${+s.toFixed(6)})"`];
    if (o.stroke) {
      attrs.push(`fill="none" stroke="${o.stroke}" stroke-width="${r1((o.strokeWidth ?? 1) / s)}"`);
    } else if (o.fill) {
      attrs.push(`fill="${o.fill}"`);
    }
    if (o.opacity !== undefined) attrs.push(`opacity="${o.opacity}"`);
    if (o.cls) attrs.push(`class="${o.cls}"`);
    if (o.style) attrs.push(`style="${o.style}"`);
    if (o.attrs) attrs.push(o.attrs);
    let inner = '';
    let li = 0;
    for (const g of L.glyphs) {
      if (/\s/.test(g.ch)) continue;
      const use = `<use href="#${this.glyphId(font, g.gid)}" x="${Math.round(g.x)}"/>`;
      const a = o.each?.(li, g, L);
      inner += a ? `<g${a.cls ? ` class="${a.cls}"` : ''}${a.style ? ` style="${a.style}"` : ''}>${use}</g>` : use;
      li += 1;
    }
    return `<g ${attrs.join(' ')}>${inner}</g>`;
  }

  /** Several runs on one baseline, each with its own font/size/fill. Returns { svg, width }. */
  runs(list, { x, y, anchor = 'start', gap = 0 }) {
    const widths = list.map((r) => this.measure(r.font, r.str, r.size, r.tracking ?? 0));
    const total = widths.reduce((a, b) => a + b, 0) + gap * (list.length - 1);
    let cx = anchor === 'middle' ? x - total / 2 : anchor === 'end' ? x - total : x;
    let svg = '';
    list.forEach((r, i) => {
      svg += this.text(r.font, r.str, { ...r, x: cx, y });
      cx += widths[i] + gap;
    });
    return { svg, width: total };
  }

  toString() {
    const css = [...this.css, BASE_CSS].join('');
    return (
      `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${this.w} ${this.h}" width="${this.w}" height="${this.h}" role="img" aria-label="${esc(this.label)}">` +
      `<title>${esc(this.title)}</title><style>${css}</style>` +
      `<defs>${[...this.glyphs.values()].join('')}${this.defs.join('')}</defs>` +
      this.parts.join('') +
      '</svg>'
    );
  }
}

// ---- frames ------------------------------------------------------------------------
/**
 * Dark rounded card with two breathing glows and a faint dot grid, matching the app's
 * Veri surfaces. `flip` swaps which corner gets the green and the wine glow.
 */
export function frame(doc, { rx = 28, flip = false, grid = true, glow = 1 } = {}) {
  const { w, h } = doc;
  const a = doc.uid('g');
  const b = doc.uid('g');
  const p = doc.uid('p');
  const [ca, cb] = flip ? [C.wine, C.green] : [C.green, C.wine];
  doc.def(
    `<radialGradient id="${a}" cx="12%" cy="0%" r="75%"><stop offset="0" stop-color="${ca}" stop-opacity="${r2(0.8 * glow)}"/><stop offset="1" stop-color="${ca}" stop-opacity="0"/></radialGradient>`,
    `<radialGradient id="${b}" cx="94%" cy="108%" r="75%"><stop offset="0" stop-color="${cb}" stop-opacity="${r2(0.9 * glow)}"/><stop offset="1" stop-color="${cb}" stop-opacity="0"/></radialGradient>`,
  );
  if (grid) {
    doc.def(`<pattern id="${p}" width="24" height="24" patternUnits="userSpaceOnUse"><circle cx="12" cy="12" r="1" fill="${C.cream}" fill-opacity=".045"/></pattern>`);
  }
  doc.style(
    '@keyframes breathe{0%,100%{opacity:.55}50%{opacity:1}}',
    '.glowA{animation:breathe 9s ease-in-out infinite}',
    '.glowB{animation:breathe 9s ease-in-out -4.5s infinite}',
  );
  doc.add(
    `<rect width="${w}" height="${h}" rx="${rx}" fill="${C.ink}"/>`,
    `<rect class="glowA" width="${w}" height="${h}" rx="${rx}" fill="url(#${a})"/>`,
    `<rect class="glowB" width="${w}" height="${h}" rx="${rx}" fill="url(#${b})"/>`,
    grid ? `<rect width="${w}" height="${h}" rx="${rx}" fill="url(#${p})"/>` : '',
  );
  return {
    border: `<rect x=".5" y=".5" width="${w - 1}" height="${h - 1}" rx="${rx - 0.5}" fill="none" stroke="${C.cream}" stroke-opacity=".07"/>`,
    clip: (() => {
      const id = doc.uid('c');
      doc.def(`<clipPath id="${id}"><rect width="${w}" height="${h}" rx="${rx}"/></clipPath>`);
      return id;
    })(),
  };
}

/** Bracketed mono kicker label, e.g. "[ BY THE NUMBERS ]". */
export function kicker(doc, str, { x, y, anchor = 'start', fill = C.mute, size = 14, cls, style } = {}) {
  return doc.text(F.mono, `[ ${str} ]`, { x, y, size, fill, anchor, tracking: 0.16, cls, style });
}
