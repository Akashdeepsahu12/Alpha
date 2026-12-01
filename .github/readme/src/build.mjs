// Builds the README artwork in .github/readme/ from source.
//
//   node .github/readme/src/build.mjs            # every scene
//   node .github/readme/src/build.mjs hero stats # only the named scenes
//
// Needs Node 18+ and the fonts bundled with Android Studio (see kit.mjs). Set
// ANDROID_STUDIO_DIR if Android Studio is not in the default Windows location.
import { writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { hero } from './scenes/hero.mjs';
import { CHAPTERS, chapter, stats, stack, download, footer } from './scenes/cards.mjs';
import { showcase } from './scenes/showcase.mjs';
import { features } from './scenes/features.mjs';
import { privacy } from './scenes/privacy.mjs';
import { release } from './scenes/release.mjs';
import { manifesto } from './scenes/manifesto.mjs';
import { pairing } from './scenes/pairing.mjs';
import { terminal } from './scenes/terminal.mjs';
import { install } from './scenes/install.mjs';
import { timeline } from './scenes/timeline.mjs';
import { retype } from './retype.mjs';

const out = fileURLToPath(new URL('../', import.meta.url));

const scenes = {
  hero: () => [['hero.svg', hero()]],
  release: () => [['release.svg', release()]],
  manifesto: () => [['manifesto.svg', manifesto()]],
  pairing: () => [['pairing.svg', pairing()]],
  terminal: () => [['terminal.svg', terminal()]],
  install: () => [['install.svg', install()]],
  timeline: () => [['timeline.svg', timeline()]],
  chapters: () => CHAPTERS.map((ch, i) => [`chapter-${ch.slug}.svg`, chapter(i)]),
  stats: () => [['stats.svg', stats()]],
  showcase: () => [['showcase.svg', showcase()]],
  features: () => [['features.svg', features()]],
  privacy: () => [['privacy.svg', privacy()]],
  stack: () => [['stack.svg', stack()]],
  download: () => [['download.svg', download()]],
  footer: () => [['footer.svg', footer()]],
};

const wanted = process.argv.slice(2);

// The architecture diagram predates this generator; its text and motion CSS are fixed up
// in place (a no-op once done).
if (!wanted.length || wanted.includes('retype')) {
  for (const file of ['architecture.svg']) {
    console.log(`${file.padEnd(28)} ${retype(out + file) ? 'updated' : 'up to date'}`);
  }
}

for (const [name, make] of Object.entries(scenes)) {
  if (wanted.length && !wanted.includes(name)) continue;
  for (const [file, doc] of make()) {
    const svg = String(doc);
    writeFileSync(out + file, svg);
    console.log(`${file.padEnd(28)} ${(svg.length / 1024).toFixed(1).padStart(6)} KB`);
  }
}
