# FunkStille

Sperrt einzelnen Apps den Internetzugang (WLAN und Mobilfunk gleichzeitig) über ein lokales VPN – ohne Root, ohne Datenweitergabe.

- Ruhepol-Design wie WetterWerk/Tourwerk/MuskelWerk (WebView-Oberfläche in app/src/main/assets), Buddy „Funki“
- Einführung/Neuigkeiten als Vollbild beim Öffnen, untere Leiste: Apps · Sperrlog · Feedback · Einstellungen
- Systemapps standardmäßig ausgeblendet
- Tippen auf den App-Namen öffnet die App, der Schalter sperrt sie
- Update-Prüfung bei jedem Start (GitHub Releases)
- Versionshinweise in `notes.txt`, Version in `version.txt`; jeder Push auf `main` baut die APK und veröffentlicht sie als Release.
