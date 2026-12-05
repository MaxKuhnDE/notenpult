'use strict';

// Writing files safely on Windows: temp file + rename, writes to the same file one after the other.
// Virus scanners, the search indexer or cloud sync often hold a file that was just written for a moment;
// a rename onto it then fails with EPERM / EACCES / EBUSY (2.5.1: "Aus dem WLAN holen" stopped with
// "EPERM: operation not permitted, rename …\Anmerkungen\….json.tmp -> ….json"). So: try again for a while,
// and if the target still cannot be replaced, write it directly.

const fs = require('fs');
const path = require('path');

const RETRY_CODES = new Set(['EPERM', 'EACCES', 'EBUSY']);
const RETRY_MS = [30, 60, 120, 200, 300, 400, 500, 600, 800]; // ≈ 3 s in all

const queues = new Map();
let tmpCounter = 0;

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

/** Renames, trying again while Windows holds the file. */
async function renameRetry(from, to) {
  for (let attempt = 0; ; attempt++) {
    try {
      await fs.promises.rename(from, to);
      return;
    } catch (err) {
      if (!RETRY_CODES.has(err.code) || attempt >= RETRY_MS.length) throw err;
      await sleep(RETRY_MS[attempt]);
    }
  }
}

async function writeNow(file, text) {
  await fs.promises.mkdir(path.dirname(file), { recursive: true });
  // own temp name per write: two writers never share (and steal) one temp file
  tmpCounter += 1;
  const tmp = `${file}.${process.pid}-${tmpCounter}.tmp`;
  await fs.promises.writeFile(tmp, text, 'utf8');
  try {
    await renameRetry(tmp, file);
  } catch (err) {
    if (!RETRY_CODES.has(err.code)) {
      await fs.promises.rm(tmp, { force: true }).catch(() => {});
      throw err;
    }
    // still held: write over it in place (not atomic, but the content is complete when this returns)
    try {
      await fs.promises.writeFile(file, text, 'utf8');
    } finally {
      await fs.promises.rm(tmp, { force: true }).catch(() => {});
    }
  }
}

/** Writes text to file via a temp file; writes to the same file are serialized. */
function writeAtomic(file, text) {
  const key = path.resolve(file).toLowerCase();
  const prev = queues.get(key) || Promise.resolve();
  const next = prev.catch(() => {}).then(() => writeNow(file, text));
  queues.set(key, next);
  next.catch(() => {}).then(() => {
    if (queues.get(key) === next) queues.delete(key);
  });
  return next;
}

module.exports = { writeAtomic, renameRetry, RETRY_CODES };
