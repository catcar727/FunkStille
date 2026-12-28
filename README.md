# FunkStille

Sperrt einzelnen Apps den Internetzugang (WLAN und Mobilfunk gleichzeitig) über ein lokales VPN – ohne Root, ohne Datenweitergabe.

- Ruhepol-Design wie WetterWerk/Tourwerk/MuskelWerk (WebView-Oberfläche in app/src/main/assets), Buddy „Funki“
- Einführung/Neuigkeiten als Vollbild beim Öffnen, untere Leiste: Apps · Sperrlog · Feedback · Einstellungen
- Systemapps standardmäßig ausgeblendet
- Tippen auf den App-Namen öffnet die App, der Schalter sperrt sie
- Updates kommen über Google Play (interner Test). Die App hat keinen eigenen Updater mehr; 1.6 war die letzte Version über GitHub-Releases.
- Versionshinweise in `notes.txt`, Version in `version.txt`; jeder Push auf `main` und jeder Pull Request baut ein unsigniertes AAB (Artefakt `funkstille-aab`).
- Signieren: `jarsigner -keystore <upload.jks> app-release.aab upload` oder beim Bauen `UPLOAD_STORE_FILE` und `UPLOAD_STORE_PASSWORD` setzen. Der Upload-Schlüssel gehört nie ins Repo.
- `app/release.keystore` ist der alte, öffentlich einsehbare Schlüssel der GitHub-Versionen und wird nicht mehr verwendet.
