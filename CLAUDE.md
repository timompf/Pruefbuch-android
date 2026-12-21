# Regeln für Claude – BMA Servicebuch, Android-App (pruefbuch-android)

Gilt für jede Claude-Sitzung in diesem Repository, egal wer sie startet. Menschliche Regeln: `MITARBEIT.md`.

- Sprache: **Deutsch** (Antworten, Kommentare, Commit-Nachrichten).
- Dieses Repository enthält nur die **Hülle der App** (Gradle-Projekt, Chaquopy, WebView, `app/src/main/python/android_main.py`, Signatur). Das Programm selbst (Server, Oberfläche, Fachlogik) liegt in **Pruefbuch-Host** – Änderungen daran dort als eigener Pull Request, nicht hier.
- Welcher Stand des Hauptprogramms eingebaut wird, steht in `HOST_REF` (Branch oder Tag). Lokal: Pruefbuch-Host nach `host/` klonen oder `SB_QUELLE` setzen.
- **Niemals auf `main` pushen oder zusammenführen**; jede Änderung in einem Branch (`feature/…`, `fix/…`) mit Pull Request nach `main`. Zusammenführen tut ein Mensch.
- Vor dem Pull Request: `python ci/pruefen.py` und der Rauchtest `PYTHONPATH=host:host/lib:app/src/main/python python ci/smoke.py` grün; der Pull Request baut die APK auf GitHub (ohne Release).
- **Das Repository ist öffentlich.** Nie einchecken: Signaturschlüssel, Kennwörter, Tokens, `.env`, private Schlüssel, echte Kunden-/Anlagen-/Personendaten, Dateien aus „Fachwissen“ (auch nicht als Testdaten, auch nicht „nur kurz“). Testdaten nur erfunden. Secrets bleiben in den Repository-Einstellungen. Regeln: `MITARBEIT.md` › „Vertrauliches“.
- Vor jedem Commit `git status`/`git diff --cached --stat` lesen: keine Datei aufnehmen, deren Herkunft unklar ist. `ci/pruefen.py` nie abschwächen, um einen Fund zu umgehen.
- Findest du Vertrauliches (auch im Verlauf): nicht still löschen, sondern dem Auftraggeber melden (Fundstelle, Risiko, Vorschlag); einen offengelegten Schlüssel als verbraucht behandeln.
- Änderungen an der App unter **Unveröffentlicht** in `AENDERUNGEN.md` eintragen.
