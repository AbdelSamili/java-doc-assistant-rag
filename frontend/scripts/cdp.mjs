// Pilotage minimal de Chrome sans interface par le protocole DevTools (WebSocket natif de Node 22+).
// Utilisé par screenshots.mjs ; aucune dépendance npm (pas de Playwright ni de navigateur téléchargé).
import { spawn } from 'node:child_process';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const CHROME_CANDIDATES = [
  process.env.CHROME_PATH,
  'C:/Program Files/Google/Chrome/Application/chrome.exe',
  'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  '/usr/bin/google-chrome',
  '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
].filter(Boolean);

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

async function findChrome() {
  const { existsSync } = await import('node:fs');
  const path = CHROME_CANDIDATES.find((candidate) => existsSync(candidate));
  if (!path) {
    throw new Error('Chrome introuvable : définir CHROME_PATH');
  }
  return path;
}

/** Lance Chrome sans interface et renvoie une session CDP sur un nouvel onglet. */
export async function launch({ port = 9333 } = {}) {
  const profile = mkdtempSync(join(tmpdir(), 'jda-chrome-'));
  const chrome = spawn(await findChrome(), [
    '--headless=new',
    `--remote-debugging-port=${port}`,
    `--user-data-dir=${profile}`,
    '--no-first-run',
    '--no-default-browser-check',
    '--disable-extensions',
    '--hide-scrollbars',
    'about:blank',
  ]);
  let version;
  for (let attempt = 0; attempt < 50 && !version; attempt++) {
    await sleep(200);
    version = await fetch(`http://127.0.0.1:${port}/json/version`).then((r) => r.json()).catch(() => undefined);
  }
  if (!version) {
    chrome.kill();
    throw new Error('Chrome ne répond pas sur le port de débogage');
  }
  const targets = await fetch(`http://127.0.0.1:${port}/json/list`).then((r) => r.json());
  const page = targets.find((target) => target.type === 'page');
  const socket = new WebSocket(page.webSocketDebuggerUrl);
  await new Promise((resolve, reject) => {
    socket.onopen = resolve;
    socket.onerror = reject;
  });

  let nextId = 0;
  const waiting = new Map();
  const listeners = new Set();
  socket.onmessage = (event) => {
    const message = JSON.parse(event.data);
    if (message.id && waiting.has(message.id)) {
      const { resolve, reject } = waiting.get(message.id);
      waiting.delete(message.id);
      message.error ? reject(new Error(message.error.message)) : resolve(message.result);
    } else if (message.method) {
      listeners.forEach((listener) => listener(message));
    }
  };

  const send = (method, params = {}) =>
    new Promise((resolve, reject) => {
      const id = ++nextId;
      waiting.set(id, { resolve, reject });
      socket.send(JSON.stringify({ id, method, params }));
    });

  await send('Page.enable');
  await send('Runtime.enable');

  const session = {
    send,
    /** Taille de la fenêtre simulée (largeur CSS), mobile si moins de 768 px. */
    async viewport(width, height) {
      await send('Emulation.setDeviceMetricsOverride', {
        width,
        height,
        deviceScaleFactor: 1,
        mobile: width < 768,
      });
    },
    async emulateMedia(features) {
      await send('Emulation.setEmulatedMedia', { features });
    },
    async goto(url) {
      const loaded = new Promise((resolve) => {
        const listener = (message) => {
          if (message.method === 'Page.loadEventFired') {
            listeners.delete(listener);
            resolve();
          }
        };
        listeners.add(listener);
      });
      await send('Page.navigate', { url });
      await loaded;
    },
    async eval(expression) {
      const result = await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
      if (result.exceptionDetails) {
        throw new Error(result.exceptionDetails.exception?.description ?? 'Erreur JavaScript');
      }
      return result.result.value;
    },
    async waitFor(expression, timeoutMs = 15000) {
      const end = Date.now() + timeoutMs;
      while (Date.now() < end) {
        if (await session.eval(`Boolean(${expression})`)) {
          return;
        }
        await sleep(150);
      }
      throw new Error(`Délai dépassé en attendant : ${expression}`);
    },
    async screenshot() {
      const { data } = await send('Page.captureScreenshot', { format: 'png' });
      return Buffer.from(data, 'base64');
    },
    async close() {
      socket.close();
      chrome.kill();
      await sleep(300);
      rmSync(profile, { recursive: true, force: true, maxRetries: 5, retryDelay: 200 });
    },
    sleep,
  };
  return session;
}
