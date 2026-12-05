// Error codes (2.5.2): every error the person sees carries a short code like "NP-D01", so a screenshot or a
// message is enough to know what went wrong. The list with explanations: docs/FEHLERCODES.md (keep both in step;
// test/errors.js checks that every code here is explained there).
//   W = WLAN (Im WLAN teilen / Aus dem WLAN holen), D = files and storage, K = camera / face control, X = unknown

/** code → [number, text for the person] */
export const ERROR_CODES = {
  // WLAN – the codes come from lan/*.js and Lan*.java (LanError / LanException)
  code: ['NP-W01', 'Der Code stimmt nicht – bitte den Code eingeben, der gerade auf dem anderen Gerät steht.'],
  busy: ['NP-W02', 'Das andere Gerät gibt gerade an jemand anderen weiter – kurz warten und noch einmal versuchen.'],
  version: ['NP-W03', 'Die Notenpult-Versionen passen nicht zusammen – bitte beide Geräte aktualisieren.'],
  unreachable: ['NP-W04', 'Gerät nicht erreichbar. Ist dort „Im WLAN teilen“ offen, und seid ihr im selben WLAN?'],
  closed: ['NP-W05', 'Die Verbindung wurde getrennt.'],
  empty: ['NP-W06', 'Auf dem anderen Gerät gibt es noch keine Noten.'],
  protocol: ['NP-W07', 'Die Daten kamen nicht richtig an – bitte noch einmal versuchen.'],
  missing: ['NP-W08', 'Eine Notendatei fehlt – bitte noch einmal holen.'],
  // files and storage – Node's error codes (Windows) and the errno names in Android's messages
  EPERM: ['NP-D01', 'Eine Datei war gesperrt – meist hält ein Virenscanner, die Windows-Suche oder eine Cloud-Synchronisation sie kurz fest. Bitte noch einmal versuchen.'],
  EACCES: ['NP-D01', 'Eine Datei war gesperrt oder darf nicht geschrieben werden. Bitte noch einmal versuchen.'],
  EBUSY: ['NP-D01', 'Eine Datei wird gerade von einem anderen Programm benutzt. Bitte noch einmal versuchen.'],
  ENOSPC: ['NP-D02', 'Der Speicher ist voll – bitte Platz schaffen.'],
  ENOENT: ['NP-D03', 'Eine Datei oder ein Ordner fehlt.'],
  EROFS: ['NP-D04', 'Der Speicherort ist schreibgeschützt.'],
  // camera / face control (face.js; the app's FaceTracker.java writes the code into its text itself)
  noCamera: ['NP-K01', 'Keine Kamera gefunden.'],
  cameraDenied: ['NP-K02', 'Kein Zugriff auf die Kamera – bitte in den Einstellungen des Geräts für Notenpult erlauben.'],
  cameraBusy: ['NP-K03', 'Kamera nicht verfügbar – vielleicht benutzt sie gerade eine andere App.'],
  detector: ['NP-K04', 'Gesichtserkennung kann nicht starten.'],
  wasm: ['NP-K05', 'Gesichtserkennung kann auf diesem Gerät nicht starten (WebAssembly ist blockiert).'],
  faceMissing: ['NP-K06', 'Blättern per Gesicht gibt es in dieser App-Version nicht.'],
  unknown: ['NP-X00', 'Unbekannter Fehler.'],
};

const ERRNO = /\b(EPERM|EACCES|EBUSY|ENOSPC|ENOENT|EROFS)\b/;

/** Which entry fits: the code itself, an errno name in the message (Android), or what the message says. */
function keyOf(r) {
  const code = r && (r.error || r.code);
  if (code && Object.prototype.hasOwnProperty.call(ERROR_CODES, code)) return code;
  const msg = String((r && r.message) || '');
  const errno = msg.match(ERRNO);
  if (errno) return errno[1];
  if (/Notendatei fehlt/.test(msg)) return 'missing';
  return null;
}

/**
 * { code: 'NP-D01', text, detail } for an error result ({ error, message }), an Error, or a key of ERROR_CODES.
 * detail: the technical message, when it says more than the text (which file, …).
 */
export function errorInfo(r) {
  const obj = typeof r === 'string' ? { error: r } : r || {};
  const key = keyOf(obj);
  const [code, text] = ERROR_CODES[key] || ERROR_CODES.unknown;
  const msg = String(obj.message || '').trim();
  const detail = msg && msg !== key && msg !== text ? msg : '';
  return { code, text: key ? text : (msg || text), detail: key ? detail : '' };
}

/** "Text (Fehler NP-D01)" – for one line of status text. */
export function errorText(r) {
  const { code, text } = errorInfo(r);
  return `${text} (Fehler ${code})`;
}

/** Text with the code for a status message, from a key of ERROR_CODES (plus optional technical detail). */
export function codedMessage(key, detail = '') {
  const [code, text] = ERROR_CODES[key] || ERROR_CODES.unknown;
  return `${text}${detail ? ` (${detail})` : ''} (Fehler ${code})`;
}
