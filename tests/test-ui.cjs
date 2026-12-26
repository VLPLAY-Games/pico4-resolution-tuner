const fs = require('node:fs');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const path = require('node:path');

const html = fs.readFileSync(path.join(__dirname, '../assets/index.html'), 'utf8');
const script = html.match(/<script>([\s\S]*?)<\/script>/)[1];

class Element {
  constructor() {
    this.children = [];
    this.value = '';
    this.checked = false;
    this.hidden = false;
    this.disabled = false;
    this.className = '';
    this._text = '';
    this.dataset = {};
  }
  append(value) { this.children.push(value); }
  setAttribute(key, value) { this[key] = value; }
  set textContent(value) { this._text = value; this.children = []; }
  get textContent() { return this._text; }
}

const elements = new Map();
const get = id => {
  if (!elements.has(id)) elements.set(id, new Element());
  return elements.get(id);
};
const profiles = JSON.parse(fs.readFileSync(path.join(__dirname, '../assets/defaults.json'), 'utf8'));
const apps = Object.keys(profiles).map((packageName, index) => ({
  package: packageName,
  name: ['Beat Saber', 'Walkabout', 'Budget Cuts', 'FNaF', 'Moss', 'Moss II'][index],
  system: false,
  version: index === 0 ? '1.40.8_7379' : '2.0',
}));
const state = {profiles, original: {width: '1920', height: '1920'}};
const calls = [];
const confirmations = [];
let savedLanguage = 'en';
let testedFirmware = true;
let confirmResults = [];
let failStatus = false;
let automation = {enabled: false, running: false, retry: false};
const context = vm.createContext({
  document: {
    documentElement: {},
    getElementById: get,
    querySelectorAll: () => [],
    createElement: () => new Element(),
  },
  PicoNative: {
    call: input => {
      const request = JSON.parse(input);
      calls.push(request);
      if (request.action === 'automation') automation = {enabled: request.enabled, running: request.enabled, retry: request.retry};
      if (request.action === 'language') savedLanguage = request.value;
      if (request.action === 'save') state.profiles[request.package] = request.resolution;
      if (request.action === 'measure') {
        return JSON.stringify({ok: true, measurement: {
          available: true, width: 2304, height: 2304, time: '12-24 20:56:45.372',
        }});
      }
      if (request.action === 'status' && failStatus) return JSON.stringify({ok: false, error: 'Offline'});
      return JSON.stringify({
        ok: true, state, apps, automation, device: 'Test PICO', current: ['1920', '1920', '1920', '1920'],
        configuredHz: '90', reportedHz: '72.000000', language: savedLanguage,
        firmware: testedFirmware ? '5.9.9' : '5.13.0', testedFirmware,
      });
    },
  },
  setTimeout: fn => { fn(); },
  confirm: message => {
    confirmations.push(message);
    return confirmResults.length ? confirmResults.shift() : true;
  },
  console,
});
const run = code => vm.runInContext(code, context);
const settle = () => new Promise(resolve => setImmediate(resolve));

(async () => {
  run(script);
  await settle();
  assert.deepEqual(run('Object.keys(strings.en).sort().join()'), run('Object.keys(strings.ru).sort().join()'));
  assert.equal(get('count').textContent, '6 applications');
  assert.equal(get('title').textContent, 'Beat Saber');
  assert.match(get('gameVersion').textContent, /1.40.8_7379/);
  assert.equal(get('connection').textContent, 'ADB connected');
  assert.equal(get('message').textContent, '');
  assert.match(get('current').textContent, /Configured refresh rate: 90 Hz/);
  assert.match(get('current').textContent, /System-reported refresh rate: 72 Hz/);
  assert.match(get('current').textContent, /Game FPS: not measured/);
  assert.doesNotMatch(get('current').textContent, /000000/);
  assert.equal(run("formatHz('72.00001')"), '72');
  assert.equal(run("formatHz('garbage')"), 'Unknown');

  get('language').value = 'ru';
  await get('language').onchange();
  assert.equal(savedLanguage, 'ru');
  assert.equal(get('count').textContent, '6 приложений');
  assert.equal(get('connection').textContent, 'ADB подключён');
  await run('refresh()');
  assert.equal(get('language').value, 'ru');

  run("select('com.polyarc.MossGame')");
  assert.equal(get('resolution').value, 1680);
  get('resolution').value = '1700';
  await run('save()');
  assert.equal(state.profiles['com.polyarc.MossGame'], 1700);
  state.profiles['com.polyarc.MossGame'] = 1680;
  await run('refresh()');
  assert.equal(get('resolution').value, 1680);
  get('resolution').value = '9999';
  const beforeInvalid = calls.length;
  await run('save()');
  assert.equal(calls.length, beforeInvalid);
  assert.match(get('message').textContent, /1024/);

  get('resolution').value = '1650';
  await run('applyProfile(false)');
  const applied = calls.find(request => request.action === 'apply');
  assert.equal(applied.resolution, 1650);
  assert.equal(calls.some(request => request.action === 'launch'), false);
  await run('launch()');
  const launched = calls.find(request => request.action === 'launch');
  assert.equal(launched.package, 'com.polyarc.MossGame');

  confirmResults = [false];
  const beforeCancelled = calls.length;
  await run('launch()');
  assert.equal(calls.length, beforeCancelled);

  testedFirmware = false;
  await run('refresh()');
  assert.equal(get('firmwareWarning').hidden, false);
  assert.match(get('firmwareWarning').textContent, /5.13.0/);
  confirmResults = [true, false];
  const beforeDeclined = calls.length;
  await run('applyProfile(false)');
  assert.equal(calls.length, beforeDeclined);
  confirmResults = [true, true];
  await run('applyProfile(false)');
  assert.equal(calls.filter(request => request.action === 'apply').at(-1).allowUntested, true);

  get('search').value = 'Moss';
  run('render()');
  assert.equal(get('count').textContent, '2 приложений');
  await run('measure()');
  assert.match(get('measurement').textContent, /2304 × 2304/);
  get('language').value = 'en';
  await get('language').onchange();
  assert.match(get('measurement').textContent, /Latest buffer/);
  await run('restore()');
  assert.ok(calls.some(request => request.action === 'restore' && request.allowUntested));

  testedFirmware = true;
  await run('refresh()');
  assert.equal(get('autoEnabled').checked, false);
  assert.equal(get('autoRetry').disabled, true);
  get('autoEnabled').checked = true;
  confirmResults = [false];
  const beforeAutoCancelled = calls.length;
  await get('autoEnabled').onchange();
  assert.equal(calls.length, beforeAutoCancelled);
  assert.equal(get('autoEnabled').checked, false);
  get('autoEnabled').checked = true;
  await get('autoEnabled').onchange();
  assert.equal(automation.enabled, true);
  assert.equal(automation.retry, false);
  get('autoRetry').checked = true;
  await get('autoRetry').onchange();
  assert.equal(automation.retry, true);
  get('autoEnabled').checked = false;
  await get('autoEnabled').onchange();
  assert.equal(automation.enabled, false);
  assert.equal(get('autoRetry').disabled, true);

  failStatus = true;
  await run('refresh()');
  assert.equal(get('connection').textContent, 'ADB disconnected');
  assert.match(get('message').textContent, /Offline/);
  console.log('UI: PASS (languages, versions, Hz vs FPS, apply-only, launch, consent, restore, profiles, logs, errors)');
})().catch(error => { console.error(error); process.exitCode = 1; });
