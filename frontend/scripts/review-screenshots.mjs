// Captures de revue de l'interface (tous les états) dans docs/screenshots/<dossier>/.
// Prérequis : backend en mode mock et `npm run dev`. Lancement : node scripts/review-screenshots.mjs before|after
// /ask : 4 appels réels par thème (8 en tout, sous la limite de 10 par minute). PARTIAL réutilise une vraie réponse
// dont le statut est changé dans le navigateur ; l'erreur est simulée sans appeler l'API.
// Aucune source de livre dans les captures (droits d'auteur) : le script s'arrête si un extrait apparaît.
import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { launch } from './cdp.mjs';

const APP_URL = process.env.APP_URL ?? 'http://localhost:5173';
const OUT = join(dirname(fileURLToPath(import.meta.url)), '..', '..', 'docs', 'screenshots', process.argv[2] ?? 'review');
const QUESTION = 'How do I name type variables?';
const OFF_TOPIC = 'What is the best recipe for a chocolate cake?';

// Intercepte /ask dans la page : mode choisi par window.__askMode (real, partial, error).
const FETCH_STUB = `
(() => {
  const realFetch = window.fetch.bind(window);
  window.fetch = async (input, init) => {
    const url = typeof input === 'string' ? input : input.url;
    const mode = window.__askMode ?? 'real';
    if (!url.includes('/api/v1/ask') || mode === 'real') return realFetch(input, init);
    if (mode === 'error') {
      return new Response(JSON.stringify({ type: 'about:blank', title: 'Too Many Requests', status: 429 }), {
        status: 429,
        headers: { 'Content-Type': 'application/problem+json', 'Retry-After': '42' },
      });
    }
    const response = await realFetch(input, init);
    const body = await response.json();
    body.status = 'PARTIAL';
    body.answer.caveats = ['The indexed sources do not say how type variable names interact with Kotlin interop.'];
    return new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' } });
  };
})();`;

mkdirSync(OUT, { recursive: true });
const session = await launch();

async function capture(name) {
  const file = join(OUT, `${name}.png`);
  writeFileSync(file, await session.screenshot());
  console.log(`  ${file}`);
}

async function open(theme, width, height) {
  await session.viewport(width, height);
  await session.goto(`${APP_URL}/?theme=${theme}`);
  await session.waitFor("document.querySelector('.health__dot.is-up')");
  await session.sleep(300);
}

async function ask(question, mode, selector) {
  await session.eval(`window.__askMode = '${mode}'`);
  await session.eval(`(() => {
    const input = document.querySelector('#question');
    const setter = Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value').set;
    setter.call(input, ${JSON.stringify(question)});
    input.dispatchEvent(new Event('input', { bubbles: true }));
  })()`);
  await session.sleep(100);
  await session.eval("document.querySelector('#question').form.requestSubmit()");
  await session.waitFor(`document.querySelector('${selector}')`, 20000);
  if (await session.eval("document.querySelector('.source blockquote, .source__excerpt') !== null")) {
    throw new Error('Une source affiche un extrait de livre : changer la question');
  }
  await session.eval("document.querySelector('.turn:last-of-type')?.scrollIntoView({ block: 'start' })");
  await session.sleep(400);
}

try {
  await session.emulateMedia([{ name: 'prefers-reduced-motion', value: 'reduce' }]);
  await session.send('Page.addScriptToEvaluateOnNewDocument', { source: FETCH_STUB });
  for (const theme of ['light', 'dark']) {
    await open(theme, 1440, 900);
    await capture(`empty-1440-${theme}`);
    await session.eval("document.querySelector('#question').focus()");
    await ask(QUESTION, 'real', '.answer');
    await session.eval("document.querySelector('.answer .ref')?.click()");
    await session.sleep(300);
    await capture(`answer-1440-${theme}`);

    await open(theme, 1440, 900);
    await ask(QUESTION, 'partial', '.banner--warning');
    await capture(`partial-1440-${theme}`);

    await open(theme, 1440, 900);
    await ask(OFF_TOPIC, 'real', '.refused');
    await capture(`refused-1440-${theme}`);

    await open(theme, 1440, 900);
    await ask(QUESTION, 'error', '.banner--danger');
    await capture(`error-1440-${theme}`);

    await open(theme, 375, 812);
    await capture(`empty-375-${theme}`);
    await ask(QUESTION, 'real', '.answer');
    await capture(`answer-375-${theme}`);
  }
} finally {
  await session.close();
}
