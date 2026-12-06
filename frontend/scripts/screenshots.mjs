// Captures d'écran de l'interface dans docs/screenshots/ (Chrome sans interface, protocole DevTools).
// Prérequis : backend en mode mock (LLM_PROVIDER=mock, mvn spring-boot:run) et `npm run dev`.
// Lancement : npm run screenshots  (APP_URL pour une autre adresse que http://localhost:5173).
import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { launch } from './cdp.mjs';

const APP_URL = process.env.APP_URL ?? 'http://localhost:5173';
const OUT = join(dirname(fileURLToPath(import.meta.url)), '..', '..', 'docs', 'screenshots');
// Question dont les 5 sources sont web (style guide, dev.java : URL seule) : aucun extrait de livre dans les
// captures versionnées (règle de droits d'auteur du projet). Vérifier avec /search si l'index change.
const QUESTION = 'How do I name type variables?';

const SIZES = [
  { width: 375, height: 812 },
  { width: 768, height: 1024 },
  { width: 1440, height: 900 },
];
const THEMES = ['light', 'dark'];

function url(theme, question) {
  const params = new URLSearchParams({ theme });
  if (question) {
    params.set('q', question);
  }
  return `${APP_URL}/?${params}`;
}

async function capture(session, name) {
  const file = join(OUT, `${name}.png`);
  writeFileSync(file, await session.screenshot());
  console.log(`  ${file}`);
}

mkdirSync(OUT, { recursive: true });
const session = await launch();
try {
  await session.emulateMedia([{ name: 'prefers-reduced-motion', value: 'reduce' }]);
  for (const theme of THEMES) {
    // État vide
    await session.viewport(1440, 900);
    await session.goto(url(theme));
    await session.waitFor("document.querySelector('.health__dot.is-up')");
    await session.sleep(300);
    await capture(session, `empty-1440-${theme}`);

    for (const { width, height } of SIZES) {
      await session.viewport(width, height);
      // ?q= est posée automatiquement en mode mock (l'interface le vérifie par /health).
      await session.goto(url(theme, QUESTION));
      await session.waitFor("document.querySelector('.answer')", 20000);
      if (await session.eval("document.querySelector('.source blockquote') !== null")) {
        throw new Error('Une source affiche un extrait de livre : changer QUESTION');
      }
      if (width >= 768) {
        // Référence [1] cliquée : la source est mise en évidence dans le panneau de droite.
        await session.eval("document.querySelector('.answer .ref')?.click()");
      }
      await session.eval("document.querySelector('.turn')?.scrollIntoView({ block: 'start' })");
      await session.sleep(400);
      await capture(session, `answer-${width}-${theme}`);
      if (width < 768) {
        await session.eval("document.querySelector('.answer .ref')?.click()");
        await session.waitFor("document.querySelector('.sheet--bottom')");
        await session.sleep(300);
        await capture(session, `sources-sheet-${width}-${theme}`);
      }
    }
  }
} finally {
  await session.close();
}
