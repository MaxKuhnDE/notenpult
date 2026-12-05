# Arbeitsweise

## Branches und Pull Requests

- `main` ist immer lauffähig. Direkt auf `main` wird nicht gearbeitet.
- Jede Änderung bekommt einen eigenen Branch:
  - `feature/<kurzname>` für neue Funktionen (z. B. `feature/genres`)
  - `fix/<kurzname>` für Fehlerbehebungen
  - `docs/<kurzname>` für reine Doku
- Fertige Änderungen gehen als **Pull Request** nach `main`. Die CI (GitHub Actions) startet alle UI-Tests,
  baut die Windows-App und die Android-APK (mit Unit-Tests und Lint gegen Android 5). Screenshots der Tests und
  die gebauten Apps hängen als Artefakte am Lauf.
- **Automatisches Mergen**: `main` ist geschützt – der Check „Tests & Windows-Build“ muss grün sein (er fasst
  den Windows- und den Android-Teil zusammen).
  Jeder PR bekommt beim Öffnen Auto-Merge (Merge-Commit):

```bash
gh pr merge --auto --merge
```

  Sobald die CI grün ist, landet der PR in `main` und der Branch wird gelöscht. Ist die CI rot, bleibt der
  PR offen, bis er repariert ist.
- Bauen zwei offene PRs aufeinander auf (z. B. beide ändern `CHANGELOG.md`), wird der zweite auf den Branch des
  ersten gesetzt (`git rebase`); dank Merge-Commits gehen beide nacheinander sauber durch.

## Commits

Kurze, aussagekräftige Nachrichten nach [Conventional Commits](https://www.conventionalcommits.org/de/):

```
feat: Genres als Hashtags für Stücke
fix: Nummernblock springt bei doppelter Nr. zur ersten
docs: Google-Drive-Einrichtung beschrieben
test: Genre-Filter in smoke3 abgedeckt
```

## Versionen und Releases

- Versionsnummern nach [SemVer](https://semver.org/lang/de/): neue Funktion → Minor (1.**2**.0), Fehlerbehebung → Patch (1.1.**1**).
- Jede Änderung trägt sich in `CHANGELOG.md` unter **Unreleased** ein.
- **Release = Version erhöhen.** Ein PR, der `version` in `package.json` hochsetzt und im Changelog aus
  *Unreleased* einen Abschnitt `## [x.y.z] – Datum` macht, wird nach dem Merge automatisch veröffentlicht:
  `.github/workflows/release.yml` merkt, dass es `vx.y.z` noch nicht gibt, testet, baut und legt das Release an mit
  - `app.asar` – kleines Update (nur App-Teil),
  - `Notenpult-win32-x64.zip` – komplette App,
  - `update.json` – `{ version, electron }`, damit die App weiß, ob der kleine Download reicht,
  - `Notenpult-android.apk` – Android-App, signiert mit dem Schlüssel aus den Repository-Secrets
    `NOTENPULT_KEYSTORE_BASE64` und `NOTENPULT_KEYSTORE_PASSWORD` (zweiter Job, ein paar Minuten später).

  Die Release-Notizen kommen aus dem Changelog (`scripts/release-notes.js`). Die installierten Apps finden das
  Release über *Einstellungen → Updates*.

## Tests

`npm test` muss vor jedem Pull Request lokal grün sein. Neue Funktionen bekommen Prüfungen in einem
Test unter `test/` (Muster: `check('beschreibung', bedingung)` → `PASS …`/`FAIL …`):

- `*.js` laufen in der echten App (unsichtbares Fenster), `*.node.js` als reine Node-Tests.
- `update.js` nutzt einen lokalen Ersatz für die GitHub-API (in `scripts/run-tests.js`), lädt das Update herunter
  und prüft es, ersetzt aber nichts; `apply-update.node.js` testet den Dateitausch an Wegwerf-Ordnern.
- `android.js` prüft die Android-Oberfläche in Electron 14 (Chromium 93 – älter als die WebView 95 von
  Android 5); `test/android/bridge.js` ersetzt dabei die Java-Brücke. Electron 14 wird beim ersten Lauf nach
  `node_modules/.cache` geladen. Den Java-Teil (ZIP-Import, Updates, WLAN) prüfen JUnit-Tests in
  `android/app/src/test`; `LanTest` spricht dabei über `test/lan-peer.js` mit der Windows-Implementierung
  (braucht Node, sonst übersprungen).
- Neue Fehlermeldungen bekommen einen Code in `renderer/js/errors.js` und eine Zeile in `docs/FEHLERCODES.md`
  (`errors.node.js` prüft, dass beides zusammenpasst).
- `lan.node.js` und `lan.js` laufen nur auf 127.0.0.1 (`NOTENPULT_LAN_BIND`, `NOTENPULT_LAN_TARGETS`) – keine
  Firewall-Abfrage, nichts verlässt den Rechner.
- Jede Suite bekommt einen leeren Datenordner (`NOTENPULT_DATA_DIR`) und ein eigenes Browser-Profil
  (`NOTENPULT_TEST_PROFILE`) – eine geöffnete Notenpult-App und ihre Daten bleiben unberührt.
- `remote.js` drückt Pedal- und Systemtasten selbst: Das Testfenster hat nie den Fokus, deshalb registriert
  `hwkeys.js` dort keine globalen Kürzel; `test:hwKey` schickt die Taste wie der Hauptprozess.
- `viewer21.js` (halbe Seite, Sprung-Links, Stempel/Text), `tuner.js` (Tonerkennung mit erzeugten Tönen, Dialog
  und Stimmgerät auf dem Blatt mit einem Oszillator statt Mikrofon), `metronome.js` (Schlagabstand auf der
  Audio-Uhr, − / + / Halten, Tempo-Feld mit Tastatur, Start/Stopp, Verschieben), `scroll.js` (mehrseitige Stücke
  scrollen: Einstellung, Seiten untereinander, Tippen, Stift, ⋯-Menü) und `face.js` (Gesten, MediaPipe offline). Im Test sind Kamera und Mikrofon
  künstlich (`main.js`, `test/android/harness.js`) – eine echte Webcam geht nie an.
- `perf.js` misst mit einer großen Bibliothek (600 Stücke) und prüft großzügige Grenzen; mit `VERBOSE=1` zeigt es
  die Zeiten (`PERF …`). Wer Listen, Speichern oder den Start anfasst, vergleicht die Zahlen vorher und nachher.
- `look.js` gehört nicht zu `npm test`: `node scripts/run-tests.js look.js` legt Screenshots aller Ansichten in
  beiden Stilen nach `test/out/look-*.png` (für Reviews und die README).
- Mit `VERBOSE=1` zeigt der Runner die komplette Ausgabe der App.
