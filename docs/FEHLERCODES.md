# Fehlercodes

Seit 2.5.2 steht bei jeder Fehlermeldung ein kurzer Code wie **NP-D01**. Wer einen Fehler meldet, schickt am besten
den Code (oder ein Foto der Meldung) mit – dann ist sofort klar, was passiert ist.

Die Liste steht im Code in `renderer/js/errors.js`; `test/errors.node.js` prüft, dass jeder Code hier erklärt ist.

## W – WLAN („Im WLAN teilen“ / „Aus dem WLAN holen“)

| Code | Bedeutung | Was tun |
|---|---|---|
| NP-W01 | Der eingegebene Code stimmt nicht. | Den Code eingeben, der gerade auf dem anderen Gerät steht (nach drei Fehlversuchen gibt es einen neuen). |
| NP-W02 | Das andere Gerät gibt gerade an ein drittes weiter. | Kurz warten, noch einmal versuchen. |
| NP-W03 | Die Notenpult-Versionen passen nicht zusammen. | Beide Geräte aktualisieren. |
| NP-W04 | Das Gerät ist nicht erreichbar. | Ist dort „Im WLAN teilen“ offen? Beide im selben WLAN? Firewall-Abfrage am PC erlaubt? |
| NP-W05 | Die Verbindung wurde getrennt. | Noch einmal versuchen; Geräte nahe am WLAN halten. |
| NP-W06 | Auf dem teilenden Gerät gibt es noch keine Noten. | Erst Noten anlegen oder andersherum teilen. |
| NP-W07 | Die Daten kamen nicht richtig an (Protokollfehler). | Noch einmal versuchen. Wiederholt es sich: melden. |
| NP-W08 | Eine Notendatei fehlt (beim Übernehmen oder auf dem teilenden Gerät). | Noch einmal holen. |

## D – Dateien und Speicher

| Code | Bedeutung | Was tun |
|---|---|---|
| NP-D01 | Eine Datei war gesperrt (Windows: `EPERM`, `EACCES`, `EBUSY`). Meist hält ein Virenscanner, die Windows-Suche oder eine Cloud-Synchronisation (OneDrive, Google Drive) eine gerade geschriebene Datei kurz fest. Notenpult wartet seit 2.5.2 bis zu etwa 3 Sekunden. | Noch einmal versuchen. Wiederholt es sich: den Notenpult-Ordner im Virenscanner ausnehmen bzw. nicht in einem Cloud-Ordner ablegen. |
| NP-D02 | Der Speicher ist voll (`ENOSPC`). | Platz schaffen. |
| NP-D03 | Eine Datei oder ein Ordner fehlt (`ENOENT`). | Noch einmal versuchen; wurde der Ordner verschoben? |
| NP-D04 | Der Speicherort ist schreibgeschützt (`EROFS`). | Anderen Speicherort wählen. |

Bricht „Aus dem WLAN holen“ beim Übernehmen ab, holt Notenpult den alten Stand aus `_vor-abgleich` zurück – auf dem
Gerät ändert sich dann nichts.

## K – Kamera und Blättern per Gesicht

| Code | Bedeutung | Was tun |
|---|---|---|
| NP-K01 | Keine Kamera gefunden. | Kamera anschließen bzw. prüfen, ob das Gerät eine Frontkamera hat. |
| NP-K02 | Kein Zugriff auf die Kamera. | In den Einstellungen des Geräts (Android: Apps → Notenpult → Berechtigungen; Windows: Datenschutz → Kamera) erlauben. |
| NP-K03 | Kamera nicht verfügbar – meist benutzt sie gerade eine andere App. | Die andere App schließen, noch einmal versuchen. |
| NP-K04 | Die Gesichtserkennung konnte nicht starten. | Noch einmal versuchen; in Klammern steht der technische Grund. |
| NP-K05 | WebAssembly ist auf diesem Gerät blockiert (Gesichtserkennung im Browser-Teil). | Notenpult aktualisieren. |
| NP-K06 | Diese App-Version kann nicht per Gesicht blättern. | Android-App aktualisieren. |

## X – Sonstiges

| Code | Bedeutung | Was tun |
|---|---|---|
| NP-X00 | Ein Fehler, den Notenpult nicht kennt. Die technische Meldung steht dabei. | Melden – mit Foto der Meldung. |
