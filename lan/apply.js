'use strict';

// Receiver: writes what came over the network (also android/…/LanApply.java).
// The new library and annotations were put together in the page (renderer/js/lan-plan.js);
// the sheet files are already downloaded. Before anything is replaced, the previous library
// and annotations go to _vor-abgleich; in "mirror" mode sheet files no longer used are moved
// there as well instead of being deleted.

const fs = require('fs');
const path = require('path');
const { SAFE_FILE, SAFE_ID } = require('./protocol');

const { writeAtomic, renameRetry } = require('../fsutil');

const fsp = fs.promises;

/**
 * paths: { dataDir, dbFile, filesDir, annDir }
 * db: library JSON text; ann: { pieceId: annotations JSON text }; keep: sheet files the new
 * library uses; mode: 'mirror' (replace everything) | 'add' (keep other pieces).
 */
async function applyReceive(paths, {
  db, ann = {}, keep = [], mode,
}) {
  JSON.parse(db); // never write a broken library
  // Everything the new library needs must be here before anything changes.
  for (const f of keep) {
    if (!SAFE_FILE.test(f) || !fs.existsSync(path.join(paths.filesDir, f))) throw Object.assign(new Error(`Notendatei fehlt: ${f}`), { code: 'missing' });
  }
  const backup = path.join(paths.dataDir, '_vor-abgleich');
  await fsp.rm(backup, { recursive: true, force: true });
  await fsp.mkdir(path.join(backup, 'Anmerkungen'), { recursive: true });
  await fsp.mkdir(path.join(backup, 'Noten'), { recursive: true });
  await fsp.mkdir(paths.annDir, { recursive: true });
  await fsp.mkdir(paths.filesDir, { recursive: true });
  await fsp.copyFile(paths.dbFile, path.join(backup, 'notenpult.json')).catch(() => {});
  for (const f of await fsp.readdir(paths.annDir)) {
    await fsp.copyFile(path.join(paths.annDir, f), path.join(backup, 'Anmerkungen', f)).catch(() => {});
  }

  const moved = [];
  try {
    if (mode === 'mirror') {
      const keepSet = new Set(keep);
      for (const f of await fsp.readdir(paths.filesDir)) {
        if (keepSet.has(f)) continue;
        const to = path.join(backup, 'Noten', f);
        if (await renameRetry(path.join(paths.filesDir, f), to).then(() => true, () => false)) moved.push(f);
      }
      for (const f of await fsp.readdir(paths.annDir)) {
        if (!Object.prototype.hasOwnProperty.call(ann, f.replace(/\.json$/, ''))) await fsp.rm(path.join(paths.annDir, f), { force: true });
      }
    }
    for (const [id, text] of Object.entries(ann)) {
      if (SAFE_ID.test(id)) await writeAtomic(path.join(paths.annDir, `${id}.json`), String(text));
    }
    await writeAtomic(paths.dbFile, db);
  } catch (err) {
    // Half written is worse than not at all: put back what was here (the dialog says nothing changed).
    await restore(paths, backup, moved).catch(() => {});
    throw err;
  }
}

/** Puts the library, annotations and moved sheet files back from _vor-abgleich. */
async function restore(paths, backup, moved) {
  const saved = new Set(await fsp.readdir(path.join(backup, 'Anmerkungen')).catch(() => []));
  for (const f of await fsp.readdir(paths.annDir).catch(() => [])) {
    if (!saved.has(f)) await fsp.rm(path.join(paths.annDir, f), { force: true }).catch(() => {});
  }
  for (const f of saved) {
    await writeAtomic(path.join(paths.annDir, f), await fsp.readFile(path.join(backup, 'Anmerkungen', f), 'utf8')).catch(() => {});
  }
  const oldDb = await fsp.readFile(path.join(backup, 'notenpult.json'), 'utf8').catch(() => null);
  if (oldDb != null) await writeAtomic(paths.dbFile, oldDb).catch(() => {});
  for (const f of moved) {
    await renameRetry(path.join(backup, 'Noten', f), path.join(paths.filesDir, f)).catch(() => {});
  }
}

/** Sheet files present here, { name: size }. */
async function localFiles(filesDir) {
  const out = {};
  for (const f of await fsp.readdir(filesDir).catch(() => [])) {
    if (!SAFE_FILE.test(f)) continue;
    const st = await fsp.stat(path.join(filesDir, f)).catch(() => null);
    if (st && st.isFile()) out[f] = st.size;
  }
  return out;
}

module.exports = { applyReceive, localFiles };
