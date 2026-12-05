// Error codes (renderer/js/errors.js): every code explained in docs/FEHLERCODES.md, errors from Windows and
// Android land on the right code, the person sees text + code + the technical detail.
'use strict';

const fs = require('node:fs');
const path = require('node:path');
const { pathToFileURL } = require('node:url');

const check = (label, ok, extra = '') => console.log(`${ok ? 'PASS' : 'FAIL'} ${label}${extra ? ` (${extra})` : ''}`);
const root = path.join(__dirname, '..');

(async () => {
  try {
    const { ERROR_CODES, errorInfo, errorText, codedMessage } = await import(pathToFileURL(path.join(root, 'renderer', 'js', 'errors.js')).href);
    const doc = fs.readFileSync(path.join(root, 'docs', 'FEHLERCODES.md'), 'utf8');
    const codes = [...new Set(Object.values(ERROR_CODES).map(([c]) => c))];
    const undocumented = codes.filter((c) => !doc.includes(`| ${c} |`));
    check('every code is explained in docs/FEHLERCODES.md', !undocumented.length, undocumented.join(', '));
    check('every code looks like NP-<letter><2 digits>', codes.every((c) => /^NP-[WDKX]\d\d$/.test(c)), codes.join(' '));
    // the codes the Android app writes into its texts itself are explained too
    const java = path.join(root, 'android', 'app', 'src', 'main', 'java', 'io', 'github', 'maxkuhnde', 'notenpult');
    const inJava = new Set();
    for (const f of fs.readdirSync(java)) for (const m of fs.readFileSync(path.join(java, f), 'utf8').matchAll(/Fehler (NP-[A-Z]\d\d)/g)) inJava.add(m[1]);
    check('codes in the Android app are known and explained', inJava.size >= 3 && [...inJava].every((c) => codes.includes(c) && doc.includes(`| ${c} |`)), [...inJava].join(' '));

    // the error from the report: Windows held an annotation file
    const eperm = errorInfo({
      ok: false, error: 'EPERM',
      message: "EPERM: operation not permitted, rename 'C:\Notenpult\Anmerkungen\be46.json.tmp' -> 'C:\Notenpult\Anmerkungen\be46.json'",
    });
    check('Windows EPERM on rename → NP-D01, explained, the technical message kept as detail',
      eperm.code === 'NP-D01' && /Virenscanner/.test(eperm.text) && /Anmerkungen/.test(eperm.detail), JSON.stringify(eperm));
    check('Android: errno name in the message → NP-D01 / NP-D02',
      errorInfo({ error: 'error', message: '/storage/x.json: open failed: EACCES (Permission denied)' }).code === 'NP-D01'
      && errorInfo({ error: 'error', message: 'write failed: ENOSPC (No space left on device)' }).code === 'NP-D02');
    check('WLAN codes: wrong code → NP-W01 (text without technical detail)',
      errorText({ error: 'code', message: 'code' }) === `${ERROR_CODES.code[1]} (Fehler NP-W01)`, errorText({ error: 'code', message: 'code' }));
    check('missing sheet file (Windows and Android) → NP-W08',
      errorInfo({ error: 'missing', message: 'Notendatei fehlt: a.pdf' }).code === 'NP-W08'
      && errorInfo({ error: 'error', message: 'Notendatei fehlt: a.pdf' }).code === 'NP-W08');
    const unknown = errorInfo({ error: 'error', message: 'Etwas Seltsames' });
    check('unknown error → NP-X00 with its own message', unknown.code === 'NP-X00' && unknown.text === 'Etwas Seltsames', JSON.stringify(unknown));
    check('no result at all → NP-X00', errorInfo(null).code === 'NP-X00' && errorText(undefined).includes('NP-X00'));
    check('camera message with code and reason', codedMessage('cameraBusy', 'Could not start video source')
      === `${ERROR_CODES.cameraBusy[1]} (Could not start video source) (Fehler NP-K03)`);
  } catch (err) {
    console.log(`FAIL ${err && err.stack ? err.stack : err}`);
  }
})();
