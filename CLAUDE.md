# FunkStille: Arbeitsregeln für Claude

## Updates: nur noch über Google Play (seit 29.12.2026)

FunkStille (`app.funkstille`) ist zu Google Play umgezogen. Neue Versionen gehen in den **internen Test** und nicht mehr über GitHub.
Stand beim Umzug: 1.8 (1008).

**Nicht mehr machen**
- Keine neue Version über `latest.json`, APK-Ordner oder GitHub-Releases verteilen. Die GitHub-Releases sind bei 1.6.1 eingefroren. Der Zweig `claude/project-thread-8k43mo` gehört zu dieser alten Fassung und wird nicht zusammengeführt.
- Keinen eigenen Updater und keine Berechtigung `REQUEST_INSTALL_PACKAGES` in die Play-Fassung einbauen.
- Nie in einen anderen Track als „Interner Test“ veröffentlichen. Die App soll nie öffentlich werden.

**Neue Version herausbringen**
1. Version und Versionscode erhöhen (höher als der letzte im internen Test) und Neuigkeiten in der App ergänzen.
2. Signiertes AAB bauen. `gradle bundleRelease` mit `UPLOAD_STORE_FILE` und `UPLOAD_STORE_PASSWORD` (Alias `upload`). Das AAB aus GitHub Actions ist unsigniert und muss noch signiert werden. Version: `version.txt`, Hinweise: `notes.txt`. `app/release.keystore` nicht mehr verwenden.
3. Chris fragen, ob die Version veröffentlicht werden soll.
4. Nach dem Ja im privaten Repo `catcar727/LeichtWerk`: AAB nach `play/aab/` legen (altes AAB dieser App löschen), `play/freigaben/funkstille.json` anpassen (`versionCode`, `name`, `notes`, `quelle`, `sha256`) und auf `main` bringen. Der Workflow `play-hochladen.yml` lädt dann in den internen Test hoch.
5. Ergebnis des Workflows prüfen, erst dann als veröffentlicht melden. Das AAB zusätzlich in den App-Ordner `Z:\Chris\Android Apps\Funkstille` legen.

Kein Schreibzugriff auf LeichtWerk? Dann Chris das signierte AAB mit Versionshinweisen geben und bitten, es im Claude-Projekt „Umzug Apps in PlayStore“ abzugeben. Dort wird es hochgeladen. Nicht auf GitHub-Updates ausweichen.

Schlüssel und Passwörter nie in ein Repo legen und nie in Texte schreiben. Sie liegen im App-Ordner auf Z:.
