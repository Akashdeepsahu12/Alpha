// Minimal OpenType reader for the README artwork.
//
// GitHub renders README images without web fonts, so every word in the artwork is
// converted to vector outlines here. Supports TrueType (glyf) and CFF outlines, the
// cmap (formats 4 and 12), advance widths, and pair kerning from GPOS or the legacy
// kern table. Ligatures and other GSUB features are intentionally not applied.
import { readFileSync } from 'node:fs';

const fmt = (n) => {
  const r = Math.round(n * 10) / 10;
  return Object.is(r, -0) ? '0' : String(r);
};

// Join numbers compactly: "12 -3 4" -> "12-3 4".
const nums = (...v) => v.map(fmt).join(' ').replace(/ -/g, '-');

export function loadFont(file, key) {
  const b = readFileSync(file);
  const v = new DataView(b.buffer, b.byteOffset, b.byteLength);
  const u8 = (o) => v.getUint8(o);
  const i8 = (o) => v.getInt8(o);
  const u16 = (o) => v.getUint16(o);
  const i16 = (o) => v.getInt16(o);
  const u32 = (o) => v.getUint32(o);
  const i32 = (o) => v.getInt32(o);
  const f2 = (o) => i16(o) / 16384;
  const tag = (o) => String.fromCharCode(b[o], b[o + 1], b[o + 2], b[o + 3]);

  const T = {};
  for (let i = 0, n = u16(4); i < n; i++) T[tag(12 + 16 * i)] = u32(12 + 16 * i + 8);

  const upm = u16(T.head + 18);
  const locFormat = i16(T.head + 50);
  const ascender = i16(T.hhea + 4);
  const descender = i16(T.hhea + 6);
  const nHM = u16(T.hhea + 34);
  let capHeight = Math.round(upm * 0.7);
  let xHeight = Math.round(upm * 0.5);
  if (T['OS/2'] !== undefined && u16(T['OS/2']) >= 2) {
    xHeight = i16(T['OS/2'] + 86);
    capHeight = i16(T['OS/2'] + 88);
  }
  const advance = (g) => u16(T.hmtx + 4 * Math.min(g, nHM - 1));

  // ---- cmap -------------------------------------------------------------
  const cmap = new Map();
  {
    let best = -1;
    let score = -1;
    for (let i = 0, n = u16(T.cmap + 2); i < n; i++) {
      const r = T.cmap + 4 + 8 * i;
      const pid = u16(r);
      const eid = u16(r + 2);
      const st = T.cmap + u32(r + 4);
      const f = u16(st);
      const s =
        pid === 3 && eid === 10 && f === 12 ? 4
        : pid === 0 && f === 12 ? 3
        : pid === 3 && eid === 1 && f === 4 ? 2
        : pid === 0 && f === 4 ? 1
        : -1;
      if (s > score) { score = s; best = st; }
    }
    if (u16(best) === 4) {
      const segX2 = u16(best + 6);
      const endO = best + 14;
      const startO = endO + segX2 + 2;
      const deltaO = startO + segX2;
      const rangeO = deltaO + segX2;
      for (let s = 0; s < segX2 / 2; s++) {
        const end = u16(endO + 2 * s);
        const start = u16(startO + 2 * s);
        const delta = i16(deltaO + 2 * s);
        const ro = u16(rangeO + 2 * s);
        for (let c = start; c <= end && c !== 0xffff; c++) {
          let g;
          if (ro === 0) g = (c + delta) & 0xffff;
          else {
            g = u16(rangeO + 2 * s + ro + 2 * (c - start));
            if (g) g = (g + delta) & 0xffff;
          }
          if (g) cmap.set(c, g);
        }
      }
    } else {
      for (let i = 0, n = u32(best + 12); i < n; i++) {
        const r = best + 16 + 12 * i;
        const sc = u32(r);
        const ec = u32(r + 4);
        const sg = u32(r + 8);
        for (let c = sc; c <= ec; c++) cmap.set(c, sg + (c - sc));
      }
    }
  }

  // ---- outlines: TrueType ----------------------------------------------
  function glyfContours(gid) {
    const o0 = locFormat === 0 ? u16(T.loca + 2 * gid) * 2 : u32(T.loca + 4 * gid);
    const o1 = locFormat === 0 ? u16(T.loca + 2 * gid + 2) * 2 : u32(T.loca + 4 * gid + 4);
    if (o1 <= o0) return [];
    const p0 = T.glyf + o0;
    const nc = i16(p0);
    if (nc >= 0) {
      const ends = [];
      for (let i = 0; i < nc; i++) ends.push(u16(p0 + 10 + 2 * i));
      let p = p0 + 12 + 2 * nc + u16(p0 + 10 + 2 * nc);
      const nPts = nc ? ends[nc - 1] + 1 : 0;
      const flags = [];
      while (flags.length < nPts) {
        const f = u8(p++);
        flags.push(f);
        if (f & 8) for (let rep = u8(p++); rep > 0; rep--) flags.push(f);
      }
      const xs = [];
      const ys = [];
      let c = 0;
      for (let i = 0; i < nPts; i++) {
        const f = flags[i];
        if (f & 2) { const d = u8(p++); c += f & 16 ? d : -d; }
        else if (!(f & 16)) { c += i16(p); p += 2; }
        xs.push(c);
      }
      c = 0;
      for (let i = 0; i < nPts; i++) {
        const f = flags[i];
        if (f & 4) { const d = u8(p++); c += f & 32 ? d : -d; }
        else if (!(f & 32)) { c += i16(p); p += 2; }
        ys.push(c);
      }
      const out = [];
      let s = 0;
      for (const e of ends) {
        const ct = [];
        for (let i = s; i <= e; i++) ct.push({ x: xs[i], y: ys[i], on: (flags[i] & 1) === 1 });
        out.push(ct);
        s = e + 1;
      }
      return out;
    }
    // Composite glyph: transform and merge the component contours.
    const out = [];
    let p = p0 + 10;
    for (let more = true; more; ) {
      const flags = u16(p);
      const cg = u16(p + 2);
      p += 4;
      let dx;
      let dy;
      if (flags & 1) { dx = i16(p); dy = i16(p + 2); p += 4; }
      else { dx = i8(p); dy = i8(p + 1); p += 2; }
      if (!(flags & 2)) { dx = 0; dy = 0; }
      let a = 1, bb = 0, cc = 0, d = 1;
      if (flags & 8) { a = d = f2(p); p += 2; }
      else if (flags & 0x40) { a = f2(p); d = f2(p + 2); p += 4; }
      else if (flags & 0x80) { a = f2(p); bb = f2(p + 2); cc = f2(p + 4); d = f2(p + 6); p += 8; }
      for (const ct of glyfContours(cg)) {
        out.push(ct.map((q) => ({ x: a * q.x + cc * q.y + dx, y: bb * q.x + d * q.y + dy, on: q.on })));
      }
      more = (flags & 0x20) !== 0;
    }
    return out;
  }

  function quadPath(contour) {
    if (!contour.length) return '';
    let pts = contour;
    const si = pts.findIndex((q) => q.on);
    if (si === -1) {
      const n = pts.length;
      pts = [{ x: (pts[0].x + pts[n - 1].x) / 2, y: (pts[0].y + pts[n - 1].y) / 2, on: true }, ...pts];
    } else {
      pts = [...pts.slice(si), ...pts.slice(0, si)];
    }
    const N = pts.length;
    let d = 'M' + nums(pts[0].x, -pts[0].y);
    for (let i = 1; i <= N; ) {
      const q = pts[i % N];
      if (q.on) {
        if (i < N) d += 'L' + nums(q.x, -q.y);
        i++;
        continue;
      }
      const nx = pts[(i + 1) % N];
      if (nx.on) {
        d += 'Q' + nums(q.x, -q.y, nx.x, -nx.y);
        i += 2;
      } else {
        d += 'Q' + nums(q.x, -q.y, (q.x + nx.x) / 2, -(q.y + nx.y) / 2);
        i += 1;
      }
    }
    return d + 'Z';
  }

  // ---- outlines: CFF ----------------------------------------------------
  let cffPath = null;
  if (T['CFF '] !== undefined) {
    const c = T['CFF '];
    const index = (o) => {
      const count = u16(o);
      if (!count) return { items: [], end: o + 2 };
      const os = u8(o + 2);
      const off = (i) => {
        let x = 0;
        for (let k = 0; k < os; k++) x = x * 256 + u8(o + 3 + i * os + k);
        return x;
      };
      const base = o + 2 + (count + 1) * os;
      const items = [];
      for (let i = 0; i < count; i++) items.push([base + off(i), base + off(i + 1)]);
      return { items, end: base + off(count) };
    };
    const dict = (s, e) => {
      const out = {};
      let ops = [];
      for (let p = s; p < e; ) {
        const b0 = u8(p);
        if (b0 <= 21) {
          let k = b0;
          p++;
          if (b0 === 12) k = 1200 + u8(p++);
          out[k] = ops;
          ops = [];
        } else if (b0 === 28) { ops.push(i16(p + 1)); p += 3; }
        else if (b0 === 29) { ops.push(i32(p + 1)); p += 5; }
        else if (b0 === 30) {
          let str = '';
          const nib = ['0', '1', '2', '3', '4', '5', '6', '7', '8', '9', '.', 'E', 'E-', '', '-', ''];
          p++;
          for (let done = false; !done; ) {
            const by = u8(p++);
            for (const n of [by >> 4, by & 15]) {
              if (n === 15) { done = true; break; }
              str += nib[n];
            }
          }
          ops.push(parseFloat(str));
        } else if (b0 >= 32 && b0 <= 246) { ops.push(b0 - 139); p++; }
        else if (b0 >= 247 && b0 <= 250) { ops.push((b0 - 247) * 256 + u8(p + 1) + 108); p += 2; }
        else if (b0 >= 251 && b0 <= 254) { ops.push(-(b0 - 251) * 256 - u8(p + 1) - 108); p += 2; }
        else p++;
      }
      return out;
    };
    const names = index(c + u8(c + 2));
    const tops = index(names.end);
    const strs = index(tops.end);
    const gsubrs = index(strs.end).items;
    const top = dict(...tops.items[0]);
    const charStrings = index(c + top[17][0]).items;
    const subrsOf = (priv) => {
      if (!priv) return [];
      const [size, off] = priv;
      const pd = dict(c + off, c + off + size);
      return pd[19] ? index(c + off + pd[19][0]).items : [];
    };
    let localFor = () => subrsOf(top[18]);
    if (top[1236]) {
      const fdSubrs = index(c + top[1236][0]).items.map(([s, e]) => subrsOf(dict(s, e)[18]));
      const fs = c + top[1237][0];
      const f = u8(fs);
      const fdOf = f === 0
        ? (g) => u8(fs + 1 + g)
        : (g) => {
            let fd = 0;
            for (let i = 0, n = u16(fs + 1); i < n; i++) {
              if (u16(fs + 3 + 3 * i) > g) break;
              fd = u8(fs + 5 + 3 * i);
            }
            return fd;
          };
      localFor = (g) => fdSubrs[fdOf(g)];
    }
    const bias = (n) => (n < 1240 ? 107 : n < 33900 ? 1131 : 32768);
    const localCache = new Map();

    cffPath = (gid) => {
      const lsubrs = localFor(gid);
      if (!localCache.has(lsubrs)) localCache.set(lsubrs, bias(lsubrs.length));
      const lBias = localCache.get(lsubrs);
      const gBias = bias(gsubrs.length);
      let d = '';
      let x = 0, y = 0, nStems = 0, haveWidth = false, open = false, ended = false;
      const st = [];
      const moveTo = (nx, ny) => { if (open) d += 'Z'; x = nx; y = ny; d += 'M' + nums(x, -y); open = true; };
      const lineTo = (nx, ny) => { x = nx; y = ny; d += 'L' + nums(x, -y); };
      const curveTo = (x1, y1, x2, y2, nx, ny) => { x = nx; y = ny; d += 'C' + nums(x1, -y1, x2, -y2, x, -y); };
      const stems = () => {
        if (st.length % 2 && !haveWidth) st.shift();
        haveWidth = true;
        nStems += st.length >> 1;
        st.length = 0;
      };
      const run = (s, e) => {
        for (let p = s; p < e && !ended; ) {
          const op = u8(p);
          if (op === 28) { st.push(i16(p + 1)); p += 3; continue; }
          if (op >= 32) {
            if (op <= 246) { st.push(op - 139); p += 1; }
            else if (op <= 250) { st.push((op - 247) * 256 + u8(p + 1) + 108); p += 2; }
            else if (op <= 254) { st.push(-(op - 251) * 256 - u8(p + 1) - 108); p += 2; }
            else { st.push(i32(p + 1) / 65536); p += 5; }
            continue;
          }
          p++;
          const n = st.length;
          switch (op) {
            case 1: case 3: case 18: case 23: stems(); break;
            case 19: case 20: stems(); p += (nStems + 7) >> 3; break;
            case 21:
              if (n > 2 && !haveWidth) st.shift();
              haveWidth = true;
              moveTo(x + st[0], y + st[1]);
              st.length = 0;
              break;
            case 22:
              if (n > 1 && !haveWidth) st.shift();
              haveWidth = true;
              moveTo(x + st[0], y);
              st.length = 0;
              break;
            case 4:
              if (n > 1 && !haveWidth) st.shift();
              haveWidth = true;
              moveTo(x, y + st[0]);
              st.length = 0;
              break;
            case 5:
              for (let i = 0; i + 1 < n; i += 2) lineTo(x + st[i], y + st[i + 1]);
              st.length = 0;
              break;
            case 6: case 7: {
              let h = op === 6;
              for (let i = 0; i < n; i++) { if (h) lineTo(x + st[i], y); else lineTo(x, y + st[i]); h = !h; }
              st.length = 0;
              break;
            }
            case 8:
              for (let i = 0; i + 5 < n; i += 6) {
                const x1 = x + st[i], y1 = y + st[i + 1], x2 = x1 + st[i + 2], y2 = y1 + st[i + 3];
                curveTo(x1, y1, x2, y2, x2 + st[i + 4], y2 + st[i + 5]);
              }
              st.length = 0;
              break;
            case 24: {
              let i = 0;
              for (; i + 6 <= n - 2; i += 6) {
                const x1 = x + st[i], y1 = y + st[i + 1], x2 = x1 + st[i + 2], y2 = y1 + st[i + 3];
                curveTo(x1, y1, x2, y2, x2 + st[i + 4], y2 + st[i + 5]);
              }
              lineTo(x + st[i], y + st[i + 1]);
              st.length = 0;
              break;
            }
            case 25: {
              let i = 0;
              for (; i + 2 <= n - 6; i += 2) lineTo(x + st[i], y + st[i + 1]);
              const x1 = x + st[i], y1 = y + st[i + 1], x2 = x1 + st[i + 2], y2 = y1 + st[i + 3];
              curveTo(x1, y1, x2, y2, x2 + st[i + 4], y2 + st[i + 5]);
              st.length = 0;
              break;
            }
            case 26: {
              let i = 0;
              let dx1 = 0;
              if (n % 2) { dx1 = st[0]; i = 1; }
              for (; i + 3 < n; i += 4) {
                const x1 = x + dx1, y1 = y + st[i], x2 = x1 + st[i + 1], y2 = y1 + st[i + 2];
                curveTo(x1, y1, x2, y2, x2, y2 + st[i + 3]);
                dx1 = 0;
              }
              st.length = 0;
              break;
            }
            case 27: {
              let i = 0;
              let dy1 = 0;
              if (n % 2) { dy1 = st[0]; i = 1; }
              for (; i + 3 < n; i += 4) {
                const x1 = x + st[i], y1 = y + dy1, x2 = x1 + st[i + 1], y2 = y1 + st[i + 2];
                curveTo(x1, y1, x2, y2, x2 + st[i + 3], y2);
                dy1 = 0;
              }
              st.length = 0;
              break;
            }
            case 30: case 31: {
              let h = op === 31;
              for (let i = 0; i + 3 < n; ) {
                const last = n - i === 5;
                if (h) {
                  const x1 = x + st[i], y1 = y, x2 = x1 + st[i + 1], y2 = y1 + st[i + 2];
                  curveTo(x1, y1, x2, y2, x2 + (last ? st[i + 4] : 0), y2 + st[i + 3]);
                } else {
                  const x1 = x, y1 = y + st[i], x2 = x1 + st[i + 1], y2 = y1 + st[i + 2];
                  curveTo(x1, y1, x2, y2, x2 + st[i + 3], y2 + (last ? st[i + 4] : 0));
                }
                i += last ? 5 : 4;
                h = !h;
              }
              st.length = 0;
              break;
            }
            case 10: {
              const [s2, e2] = lsubrs[st.pop() + lBias];
              run(s2, e2);
              break;
            }
            case 29: {
              const [s2, e2] = gsubrs[st.pop() + gBias];
              run(s2, e2);
              break;
            }
            case 11:
              return;
            case 14:
              if (n > 0 && !haveWidth) st.shift();
              haveWidth = true;
              if (open) d += 'Z';
              open = false;
              ended = true;
              return;
            case 12: {
              const op2 = u8(p++);
              const a = st.slice();
              st.length = 0;
              if (op2 === 35) {
                let cx = x, cy = y;
                for (let k = 0; k < 12; k += 6) {
                  const x1 = cx + a[k], y1 = cy + a[k + 1], x2 = x1 + a[k + 2], y2 = y1 + a[k + 3];
                  cx = x2 + a[k + 4]; cy = y2 + a[k + 5];
                  curveTo(x1, y1, x2, y2, cx, cy);
                }
              } else if (op2 === 34) {
                const y0 = y;
                const x1 = x + a[0], x2 = x1 + a[1], y2 = y0 + a[2], x3 = x2 + a[3];
                curveTo(x1, y0, x2, y2, x3, y2);
                const x4 = x3 + a[4], x5 = x4 + a[5], x6 = x5 + a[6];
                curveTo(x4, y2, x5, y0, x6, y0);
              } else if (op2 === 36) {
                const y0 = y;
                const x1 = x + a[0], y1 = y0 + a[1], x2 = x1 + a[2], y2 = y1 + a[3], x3 = x2 + a[4];
                curveTo(x1, y1, x2, y2, x3, y2);
                const x4 = x3 + a[5], x5 = x4 + a[6], y5 = y2 + a[7], x6 = x5 + a[8];
                curveTo(x4, y2, x5, y5, x6, y0);
              } else if (op2 === 37) {
                const x0 = x, y0 = y;
                let cx = x, cy = y;
                const pts = [];
                for (let k = 0; k < 10; k += 2) { cx += a[k]; cy += a[k + 1]; pts.push([cx, cy]); }
                const ddx = cx - x0, ddy = cy - y0;
                const last = Math.abs(ddx) > Math.abs(ddy) ? [cx + a[10], y0] : [x0, cy + a[10]];
                curveTo(pts[0][0], pts[0][1], pts[1][0], pts[1][1], pts[2][0], pts[2][1]);
                curveTo(pts[3][0], pts[3][1], pts[4][0], pts[4][1], last[0], last[1]);
              }
              break;
            }
            default:
              st.length = 0;
          }
        }
      };
      const [s, e] = charStrings[gid];
      run(s, e);
      if (open) d += 'Z';
      return d;
    };
  }

  // ---- kerning ------------------------------------------------------------
  const kernCache = new Map();
  let gposLookups = null;
  if (T.GPOS !== undefined) {
    const g = T.GPOS;
    const fl = g + u16(g + 6);
    const ll = g + u16(g + 8);
    const idx = new Set();
    for (let i = 0, n = u16(fl); i < n; i++) {
      const rec = fl + 2 + 6 * i;
      if (tag(rec) !== 'kern') continue;
      const f = fl + u16(rec + 4);
      for (let j = 0, m = u16(f + 2); j < m; j++) idx.add(u16(f + 4 + 2 * j));
    }
    gposLookups = [];
    for (const li of [...idx].sort((a, z) => a - z)) {
      const L = ll + u16(ll + 2 + 2 * li);
      const type = u16(L);
      const subs = [];
      for (let s = 0, n = u16(L + 4); s < n; s++) {
        let st = L + u16(L + 6 + 2 * s);
        let t = type;
        if (t === 9) { t = u16(st + 2); st += u32(st + 4); }
        if (t === 2) subs.push(st);
      }
      if (subs.length) gposLookups.push(subs);
    }
  }
  const coverage = (cv, gid) => {
    if (u16(cv) === 1) {
      let lo = 0, hi = u16(cv + 2) - 1;
      while (lo <= hi) {
        const m = (lo + hi) >> 1;
        const gm = u16(cv + 4 + 2 * m);
        if (gm === gid) return m;
        if (gm < gid) lo = m + 1; else hi = m - 1;
      }
      return -1;
    }
    for (let i = 0, n = u16(cv + 2); i < n; i++) {
      const r = cv + 4 + 6 * i;
      if (gid >= u16(r) && gid <= u16(r + 2)) return u16(r + 4) + gid - u16(r);
    }
    return -1;
  };
  const classOf = (cd, gid) => {
    if (u16(cd) === 1) {
      const start = u16(cd + 2);
      return gid >= start && gid < start + u16(cd + 4) ? u16(cd + 6 + 2 * (gid - start)) : 0;
    }
    for (let i = 0, n = u16(cd + 2); i < n; i++) {
      const r = cd + 4 + 6 * i;
      if (gid >= u16(r) && gid <= u16(r + 2)) return u16(r + 4);
    }
    return 0;
  };
  const vrSize = (f) => { let s = 0; for (let k = 0; k < 8; k++) if (f & (1 << k)) s += 2; return s; };
  const xAdv = (p, f) => (f & 4 ? i16(p + (f & 1 ? 2 : 0) + (f & 2 ? 2 : 0)) : 0);

  let legacyKern = null;
  if (!gposLookups && T.kern !== undefined) {
    legacyKern = new Map();
    let p = T.kern + 4;
    for (let t = 0, n = u16(T.kern + 2); t < n; t++) {
      const len = u16(p + 2);
      const cov = u16(p + 4);
      if (cov >> 8 === 0 && cov & 1) {
        for (let i = 0, m = u16(p + 6); i < m; i++) {
          const e = p + 14 + 6 * i;
          legacyKern.set(u16(e) * 65536 + u16(e + 2), i16(e + 4));
        }
      }
      p += len;
    }
  }

  function kern(l, r) {
    const k = l * 65536 + r;
    if (kernCache.has(k)) return kernCache.get(k);
    let total = 0;
    if (gposLookups) {
      for (const subs of gposLookups) {
        for (const st of subs) {
          const f = u16(st);
          const ci = coverage(st + u16(st + 2), l);
          if (ci < 0) continue;
          const vf1 = u16(st + 4);
          const vf2 = u16(st + 6);
          const s1 = vrSize(vf1);
          const s2 = vrSize(vf2);
          if (f === 1) {
            const ps = st + u16(st + 10 + 2 * ci);
            const rec = 2 + s1 + s2;
            let lo = 0, hi = u16(ps) - 1, hit = false;
            while (lo <= hi) {
              const m = (lo + hi) >> 1;
              const g2 = u16(ps + 2 + rec * m);
              if (g2 === r) { total += xAdv(ps + 4 + rec * m, vf1); hit = true; break; }
              if (g2 < r) lo = m + 1; else hi = m - 1;
            }
            if (hit) break;
          } else if (f === 2) {
            const c1 = classOf(st + u16(st + 8), l);
            const c2 = classOf(st + u16(st + 10), r);
            total += xAdv(st + 16 + (c1 * u16(st + 14) + c2) * (s1 + s2), vf1);
            break;
          }
        }
      }
    } else if (legacyKern) {
      total = legacyKern.get(k) ?? 0;
    }
    kernCache.set(k, total);
    return total;
  }

  // ---- public API -----------------------------------------------------------
  const pathCache = new Map();
  const path = (gid) => {
    if (!pathCache.has(gid)) {
      pathCache.set(gid, cffPath ? cffPath(gid) : glyfContours(gid).map(quadPath).join(''));
    }
    return pathCache.get(gid);
  };
  const glyph = (cp) => {
    const g = cmap.get(cp);
    if (g === undefined) throw new Error(`${key}: no glyph for U+${cp.toString(16).toUpperCase().padStart(4, '0')}`);
    return g;
  };

  /** Lays out a single line. Positions are in font units; `scale` converts to px. */
  function layout(str, { size, tracking = 0, kerning = true } = {}) {
    const glyphs = [];
    let x = 0;
    let prev = null;
    for (const ch of str) {
      const gid = glyph(ch.codePointAt(0));
      if (prev !== null && kerning) x += kern(prev, gid);
      glyphs.push({ gid, x, ch });
      x += advance(gid) + tracking * upm;
      prev = gid;
    }
    if (glyphs.length) x -= tracking * upm;
    const scale = size / upm;
    return { glyphs, width: x * scale, scale };
  }

  return { key, upm, ascender, descender, capHeight, xHeight, advance, path, glyph, kern, layout };
}
