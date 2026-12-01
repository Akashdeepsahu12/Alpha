// Converts the <text> in the hand-made diagrams (pairing.svg, architecture.svg) to
// outlined Inter glyphs so every image in the README shares one typeface, and repairs
// their motion CSS so no element depends on an entrance animation to become visible.
// Idempotent: a second run finds nothing to change and leaves the files alone.
import { readFileSync, writeFileSync } from 'node:fs';
import { F, Svg } from './kit.mjs';

const INHERITED = ['font-size', 'font-weight', 'text-anchor', 'fill', 'letter-spacing'];
const attrsOf = (s) => Object.fromEntries([...s.matchAll(/([\w:-]+)="([^"]*)"/g)].map((m) => [m[1], m[2]]));
const decode = (s) => s.replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&amp;/g, '&');

// CSS: drop the system-font rule, and make sure frame 0 shows everything. One-shot
// entrances are removed (a browser may hold an offscreen image at t = 0, which would
// leave them hidden); infinite loops keep running with fill-mode "both" so a delayed
// loop does not flash before it starts.
function fixCss(svg) {
  return svg
    .replace(/\s*text\{font-family:[^}]*\}/, '')
    .replace(/(\.[\w-]+)\{([^{}]*)\}/g, (all, sel, body) => {
      if (!body.includes('animation:')) return all;
      let b = body.replace(/(^|;)opacity:0(;|$)/, '$1');
      const value = b.match(/animation:([^;]*)/)[1];
      if (!/\binfinite\b/.test(value)) b = b.replace(/;?animation:[^;]*/, '');
      else if (!/\b(forwards|backwards|both)\b/.test(value)) b = b.replace(/animation:([^;]*)/, 'animation:$1 both');
      return `${sel}{${b.replace(/^;|;$/g, '')}}`;
    });
}

export function retype(file) {
  const src = readFileSync(file, 'utf8');
  const out = fixCss(/<text[\s>]/.test(src) ? outline(file, src) : src);
  if (out === src) return false;
  const ids = [...out.matchAll(/\sid="([^"]+)"/g)].map((m) => m[1]);
  const dup = ids.find((id, i) => ids.indexOf(id) !== i);
  if (dup) throw new Error(`${file}: duplicate id "${dup}" after retyping`);
  writeFileSync(file, out);
  return true;
}

function outline(file, src) {
  const doc = new Svg(0, 0, { title: '' });
  const tag = /<(\/?)(\w+)([^>]*?)(\/?)>/g;
  const stack = [];
  let out = '';
  let last = 0;
  for (let m = tag.exec(src); m; m = tag.exec(src)) {
    const [, close, name, rest, selfClose] = m;
    if (name === 'g' && !selfClose) {
      if (close) stack.pop();
      else {
        const a = attrsOf(rest);
        stack.push(Object.fromEntries(INHERITED.filter((k) => k in a).map((k) => [k, a[k]])));
      }
      continue;
    }
    if (name !== 'text' || close) continue;
    const end = src.indexOf('</text>', tag.lastIndex);
    if (src.slice(tag.lastIndex, end).includes('<')) throw new Error(`${file}: nested markup in <text> is not supported`);
    const content = decode(src.slice(tag.lastIndex, end));
    const own = attrsOf(rest);
    const eff = Object.assign({}, ...stack, own);
    const size = parseFloat(eff['font-size'] ?? '16');
    const font = parseInt(eff['font-weight'] ?? '400', 10) >= 600 ? F.display : F.text;
    let svg = doc.text(font, content, {
      x: parseFloat(own.x ?? '0'),
      y: parseFloat(own.y ?? '0'),
      size,
      tracking: eff['letter-spacing'] ? parseFloat(eff['letter-spacing']) / size : 0,
      anchor: eff['text-anchor'] ?? 'start',
      fill: eff.fill ?? '#000',
    });
    const keep = ['class', 'style', 'opacity'].filter((k) => own[k]).map((k) => ` ${k}="${own[k]}"`).join('');
    if (keep) svg = `<g${keep}>${svg}</g>`;
    out += src.slice(last, m.index) + svg;
    last = end + '</text>'.length;
    tag.lastIndex = last;
  }
  out += src.slice(last);
  return out.replace(/<\/svg>\s*$/, `<defs>${[...doc.glyphs.values()].join('')}</defs></svg>`);
}
