# Regeln für Claude – BMA Servicebuch, Android-App (pruefbuch-android)

Gilt für jede Claude-Sitzung in diesem Repository, egal wer sie startet. Menschliche Regeln: `MITARBEIT.md`.

- Sprache: **Deutsch** (Antworten, Kommentare, Commit-Nachrichten).
- Dieses Repository enthält nur die **Hülle der App** (Gradle-Projekt, Chaquopy, WebView, `app/src/main/python/android_main.py`, Signatur). Das Programm selbst (Server, Oberfläche, Fachlogik) liegt in **Pruefbuch-Host** – Änderungen daran dort als eigener Pull Request, nicht hier.
- Welcher Stand des Hauptprogramms eingebaut wird, steht in `HOST_REF` (Branch oder Tag). Lokal: Pruefbuch-Host nach `host/` klonen oder `SB_QUELLE` setzen.
- **Niemals auf `main` pushen oder zusammenführen**; jede Änderung in einem Branch (`feature/…`, `fix/…`) mit Pull Request nach `main`. Zusammenführen tut ein Mensch.
- Vor dem Pull Request: `python ci/pruefen.py` und der Rauchtest `PYTHONPATH=host:host/lib:app/src/main/python python ci/smoke.py` grün; der Pull Request baut die APK auf GitHub (ohne Release).
- Signaturschlüssel und Kennwörter nie in Code oder Commits; Secrets bleiben in den Repository-Einstellungen.
- Änderungen an der App unter **Unveröffentlicht** in `AENDERUNGEN.md` eintragen.
