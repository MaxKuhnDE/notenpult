# Changelog

Alle nennenswerten Änderungen an Notenpult. Format nach [Keep a Changelog](https://keepachangelog.com/de/1.1.0/),
Versionen nach [Semantic Versioning](https://semver.org/lang/de/).

## [Unreleased]

## [2.5.2] – 2026-12-05

### Neu
- **Fehlercodes:** Jede Fehlermeldung trägt jetzt einen kurzen Code wie **NP-D01** (W = WLAN, D = Dateien/Speicher,
  K = Kamera, X = Sonstiges). Beim Abbruch von „Aus dem WLAN holen“ stehen Code und technische Meldung getrennt
  unter dem Text. Alle Codes mit Bedeutung und Abhilfe: [docs/FEHLERCODES.md](docs/FEHLERCODES.md).

### Behoben
- **Windows: „Aus dem WLAN holen“ brach mit „EPERM: operation not permitted, rename …“ ab.** Virenscanner oder
  Windows-Suche halten eine gerade geschriebene Datei oft kurz fest; dann ließ sie sich nicht ersetzen. Jetzt wartet
  Notenpult bis zu etwa 3 Sekunden und schreibt die Datei notfalls direkt. Normales Speichern und der WLAN-Abgleich
  nutzen dafür denselben Weg.
- Bricht das Übernehmen trotzdem mittendrin ab, werden Bibliothek, Anmerkungen und Notendateien aus „_vor-abgleich“
  zurückgeholt – „Auf diesem Gerät hat sich nichts geändert“ stimmt damit auch dann.

## [2.5.1] – 2026-11-29

### Behoben
- **Android: Das Kamerabild im Test für „Blättern per Gesicht“ stand auf dem Kopf.** Das Bild wurde erst gespiegelt
  und dann gedreht statt umgekehrt; bei einer Kamera, deren Bild um 90° oder 270° gedreht werden muss (z. B. Galaxy
  Tab S2), kam es dadurch kopfüber an. Jetzt steht es aufrecht, ist wie ein Spiegel seitenverkehrt und wird ganz
  gezeigt. Die Erkennung selbst war nicht betroffen – ML Kit bekommt das Bild in der richtigen Richtung.

## [2.5.0] – 2026-11-29

### Geändert
- **Android: Blättern per Gesicht läuft jetzt in der App selbst** (Frontkamera + Google ML Kit, Modell in der App,
  offline, ohne Google-Dienste) statt als MediaPipe im Browser-Teil. Gemessen im Chromium des Tablets brauchte
  MediaPipe beim Laden über 500 MB Speicher – auf dem Galaxy Tab S2 ruckelte das Gerät, ging in den Standby und
  beendete die App. ML Kit braucht nur einen Bruchteil, erkennt höchstens 8-mal pro Sekunde und nur, was die Geste
  braucht. Der Testdialog zeigt das Bild aus der App und „ML Kit (Android) · … ms pro Bild“.
- Die Android-App enthält kein MediaPipe mehr. Windows bleibt bei MediaPipe.

## [2.4.1] – 2026-11-29

### Behoben
- **Android: App stürzte beim Laden der Gesichtserkennung ab** („Gesichtserkennung wird geladen …“, erst Ruckeln,
  dann zu – Galaxy Tab S2). Schuld war schon der Versuch, die Erkennung auf der Grafikeinheit (GPU) einzurichten:
  Auf älteren Tablets scheitert das nicht mit einer Fehlermeldung, sondern beendet die App. Auf Android rechnet die
  Erkennung jetzt immer auf der CPU (sparsam, seit 2.3.1).

## [2.4.0] – 2026-11-28

### Geändert
- **Ansicht neu geordnet** – im ⋯-Menü und in *Einstellungen → Notenansicht* je zwei Fragen statt acht Punkte:
  **Weiter** (Blättern · Halbe Seite blättern · Scrollen) und **Seiten auf dem Bildschirm** (Automatisch · Eine
  Seite · Zwei Seiten · Erste einzeln, dann je zwei; in den Einstellungen auch „Nur 2-seitige“). Beim Scrollen ist
  „Seiten“ ausgegraut. „Wie in den Einstellungen“ ist ein kleiner Knopf oben im Menü.
- „Weiter“ gilt in den Einstellungen je für Querformat und Hochformat.
- Bisherige Einstellungen werden übernommen: „Seitenbreite (scrollen)“ → Scrollen, „Halbe Seite umblättern“ →
  Halbe Seite, „Mehrseitige Stücke scrollen“ → Scrollen; je Stück gemerkte Ansichten bleiben.

## [2.3.1] – 2026-11-28

### Behoben
- **Android: App stürzte beim Gesichts-Test ab** (ältere Tablets, Erkennung auf der CPU). Die CPU bekommt jetzt ein
  kleines Bild (224 px breit) und höchstens 8 Bilder pro Sekunde, mit Pause mindestens so lang wie die Rechenzeit;
  die Kamera liefert höchstens 640 × 480 bei 15 Bildern pro Sekunde.
- Wird die App beim Erkennen trotzdem beendet, merkt sie es beim nächsten Start: nach einem Absturz auf der GPU
  rechnet sie mit der CPU, nach einem auf der CPU ist „Blättern per Gesicht“ aus (wieder einschaltbar, dann
  sparsamer mit 5 Bildern pro Sekunde) – mit Hinweis.
- Android 8+: Stürzt die Seite ab, startet die App sie neu, statt sich zu schließen.

## [2.3.0] – 2026-11-27

### Hinzugefügt
- **Mehrseitige Stücke scrollen:** neuer Schalter in *Einstellungen → Notenansicht* (auch im ⋯-Menü). Alle Seiten
  eines Stücks stehen untereinander in voller Breite und lassen sich stufenlos scrollen (Finger, Mausrad,
  Scroll-Ring); Tippen/Pedal scrollt weiter, am Ende ins nächste Stück. Die Seitenzahl oben läuft mit,
  „Letzte Seite“ kommt erst am Ende. Einseitige Stücke und für ein Stück gemerkte Ansichten bleiben, wie sie
  sind. Je Gerät.

## [2.2.0] – 2026-11-27

### Hinzugefügt
- **Metronom auf dem Blatt:** Knopf in der Stift-Leiste (neben der Stimmgabel) blendet mit einem Klick ein kleines
  Metronom oben links ein – − / + (gedrückt halten zählt schnell), die Tempo-Zahl zum Antippen und Eintippen
  (Enter übernimmt, Esc verwirft, 20–300 BPM) und ein Knopf für Start und Stopp. Verschieben und Größe wie beim
  Stimmgerät auf dem Blatt; Tempo und Größe je Gerät. Die Zahl leuchtet im Takt.

### Geändert
- Stimmgerät und Metronom auf dem Blatt teilen sich das Verschieben und Vergrößern (`floating.js`).

## [2.1.2] – 2026-11-27

### Behoben
- **Android: Blättern per Gesicht startete nicht** („Wasm code generation disallowed by embedder“). Das WebView
  älterer Tablets (Chrome bis 96) übersetzt WebAssembly nur mit `'unsafe-eval'` in der Sicherheitsregel der Seite;
  die Android-Version erlaubt das jetzt (Skripte kommen weiterhin nur aus der App, pdf.js ohne eval).
- Ein Problem der Gesichtserkennung heißt nicht mehr „Kamera nicht verfügbar“; die Kamera geht dann aus.

### Hinzugefügt
- Gesichtserkennung wechselt von der GPU auf die CPU, wenn die GPU beim Erkennen wiederholt scheitert.
- Der Testdialog zeigt, womit erkannt wird (GPU/CPU) und wie viele Millisekunden ein Bild braucht.

## [2.1.1] – 2026-11-27

### Geändert
- **Stimmgerät auf dem Blatt** zeigt mit der Farbe, ob es passt: grün von −10 bis +10 Cent (Toleranz), rot darüber
  hinaus, grau ohne Ton. Das große Stimmgerät bleibt unverändert.

## [2.1.0] – 2026-11-27

### Hinzugefügt
- **Halbe Seite umblättern:** erst die obere Hälfte der nächsten Seite über der unteren Hälfte der aktuellen,
  dann die ganze Seite. Schalter in *Einstellungen → Blättern* und im ⋯-Menü, je Gerät.
- **Sprung-Links** für Wiederholungen, D.S. und Coda: im ⋯-Menü setzen (Sprungstelle antippen, zum Ziel blättern,
  Ziel antippen). Der Knopf an der Sprungstelle springt, die Zielstelle leuchtet auf, „Zurück zu Seite …“ führt
  zurück. Pedal-Aktion „Sprung-Link folgen“. Links gehören zur Stimme und lassen sich auflisten und löschen.
- **Anmerkungen:** Blau und Grün, Textmarker, Text und Stempel (pp, p, mp, mf, f, ff, fp, sfz, Crescendo,
  Decrescendo, Akzent, Atemzeichen, Fermate, Brille, Coda, Kreis). Ältere Versionen zeigen Text und Stempel nicht,
  stürzen aber auch nicht ab.
- **Blättern per Gesicht:** Kopf drehen, Mund öffnen oder zwinkern – mit Empfindlichkeit, „Richtung tauschen“ und
  einem Test mit Kamerabild. Die Erkennung (MediaPipe Face Landmarker) läuft auf dem Gerät, die Kamera nur bei
  offener Notenansicht. Je Gerät.
- **Stimmgerät (Test):** Ton, Oktave, Cent-Nadel und Frequenz, Kammerton (415–466 Hz, wird gespeichert),
  Anzeige für B-, Es- und F-Instrumente. Erkennt Töne von der Kontrabass-Tuba bis zum hohen Flügelhorn auf
  besser als 1 Cent.
- **Stimmgerät auf dem Blatt:** Stimmgabel in der Stift-Leiste schaltet mit einem Klick eine Cent-Anzeige über den
  Noten an und aus – nur „+12¢“ / „−8¢“ in Rot, ohne Rahmen, erscheint oben links. Verschieben durch Ziehen, Größe
  über die Ecke, zwei Finger oder das Mausrad (je Gerät gemerkt). Kammerton aus dem Stimmgerät.
- **Schnellfarben** für die Akzentfarbe: Messing, Silber, Kupfer, Blau, Grün, Bordeaux – als Metall dargestellt.
- Android: Kamera- und Mikrofonrechte (ab Android 6 wird einmal gefragt).
- Tests: `viewer21.js`, `tuner.js`, `face.js`; Gesichtserkennung und Stimmgerät auch in der Android-Prüfung.

### Geändert
- **Notenpult 2 bekommt Farbe:** Standard-Akzent ist jetzt **poliertes Messing** wie lackiertes Instrumentenblech:
  Knöpfe, Logo, Schalter, aktive Genres und Sprung-Links mit Glanzverlauf und Glanzkante statt einer flachen Farbe.
  Eine eigene Akzentfarbe bekommt denselben Metallglanz. Stücke und Setlist-Einträge sind wieder klar umrandete
  Kacheln, Buchstaben, Symbole und Genres neben den Stücken tragen den Akzent (Genres mit Rahmen und Tönung).

## [2.0.0] – 2026-11-27

### Hinzugefügt
- **Fußpedal & Fernbedienung:** Bluetooth-Fußpedale (AirTurn, PageFlip, M-Vave/Cuvave, Donner …), Selfie-Auslöser,
  Scroll-Ringe („TikTok-Ringe“) und MIDI-Pedale blättern im Notenmodus – unter Windows und Android.
  - Standardbelegung: Bild ↓/↑, Pfeiltasten, Leertaste, Enter/Rücktaste, Lauter/Leiser, Nächster/Voriger Titel,
    Play/Pause und Kamera.
  - **„Tasten testen & zuweisen“**: zeigt, was ein Gerät sendet, und weist jeder Taste eine Aktion zu – Weiter,
    Zurück, Nächstes Stück, Voriges Stück, Nächste Stimme (auch MIDI-Noten und -Controller unter Windows).
  - **Lautstärke- und Medientasten** blättern, solange die Notenansicht offen ist (Windows: auch wenn das System
    sie sonst selbst nimmt; Android: auch die Tasten am Tablet). Abschaltbar.
  - **Scroll-Ringe und Maus:** nach oben/unten wischen und das Mausrad blättern (je eine Seite pro Bewegung),
    beides abschaltbar.
  - Ein gehaltenes Pedal blättert nur einmal; Selfie-Auslöser, die Enter und „Lauter“ zugleich senden, blättern
    nur eine Seite.
  - Belegung und Schalter gelten je Gerät und bleiben beim Übertragen von einem anderen Gerät erhalten.
- **Notenpult 2 – neue Oberfläche:** ruhiges Graphit mit Silber statt Bernstein, Listen mit feinen Trennlinien
  statt einzelner Karten, schlichtere Symbole in der A–Z-Liste, weniger Farbakzente. Aufbau und Schrift bleiben.
  *Einstellungen → Darstellung → Oberfläche* schaltet auf „Klassisch“ zurück.
- **Eigene Akzentfarbe:** *Einstellungen → Darstellung → Akzentfarbe* – Farbfeld oder Hex-Wert (z. B. `#2f6fd0`).
  Schrift auf Knöpfen, Hover- und Textfarbe werden daraus so berechnet, dass sie hell wie dunkel lesbar bleiben
  (Kontrast ≥ 4,5 : 1). „Standard“ ist Graphit (hell) bzw. Silber (dunkel).
- Tests: `style.js` (Stil, Akzentfarbe, Lesbarkeit), `remote.js` (Pedale, Selfie-Auslöser, Ringe, Mausrad, Tasten lernen), Lautstärketasten in der
  Android-Prüfung, JUnit `HardwareKeysTest`; `look.js` macht Screenshots aller Ansichten.

### Schneller
Gemessen mit 600 Stücken, 25 Setlists und 2000 Pool-Dateien (`test/perf.js`, am PC – das Tablet ist mehrfach
langsamer, profitiert also entsprechend mehr):
- **Während des Spielens** baut ein Stimmwechsel, Drehen oder Ändern der Ansicht nicht mehr die verdeckte
  Bibliothek neu auf (vorher 164 ms je Änderung, jetzt 0) – erst beim Schließen der Notenansicht.
- **A–Z-Liste** erscheint in 26 statt 170 ms: der Rest wird in den nächsten Frames ergänzt, Setlist-Zähler und
  Pool-Markierung werden einmal statt je Zeile berechnet, Symbole nicht mehr je Zeile neu eingelesen. Suchen pro
  Tastendruck 5 statt 37 ms.
- **Speichern:** Schnelle Änderungen hintereinander werden zusammen gespeichert – bei langsamem Speicher 5 statt
  20 komplette Schreibvorgänge.
- **Start:** pdf.js (und unter Android sein 1 MB großer Worker) wird erst mit dem ersten PDF geladen, das
  Android-Bündel ist kleiner (166 statt 228 KB). App bereit unter Android 34 % schneller, unter Windows ~12 %.

## [1.6.1] – 2026-10-24

### Geändert
- **Ansicht je Stück und Stimme gilt jetzt für Quer- und Hochformat gemeinsam** – ein Gerät wird ohnehin immer
  gleich herum benutzt, so ist es einfacher. In 1.6.0 gemerkte Ansichten werden übernommen (bei zwei
  verschiedenen gilt die fürs Querformat).

## [1.6.0] – 2026-10-24

### Hinzugefügt
- **Ansicht je Stück und Stimme:** Was im Notenmodus über ⋯ als Ansicht gewählt wird (eine Seite, zwei Seiten,
  automatisch, Seitenbreite …), merkt sich Notenpult für genau dieses Stück und die gerade gezeigte Stimme –
  getrennt für Quer- und Hochformat – und zeigt es beim nächsten Öffnen wieder. Alle anderen Stücke behalten die
  Ansicht aus den Einstellungen; „Wie in den Einstellungen“ vergisst die eigene Ansicht.
- Neue Ansicht **„Erste Seite einzeln, dann je zwei“** (in den Einstellungen „Erste einzeln“): z. B. Seite 1 allein,
  wenn am Ende Pausentakte zum Umblättern sind, Seiten 2 und 3 zusammen.
- Schalter **„Ansicht je Stück und Stimme merken“** (Einstellungen → Notenansicht). Aus: Alle Stücke zeigen die
  Ansicht aus den Einstellungen, die gemerkten Ansichten bleiben für später erhalten.
- Test `layout.js`.

### Geändert
- Die **Seitenansicht ist eine Einstellung des Geräts:** Quer-/Hochformat-Ansicht und der neue Schalter bleiben bei
  „Alles importieren“ und „Aus dem WLAN holen → Alles übernehmen“ so, wie sie auf dem Gerät eingestellt sind –
  das kleine Tablet zeigt weiter eine Seite, auch wenn der Laptop Doppelseiten nutzt. Die Ansichten je Stück
  kommen trotzdem mit.

### Behoben
- Lange Menüs (z. B. ⋯ im Notenmodus bei Stücken mit mehreren Stimmen) passten auf dem Tablet nicht auf den
  Bildschirm – die unteren Einträge waren nicht erreichbar. Sie scrollen jetzt.
- Bearbeiten eines Stücks behält alle Angaben einer Stimme (bisher nur Name und Seiten).

## [1.5.0] – 2026-10-15

### Hinzugefügt
- **Im WLAN teilen / Aus dem WLAN holen:** Noten ohne ZIP-Datei von einem Gerät aufs andere – Windows und
  Android in jeder Richtung, auch zwischen zwei Tablets oder zum Laptop eines Freundes. Das teilende Gerät zeigt
  einen 4-stelligen Code, das andere findet es im WLAN (oder per Adresse) und holt sich die Noten. Immer nur in
  eine Richtung und nur für diese Sitzung – keine dauerhafte Kopplung.
- Zwei Arten: **Alles übernehmen (spiegelgleich)** wie beim ZIP-Import oder **Zu meinen Noten hinzufügen**
  (eigene Stücke und Einstellungen bleiben). Vorher zeigt Notenpult, was kommt; übertragen werden nur
  Notendateien, die noch fehlen.
- **Verschlüsselt** mit einem Schlüsselaustausch aus dem Code (SPAKE2 – Diffie-Hellman mit Passwort,
  2048-Bit-Gruppe nach RFC 3526) und AES-256-GCM. Jeder Code gilt für ein Gerät; nach drei falschen Eingaben
  gibt es einen neuen.
- Funktioniert auch im Handy-Hotspot. Der vorherige Stand bleibt in `_vor-abgleich`.
- Tests: `lan.node.js` (Protokoll, falsche Codes, Manipulation, Abgleich), `lan.js` (Oberfläche unter Windows),
  Teilen und Holen in der Android-Prüfung, JUnit `LanTest` mit Gegenprobe Java ↔ Windows-Implementierung.

### Behoben
- Genres verwalten: Ohne Vorschläge stand im Dialog das Wort „null“.

## [1.4.1] – 2026-10-02

### Behoben
- **Windows-Update in „Dokumente“ / OneDrive:** Der Ransomware-Schutz von Windows („Überwachter Ordnerzugriff“)
  und manche Virenscanner verbieten PowerShell das Schreiben dort – das Update scheiterte mit „Datei … konnte
  nicht gefunden werden“. Jetzt spielt **Notenpult.exe selbst** das Update ein (Node-Modus von Electron):
  Was Notenpult schreiben darf (es speichert seine Daten ja auch in „Dokumente“), kann es auch aktualisieren.
  PowerShell bleibt nur für geschützte Ordner wie `C:\Programme`, die Administratorrechte brauchen.
- Blockiert Windows den Programmordner trotzdem, sagt Notenpult das schon vor dem Download und nennt die Abhilfe
  (Ordner nach `%LOCALAPPDATA%\Programs\Notenpult` verschieben) – kein Beenden und Neustarten mehr umsonst.
- Fehlerdialog nach einem gescheiterten Update erklärt diesen Fall verständlich statt der Windows-Meldung.

## [1.4.0] – 2026-10-02

### Hinzugefügt
- **Mehrfachauswahl in A–Z:** vorne auf das Symbol eines Stücks tippen (oder „Auswählen“) – dann wählt jeder
  Tipp auf eine Zeile aus. Umschalt+Klick wählt einen Bereich, „Alle mit A“ einen ganzen Buchstaben,
  „Alle angezeigten“ alles, was Suche und Genre-Filter gerade zeigen (z. B. 100 Stücke mit einem Tipp).
- Mit der Auswahl **auf einmal löschen** (mit Rückfrage: Anzahl, Titel, betroffene Setlists) oder
  **zu einer Setlist hinzufügen**. Setlist-Einträge, Anmerkungen und nicht mehr benutzte Notendateien gehen mit,
  der Noten-Pool holt gelöschte Stücke nicht zurück.
- Auswahl beenden: ✕ in der Leiste, Esc, Android-Zurück-Taste oder Wechsel zu den Setlists.
- Test `select.js` (u. a. 120 Stücke auf einmal löschen).

## [1.3.1] – 2026-10-02

### Behoben
- **Android: Verbindung zu GitHub.** Android 5 kennt die Stammzertifikate nicht mehr, mit denen GitHub heute
  arbeitet (Let's Encrypt/ISRG Root X1 für Downloads, Sectigo E46 für github.com) – Update-Suche und Download
  scheiterten, auch im Browser („unsichere Seite“). Die App bringt jetzt die aktuelle Zertifikatsliste von
  Mozilla mit und spricht GitHub selbst an (Java statt WebView); Zertifikate und Hostnamen werden wie üblich
  geprüft.
- **Android: Update direkt in der App.** „Jetzt aktualisieren“ lädt die APK selbst (mit Fortschritt und
  SHA-256-Prüfung) und öffnet die Android-Installation – kein Umweg über den Browser mehr.
- **Windows: Update in geschützten Ordnern** (z. B. `C:\Programme`). Notenpult hielt den Ordner für
  beschreibbar (`fs.access` prüft unter Windows keine Rechte), das Update-Skript scheiterte dann still und
  startete die alte Version. Jetzt prüft die App mit einer echten Testdatei; fehlen Rechte, fragt Windows nach
  Administratorrechten, danach startet Notenpult wieder als normaler Benutzer.
- **Update-Ergebnis wird angezeigt:** nach dem Neustart „Notenpult ist jetzt auf Version … aktualisiert“ –
  oder, falls es nicht geklappt hat, ein Hinweis mit dem Grund aus dem Update-Protokoll.
- Das Update-Skript wartet auf alle Notenpult-Prozesse, prüft die kopierte Datei per Prüfsumme und versucht es
  länger, falls ein Virenscanner die Datei kurz sperrt.
- Vollständiges Update kopiert jede Datei, auch wenn Größe und Zeitstempel zufällig gleich sind.
- Release: Der Signaturschlüssel der Android-App wird auch mit Zeilenumbrüchen im Secret gelesen.
- Tests laufen mit eigenem Browser-Profil und stören eine geöffnete Notenpult-App nicht mehr.

## [1.3.0] – 2026-10-02

### Hinzugefügt
- **Android-App** (`Notenpult-android.apk` am Release) für Tablets ab Android 5.0 – gedacht für das
  Galaxy Tab S2 (Android 5.0.2). Gleiche Oberfläche wie unter Windows: Setlists, A–Z, Stimmen, Genres,
  Zwei-Seiten-Ansicht, Anmerkungen (ohne Stift über den Zeichenmodus mit dem Finger), Dunkelmodus,
  Vollbild, Bildschirm bleibt an, Zurück-Taste schließt Dialoge und die Notenansicht.
- Auf dem Tablet: „Export vom PC importieren“ übernimmt die ZIP vom PC – danach ist alles spiegelgleich.
  Export vom Tablet zurück auf den PC geht genauso. Einzelne PDFs/Bilder über „Noten importieren“.
- Updates der Android-App über *Einstellungen → Updates* (lädt die neue APK im Browser).
- Test `android.js`: die Android-Oberfläche in Chromium 93 (älter als die WebView von Android 5);
  JUnit-Tests für den ZIP-Import auf Android, u. a. mit einer echten Export-Datei aus Windows.
- **Alles exportieren / importieren** (Einstellungen → Daten): eine ZIP-Datei mit allen Stücken, PDFs, Stimmen,
  Setlists, Genres, Anmerkungen und Einstellungen. Der Import ersetzt alles – danach ist das Gerät spiegelgleich
  zum exportierenden; der bisherige Stand bleibt in `_vor-import`. Geht schief, wird der alte Stand zurückgelegt.
- Test `preset.js`: Export, Änderungen, Import und Neustart – danach muss alles identisch sein.

### Geändert
- Kein `structuredClone` und Ersatzfarben für `color-mix` – Vorbereitung für ältere Android-Browser.
- Bilder: Ersatzweg für Browser, die `imageOrientation: 'from-image'` noch nicht kennen.
- Offene Änderungen werden auch gespeichert, wenn die App in den Hintergrund geht.

## [1.2.0] – 2026-10-01

### Hinzugefügt
- **Update-Knopf** unter Einstellungen → Updates: sucht die neueste Version auf GitHub, zeigt was neu ist und
  installiert sie mit einem Tipp – Notenpult startet danach neu. Meist wird nur der App-Teil (wenige MB) geladen,
  das komplette Paket nur bei einer neuen Laufzeit. Download wird per SHA-256 geprüft; Noten, Setlists und
  Anmerkungen bleiben unberührt.
- Optional automatische Suche beim Start mit Hinweis und rotem Punkt am Einstellungen-Knopf.
- Releases entstehen automatisch: Erhöht ein gemergter Pull Request die Version, baut GitHub Actions das Release
  (`app.asar`, ZIP, `update.json`) mit den Notizen aus diesem Changelog.
- Genres als Hashtags (#Marsch, #Polka, …): eigene Genres anlegen, umbenennen (auch zusammenführen) und löschen,
  Vorschläge per Antippen.
- Zuordnen über das Stück-Menü „Genres …“, im Stück-Editor oder gesammelt pro Genre („Stücke zuordnen“).
- Genre-Filter als Chips in der A–Z-Liste und im Setlist-Dialog „Stücke hinzufügen“ (mit „Alle angezeigten wählen“).
- Suche: `#polka` findet genau das Genre, normale Begriffe finden auch Genre-Namen; die globale Suche zeigt
  passende Genres und öffnet die gefilterte Liste.
- Test `smoke3.js` für Genres.
- Ansicht „Zwei Seiten“: immer zwei Seiten zusammen (nebeneinander oder untereinander, je nachdem was größer ist).
- Ansicht „Nur 2-seitige“: Stücke mit genau zwei Seiten komplett auf einem Bildschirm, alle anderen einseitig.
  Beide Optionen getrennt für Quer- und Hochformat, in den Einstellungen und im Menü ⋯ der Notenansicht.

## [1.1.0] – 2026-10-01

### Hinzugefügt
- Mehrere Stimmen pro Stück, im Notenmodus per Knopf (oder Taste `S`) umschaltbar.
- Automatisches Verknüpfen beim Import: `Stück - 2. Stimme.pdf`, `Stück - Flügelhorn 2.pdf` usw.
- Stück-Editor mit Stimmen-Reitern; vorhandenes Stück als Stimme übernehmen.
- Noten-Pool aus Google Drive (über Google Drive für Desktop): Filter auf die eigene Stimme,
  Ordner-Struktur „Unterordner = Stück“, automatischer Abgleich, Offline-Kopien.
- Suche über Bibliothek, Stimmen, Setlist-Nummern und Noten-Pool; im Notenmodus wird ein Stück eingeschoben.
- Layout „Automatisch“ für A4 und A5 (nebeneinander/untereinander), automatisches Abschneiden weißer Ränder.
- Seiten um 90° drehen (Leiste und Editor), Anmerkungen drehen mit.

### Geändert
- Hinweis „Als Nächstes“ steht in der oberen Leiste statt über den Noten.
- Leiste im Hochformat zweizeilig, damit alle Knöpfe erreichbar bleiben.

### Migration
- Bibliotheken aus 1.0 werden beim ersten Start übernommen; vorher wird einmalig
  `notenpult.vor-update.json` als Sicherung angelegt.

## 1.0.0 – 2026-10-01 (vor dem Repository)

### Hinzugefügt
- Setlists mit Ordner-Nummern, Zehnerblöcken, Sortieren und Ziehen zum Umordnen.
- A–Z-Bibliothek mit Buchstabenleiste und Suche; Import von PDFs, Bildern und ganzen Ordnern.
- Notenmodus: Tippen blättert, Wischen/Rechtsklick zurück, Nummernblock, Vollbild, Bildschirm bleibt an.
- Stift-Anmerkungen in Rot und Schwarz, Radierer-Ende, Rückgängig, Handballen-Erkennung.
- Dunkelmodus, invertierte Noten, Hoch- und Querformat.

[Unreleased]: https://github.com/MaxKuhnDE/notenpult/compare/v1.4.1...HEAD
[1.4.1]: https://github.com/MaxKuhnDE/notenpult/releases/tag/v1.4.1
[1.4.0]: https://github.com/MaxKuhnDE/notenpult/releases/tag/v1.4.0
[1.3.1]: https://github.com/MaxKuhnDE/notenpult/releases/tag/v1.3.1
[1.3.0]: https://github.com/MaxKuhnDE/notenpult/releases/tag/v1.3.0
[1.2.0]: https://github.com/MaxKuhnDE/notenpult/releases/tag/v1.2.0
[1.1.0]: https://github.com/MaxKuhnDE/notenpult/commits/main
