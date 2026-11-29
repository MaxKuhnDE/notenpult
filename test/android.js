// The Android build in Chromium 93 (older than the tablet's WebView 95), see test/android/harness.js.
// Phase 1: import, view PDFs and images, draw with the finger, back button, update,
//          "Im WLAN teilen" (a friend's laptop pulls everything), export, import.
// Phase 2 (after the reload that follows the import): everything is as exported; then
//          "Aus dem WLAN holen" from another device, adding to the own pieces.
// Phase 3 (after the reload that follows receiving): the new piece is there.
(async () => {
  const T = window.__npTest;
  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
  const waitFor = async (fn, ms = 15000, what = 'condition') => {
    const t0 = Date.now();
    while (Date.now() - t0 < ms) {
      const v = fn();
      if (v) return v;
      await sleep(40);
    }
    throw new Error(`timeout waiting for ${what}`);
  };
  const $ = (s) => document.querySelector(s);
  const byText = (sel, text) => [...document.querySelectorAll(sel)].find((el) => el.textContent.includes(text));
  const check = (label, ok, extra = '') => console.log(`${ok ? 'PASS' : 'FAIL'} ${label}${extra ? ` (${extra})` : ''}`);
  const toastText = () => [...document.querySelectorAll('#toast-root .toast')].map((t) => t.textContent).join(' | ');
  const fire = (el, type, o) => el.dispatchEvent(new PointerEvent(type, { bubbles: true, cancelable: true, isPrimary: true, ...o }));
  const type = (el, value) => {
    el.value = value;
    el.dispatchEvent(new Event('input', { bubbles: true }));
  };
  const pagesReady = () => waitFor(() => !$('.viewer.loading') && $('.viewer .page canvas.sheet'), 20000, 'page render');
  const shot = async (name) => {
    await sleep(300);
    await T.capture(name);
  };
  /** Share of dark pixels on the rendered sheet – 0 means pdf.js or the image decoder drew nothing. */
  const ink = (canvas) => {
    const { data } = canvas.getContext('2d').getImageData(0, 0, canvas.width, canvas.height);
    let dark = 0;
    for (let i = 0; i < data.length; i += 16) if (data[i] < 128) dark++;
    return dark / (data.length / 16);
  };
  const fingerprint = (db) => JSON.stringify({
    pieces: db.pieces.map((p) => [p.id, p.title, p.genres, p.parts.map((x) => [x.name, x.pages.map((pg) => pg.file)])]),
    setlists: db.setlists.map((s) => [s.name, s.entries.map((e) => [e.pieceId, e.number])]),
    theme: db.settings.theme,
  });

  try {
    await waitFor(() => (window.__np && document.body.classList.contains('ready')) || $('#boot-panel'), 15000, 'app');
    check('app starts without error panel', !$('#boot-panel'), $('#boot-panel') ? $('#boot-panel').textContent : '');
    const ready = performance.getEntriesByName('notenpult-ready')[0];
    console.log(`PERF android-ready ${ready ? Math.round(ready.startTime) : -1}`);
    const { store } = window.__np;
    const { db } = store;
    check('Android backend in use', store.backend.kind === 'android');

    const phase = localStorage.getItem('np-test-phase') || '1';
    if (phase === '1') {
      // ---------- import single sheets (stands in for the Android file picker) ----------
      const dir = __SAMPLES_DIR__;
      window.__npTestPick = ['Florentiner Marsch.pdf', 'Florentiner Marsch - 2. Stimme.pdf', 'Böhmischer Traum.pdf', 'Polka Nr 5.png']
        .map((f) => `${dir}\\${f}`);
      await window.__np.processRecords(await store.backend.pick());
      const flo = db.pieces.find((p) => p.title === 'Florentiner Marsch');
      const bt = db.pieces.find((p) => p.title === 'Böhmischer Traum');
      const polka = db.pieces.find((p) => p.title === 'Polka Nr 5');
      check('import via bridge: 3 pieces, 2. Stimme linked', db.pieces.length === 3 && flo && flo.parts.length === 2,
        db.pieces.map((p) => `${p.title}/${p.parts.length}`).join(', '));
      const s = store.createSetlist('Frühjahrskonzert');
      store.addToSetlist(s.id, [flo.id], 47);
      store.addToSetlist(s.id, [bt.id], 12);
      store.db.ui.mode = 'library';
      store.commit('ui');
      await sleep(400);
      check('library saved through the bridge', JSON.parse(window.NotenpultAndroid.loadDb()).pieces.length === 3);
      await shot('android-01-library');

      // ---------- selection in A–Z: tap the icon, back button ends it ----------
      $('.lib-list .piece-row .piece-select').click();
      check('tapping the icon selects (A–Z)', !!$('.select-bar') && $('.select-count').textContent === '1 Stück ausgewählt');
      check('back button ends the selection first', window.__npBack() === true && !$('.select-bar'));

      // ---------- viewer: pdf.js 3.11, page turn, keep awake, fullscreen ----------
      window.__np.openViewer({ queue: [{ pieceId: flo.id, number: '47' }, { pieceId: bt.id, number: '12' }], start: 0, context: { kind: 'library' } });
      await pagesReady();
      const sheet = $('.viewer .page canvas.sheet');
      check('PDF page rendered by pdf.js 3.11', ink(sheet) > 0.01, `dark ${(ink(sheet) * 100).toFixed(1)} %, ${sheet.width}×${sheet.height}`);
      check('screen stays on in the viewer', window.__npAwake === true);
      await shot('android-02-viewer');

      // ---------- own layout for this piece and part; the long menu fits the tablet ----------
      $('.viewer [title="Ansicht & mehr"]').click();
      await waitFor(() => $('.menu-item'), 3000, 'menu');
      const menuBox = $('.menu').getBoundingClientRect();
      check('long menu fits the tablet screen (scrolls)', menuBox.top >= 0 && menuBox.bottom <= window.innerHeight,
        `${Math.round(menuBox.top)}–${Math.round(menuBox.bottom)} of ${window.innerHeight}, content ${$('.menu').scrollHeight}`);
      byText('.menu-item', 'Erste einzeln, dann je zwei').click();
      await sleep(150);
      await pagesReady();
      await store.flushSaves();
      const floSaved = JSON.parse(window.NotenpultAndroid.loadDb()).pieces.find((p) => p.id === flo.id);
      check('own layout for this part, saved through the bridge', document.querySelectorAll('.viewer .page').length === 1
        && floSaved.parts[0].layout === 'firstSingle', JSON.stringify(floSaved.parts[0].layout));
      $('.viewer [title="Ansicht & mehr"]').click();
      await waitFor(() => $('.menu-item'), 3000, 'menu');
      $('.menu-action').click(); // "Wie in den Einstellungen"
      await sleep(150);
      await pagesReady();
      const stage = $('.stage');
      const r = stage.getBoundingClientRect();
      fire(stage, 'pointerdown', { pointerId: 1, pointerType: 'touch', clientX: r.left + r.width * 0.7, clientY: r.top + r.height / 2, button: 0, buttons: 1 });
      await sleep(30);
      fire(stage, 'pointerup', { pointerId: 1, pointerType: 'touch', clientX: r.left + r.width * 0.7, clientY: r.top + r.height / 2, button: 0, buttons: 0 });
      await waitFor(() => $('.v-title').textContent.includes('Böhmischer Traum'), 8000, 'next piece').catch(() => {});
      await pagesReady();
      check('tap turns to the next piece', $('.v-title').textContent.includes('Böhmischer Traum'), $('.v-title').textContent);

      // ---------- remotes: volume keys from MainActivity (selfie shutter, scroll ring) ----------
      check('viewer takes the volume keys from Android', window.__npHwCapture === true);
      await sleep(200);
      window.__npHardwareKey('AudioVolumeDown');
      await waitFor(() => $('.v-title').textContent.includes('Florentiner'), 5000, 'volume down').catch(() => {});
      check('"Leiser" turns back', $('.v-title').textContent.includes('Florentiner Marsch'), $('.v-title').textContent);
      await pagesReady();
      await sleep(200);
      window.__npHardwareKey('AudioVolumeUp');
      await waitFor(() => $('.v-title').textContent.includes('Böhmischer Traum'), 5000, 'volume up').catch(() => {});
      check('"Lauter" turns the page', $('.v-title').textContent.includes('Böhmischer Traum'), $('.v-title').textContent);
      await pagesReady();
      $('.v-fs').click();
      await sleep(100);
      check('fullscreen button switches to immersive mode', window.__npFullscreen === true);
      $('.v-fs').click();
      await sleep(100);

      // ---------- drawing with the finger (the Tab S2 has no S Pen) ----------
      $('.viewer [title^="Zeichenmodus"]').click();
      const pg = $('.page .ink').getBoundingClientRect();
      const pts = [];
      for (let i = 0; i <= 20; i++) pts.push([pg.left + pg.width * (0.2 + i * 0.02), pg.top + pg.height * (0.3 + Math.sin(i / 3) * 0.03)]);
      fire(stage, 'pointerdown', { pointerId: 9, pointerType: 'touch', clientX: pts[0][0], clientY: pts[0][1], button: 0, buttons: 1 });
      for (const [x, y] of pts.slice(1)) fire(stage, 'pointermove', { pointerId: 9, pointerType: 'touch', clientX: x, clientY: y, buttons: 1 });
      fire(stage, 'pointerup', { pointerId: 9, pointerType: 'touch', clientX: pts[20][0], clientY: pts[20][1], button: 0, buttons: 0 });
      check('finger stroke in draw mode does not turn the page', $('.v-title').textContent.includes('Böhmischer Traum'));
      $('.viewer [title^="Zeichenmodus"]').click();
      await shot('android-03-drawn');

      // ---------- back button ----------
      check('back button closes the viewer', window.__npBack() === true && !$('.viewer'));
      check('volume keys belong to Android again', window.__npHwCapture === false);
      await sleep(1500); // debounced annotation save happens on close as well
      const saved = JSON.parse(window.NotenpultAndroid.loadAnnotations(bt.id) || '{"pages":{}}');
      check('annotation saved through the bridge', Object.values(saved.pages).some((list) => list.length === 1));
      check('screen may turn off again', window.__npAwake === false);
      check('back button on the overview leaves the app', window.__npBack() === false);

      // ---------- image sheet (createImageBitmap without "from-image" before Chrome 105) ----------
      window.__np.openViewer({ queue: [{ pieceId: polka.id, number: '' }], start: 0, context: { kind: 'library' } });
      await pagesReady();
      check('PNG sheet rendered', ink($('.viewer .page canvas.sheet')) > 0.01);
      window.__npBack();

      // ---------- update: APK from the GitHub release ----------
      $('.topbar .icon-btn:last-child').click();
      await waitFor(() => byText('.settings-modal .btn', 'Nach Updates suchen'), 5000, 'settings');
      byText('.settings-modal .btn', 'Nach Updates suchen').click();
      await waitFor(() => byText('.settings-modal .update-title', '99.0.0'), 8000, 'update found').catch(() => {});
      check('update check through the bridge', !!byText('.settings-modal .update-title', 'Version 99.0.0 ist verfügbar'),
        ($('.settings-modal .update-settings') || {}).textContent);
      await shot('android-04-settings');
      const install = byText('.settings-modal .btn', 'Jetzt aktualisieren');
      if (install) install.click();
      await waitFor(() => byText('.settings-modal .update-msg', 'Installieren'), 5000, 'apk').catch(() => {});
      const inst = window.__npInstalled || {};
      check('"Jetzt aktualisieren" downloads the APK with its checksum and opens the installer',
        inst.url === window.__npTestApkUrl && inst.digest === 'sha256:00ff' && !!byText('.settings-modal .update-msg', 'Android zeigt jetzt die Installation'),
        JSON.stringify(inst));

      // ---------- "Im WLAN teilen": a friend's laptop pulls the library from the tablet ----------
      byText('.settings-modal .btn', 'Teilen').click();
      const code = await waitFor(() => /^\d{4}$/.test(($('.lan-code') || {}).textContent) && $('.lan-code').textContent, 8000, 'code');
      const where = $('.lan-modal .muted.small').textContent;
      check('sharing shows code, device name and address', /Test-Tablet · Adresse: 127\.0\.0\.1/.test(where), where);
      check('screen stays on while sharing', window.__npAwake === true);
      const pulled = await T.lanPull(Number((where.match(/Port (\d+)/) || [])[1]), code);
      const ownFiles = Object.keys(JSON.parse(window.NotenpultAndroid.lanLocalFiles())).length;
      check('the laptop gets all pieces and sheet files unchanged', pulled.pieces === 3 && pulled.files === ownFiles && pulled.same
        && pulled.hostName === 'Test-Tablet', JSON.stringify(pulled));
      await waitFor(() => /Fertig: „Laptop eines Freundes“ hat die Noten geholt/.test($('.lan-status').textContent) && $('.lan-code').textContent !== code,
        5000, 'done').catch(() => {});
      check('tablet shows the finished transfer and a new code', /Fertig: „Laptop eines Freundes“/.test($('.lan-status').textContent)
        && $('.lan-code').textContent !== code, $('.lan-status').textContent);
      await shot('android-05-wlan-teilen');
      byText('.lan-modal .btn', 'Beenden').click();
      await sleep(200);
      check('screen may turn off after sharing', window.__npAwake === false);

      // ---------- export, change, import ----------
      db.settings.theme = 'dark';
      store.commit('settings');
      await sleep(300);
      localStorage.setItem('np-test-expected', fingerprint(db));
      byText('.settings-modal .btn', 'Exportieren').click();
      await waitFor(() => /Export gespeichert|Export fehlgeschlagen/.test(toastText()), 20000, 'export');
      check('export through the bridge', toastText().includes('Export gespeichert'), toastText());
      await store.deletePiece(polka.id);
      db.settings.theme = 'light';
      store.commit('settings');
      await sleep(300);
      localStorage.setItem('np-test-phase', '2');
      localStorage.setItem('np-last-version', '1.0.0'); // as if the app ran in 1.0.0 before
      byText('.settings-modal .btn', 'Importieren').click();
      await waitFor(() => byText('.modal .btn', 'Export-Datei wählen'), 5000, 'confirm');
      check('import dialog explains the Download folder', !!byText('.modal', 'Download'));
      byText('.modal .btn', 'Export-Datei wählen').click();
      await sleep(20000);
      check('import reloaded the app', false, toastText());
      await T.done();
      return;
    }

    if (phase === '3') {
      localStorage.removeItem('np-test-phase');
      await sleep(300);
      check('message after receiving', toastText().includes('Fertig: Noten von „WLAN-Testgerät“ hinzugefügt – jetzt 4 Stücke'), toastText());
      const abend = db.pieces.find((p) => p.title === 'Abendlied');
      check('the new piece came along, the own ones stayed', !!abend && db.pieces.length === 4 && db.setlists.length === 1);
      window.__np.openViewer({ queue: [{ pieceId: abend.id, number: '' }], start: 0, context: { kind: 'library' } });
      await pagesReady();
      check('its sheet opens', ink($('.viewer .page canvas.sheet')) > 0.01);

      // ---------- 2.1 in the tablet's Chromium: tuner, metronome; 2.5: face control natively ----------
      // Electron 14 does not apply the CSP to WebAssembly, the real WebView (Chrome ≤ 95) does: pdf.js decodes
      // JPEG 2000 / JBIG2 with WebAssembly, and Chrome < 97 only knows 'unsafe-eval' for it.
      const csp = (document.querySelector('meta[http-equiv="Content-Security-Policy"]') || {}).content || '';
      check('the WebView may compile WebAssembly (\'unsafe-eval\', Chrome < 97 knows nothing else)',
        /script-src[^;]*'unsafe-eval'/.test(csp) && !/wasm-unsafe-eval/.test(csp), csp);
      // 2.5: no MediaPipe in the WebView any more (more than 500 MB while loading – the Galaxy Tab S2 ended the app)
      let videoAsked = 0;
      const gum = navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);
      navigator.mediaDevices.getUserMedia = (c) => {
        if (c && c.video) videoAsked += 1;
        return gum(c);
      };
      const mpThere = await fetch('vendor/mediapipe/vision_bundle.mjs').then((r) => r.ok).catch(() => false);
      check('the Android bundle has no MediaPipe', !mpThere);
      db.settings.faceTurns = true;
      store.commit('settings');
      await waitFor(() => $('.face-pill') && !$('.face-pill').classList.contains('loading'), 8000, 'face control').catch(() => {});
      check('face control runs natively (FaceTracker + ML Kit), the page does not open the camera itself',
        !!$('.face-pill') && !$('.face-pill').classList.contains('error') && window.__npFaceDelegate?.() === 'ML Kit' && videoAsked === 0
        && !!window.__npFaceTimer && window.__npFaceOptions?.gesture === 'head' && window.__npFaceOptions?.preview === false,
      `${($('.face-pill') || {}).title} · ${window.__npFaceDelegate?.()} · ${JSON.stringify(window.__npFaceOptions)} · camera asked ${videoAsked}`);
      check('… at most 8 pictures a second', window.__npFaceOptions?.intervalMs >= 125, JSON.stringify(window.__npFaceOptions));
      db.settings.faceTurns = false;
      store.commit('settings');
      await sleep(100);
      check('switched off: the app lets go of the camera', !window.__npFaceTimer && !$('.face-pill'));
      // 2.2: the metronome on the sheet ticks in the old WebView too
      $('.v-bar .metronome-tool').click();
      const mt = await waitFor(() => $('.sheet-metronome'), 3000, 'metronome').catch(() => null);
      if (mt) mt.querySelector('.metro-play').click();
      await waitFor(() => mt && Number(mt.dataset.beats) >= 2, 8000, 'metronome beats').catch(() => {});
      check('metronome on the sheet: shown and ticking', !!mt && mt.classList.contains('running') && Number(mt.dataset.beats) >= 2,
        mt ? `${mt.className} · ${mt.dataset.beats}` : 'missing');
      $('.v-bar .metronome-tool').click();
      window.__npBack();
      // the test dialog: picture from the app, a head turn shows "Weiter"
      $('.topbar .icon-btn:last-child').click();
      const testBtn = await waitFor(() => byText('.settings-modal .btn', 'Testen'), 5000, 'settings').catch(() => null);
      if (testBtn) testBtn.click();
      const img = await waitFor(() => $('.face-modal img.face-video'), 3000, 'face test').catch(() => null);
      await waitFor(() => img && img.src.startsWith('data:image') && $('.face-modal .face-status').textContent === 'Aktiv', 3000, 'preview').catch(() => {});
      check('test dialog: picture from the app, "Aktiv"', !!img && img.src.startsWith('data:image')
        && $('.face-modal .face-status').textContent === 'Aktiv' && window.__npFaceOptions?.preview === true,
      img ? `${img.style.transform} · ${$('.face-modal .face-status').textContent}` : 'no dialog');
      // Where do "up" and "right" of the scene end up on screen? The app says: turn the raw picture by R degrees
      // clockwise to stand upright. On the raw picture the scene's up is then up turned back by R (2.5.0 had it upside down).
      const uprightProblems = [];
      for (const rot of [0, 90, 180, 270]) {
        window.__npFacePreview('data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7', rot);
        const m = new DOMMatrix(img.style.transform);
        const back = new DOMMatrix().rotate(-rot);
        const onScreen = (x, y) => {
          const raw = back.transformPoint(new DOMPoint(x, y));
          const p = m.transformPoint(raw);
          const o = m.transformPoint(new DOMPoint(0, 0));
          return [Math.round(p.x - o.x), Math.round(p.y - o.y)].map((v) => Math.sign(v));
        };
        const up = onScreen(0, -100).join();
        const right = onScreen(100, 0).join();
        if (up !== '0,-1' || right !== '-1,0') uprightProblems.push(`${rot}°: up → ${up}, right → ${right} (${img.style.transform})`);
        const box = img.parentElement.getBoundingClientRect();
        const r = img.getBoundingClientRect();
        if (r.width > box.width + 1 || r.height > box.height + 1) uprightProblems.push(`${rot}°: ${Math.round(r.width)}×${Math.round(r.height)} does not fit ${Math.round(box.width)}×${Math.round(box.height)}`);
      }
      check('… the picture stands upright for every rotation (up stays up), mirrored like a mirror, seen whole',
        !uprightProblems.length, uprightProblems.join(' · '));
      await waitFor(() => /ML Kit \(Android\) · \d+ ms pro Bild/.test(($('.face-modal .face-info') || {}).textContent || ''), 3000, 'info').catch(() => {});
      check('… says it is ML Kit and how long a picture takes', /ML Kit \(Android\) · 9 ms pro Bild/.test(($('.face-modal .face-info') || {}).textContent || ''),
        ($('.face-modal .face-info') || {}).textContent);
      window.__npTestFace = () => ({ yaw: 32 });
      await waitFor(() => $('.face-modal .face-action.show'), 3000, 'action').catch(() => {});
      check('… head turned: "Weiter"', ($('.face-modal .face-action') || {}).textContent === 'Weiter ▶', ($('.face-modal .face-action') || {}).textContent);
      check('… values for other gestures are not measured: "–"', /Mund: –/.test(($('.face-modal .face-values') || {}).textContent || ''),
        ($('.face-modal .face-values') || {}).textContent);
      window.__npTestFace = null;
      const stops = window.__npFaceStops || 0;
      if (byText('.modal .btn', 'Fertig')) byText('.modal .btn', 'Fertig').click();
      await sleep(150);
      check('closing the test: camera off', (window.__npFaceStops || 0) > stops && !window.__npFaceTimer);
      window.__npBack();
      $('.topbar .tuner-btn').click();
      await waitFor(() => $('.tuner-status') && $('.tuner-status').textContent !== 'Mikrofon wird gestartet …', 8000, 'tuner').catch(() => {});
      check('tuner gets the microphone', !!$('.tuner-status') && !$('.tuner-status').classList.contains('error'), ($('.tuner-status') || {}).textContent);
      window.__npBack();
      await T.done();
      return;
    }

    // ---------- phase 2 ----------
    localStorage.removeItem('np-test-phase');
    await sleep(300);
    check('import message shown', toastText().includes('Import abgeschlossen: 3 Stücke, 1 Setlist'), toastText());
    check('a newer version than last time is announced', toastText().includes('jetzt auf Version'), toastText());
    check('library identical to the export', fingerprint(db) === localStorage.getItem('np-test-expected'));
    const polka = db.pieces.find((p) => p.title === 'Polka Nr 5');
    window.__np.openViewer({ queue: [{ pieceId: polka.id, number: '' }], start: 0, context: { kind: 'library' } });
    await pagesReady();
    check('imported sheets open', ink($('.viewer .page canvas.sheet')) > 0.01);
    localStorage.removeItem('np-test-expected');
    window.__npBack();

    // ---------- "Aus dem WLAN holen": another device has one piece more ----------
    await T.lanServe();
    $('.topbar .icon-btn:last-child').click();
    await waitFor(() => byText('.settings-modal .btn', 'Holen'), 5000, 'settings');
    byText('.settings-modal .btn', 'Holen').click();
    await waitFor(() => byText('.lan-modal .choice', 'WLAN-Testgerät'), 8000, 'host in list');
    byText('.lan-modal .choice', 'WLAN-Testgerät').click();
    await waitFor(() => $('.lan-code-input'), 5000, 'code input');
    type($('.lan-code-input'), '2580');
    await waitFor(() => byText('.lan-modal .choice', 'Zu meinen Noten hinzufügen'), 10000, 'preview');
    const preview = $('.lan-modal').textContent;
    check('preview: only the missing sheet file is loaded', preview.includes('„WLAN-Testgerät“: 4 Stücke') && preview.includes('Zu laden: 1 Datei')
      && !preview.includes('null'), preview.slice(0, 300));
    byText('.lan-modal .choice', 'Zu meinen Noten hinzufügen').click();
    await shot('android-06-wlan-holen');
    localStorage.setItem('np-test-phase', '3');
    byText('.lan-modal .btn', 'Holen').click();
    await sleep(20000);
    check('receiving reloaded the app', false, ($('.lan-modal') || {}).textContent);
  } catch (err) {
    console.log(`FAIL ${err && err.stack ? err.stack : err}`);
  }
  await sleep(200);
  await T.done();
})();
