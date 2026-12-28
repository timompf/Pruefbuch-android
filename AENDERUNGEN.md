# Änderungen an der Android-App

Neueste oben. Änderungen am Programm selbst stehen in `AENDERUNGEN.md` von Pruefbuch-Host.

## Unveröffentlicht
- **Freigegebene Versionen bleiben unverändert:** Ist eine Version in Pruefbuch-Host für Updates freigegeben, ersetzt ein weiterer Bau die APK am Release nicht mehr (`.github/workflows/apk.yml`). Ihre Prüfsumme ist dann unterschrieben.
- **Erinnerung an Notdienste:** Die App meldet eigene Notdienste mit Vorlauf (Vorgabe 14 Tage und 1 Tag vorher, 9 Uhr), auch wenn sie geschlossen ist und nach einem Neustart des Handys. Ab Android 13 fragt sie einmal nach der Erlaubnis für Meldungen (Knopf auf der Seite „Notdienst“). Braucht den gleichnamigen Stand von Pruefbuch-Host (`Erinnerungen.kt` neu, `MainActivity.kt`, `AndroidManifest.xml`).
- **Entsperren per Fingerabdruck oder Gesicht:** Die App legt das Geheimnis zum Öffnen der Gerätedaten im Android Keystore ab; es wird nur nach der Prüfung am Sensor frei und verfällt, wenn am Handy ein Fingerabdruck oder Gesicht hinzukommt. Nur Sensoren der Android-Klasse 3 – Fingerabdruck fast immer, Gesicht je nach Gerät. Wirkt zusammen mit dem gleichnamigen Stand von Pruefbuch-Host (`Biometrie.kt` neu, `MainActivity.kt`, `AndroidManifest.xml`, `app/build.gradle.kts`: `androidx.biometric`).
- **Signaturschlüssel nicht mehr im Repository:** Ordner `keystore/` entfernt (der Schlüssel lag öffentlich und gilt als verbraucht). Die APK wird nur noch mit dem Schlüssel aus den Repository-Secrets signiert; fehlen sie, bricht der Release-Lauf ab (Pull Requests bauen zur Probe mit Debug-Schlüssel). **Einmalig: App auf jedem Handy nach dem Abgleich deinstallieren und die neue APK installieren** (`app/build.gradle.kts`, `.github/workflows/apk.yml`, `MITARBEIT.md`).
- `ci/pruefen.py` prüft alle eingecheckten Dateien auf Schlüsseldateien, private Schlüssel, Tokens, Kennwörter und Dateien aus „Fachwissen“; `.gitignore` sperrt diese Dateiarten; strenge Regeln für Vertrauliches in `MITARBEIT.md` und `CLAUDE.md`.
- Keine Verweise mehr auf Vorgängerprogramme in Kommentaren (`build.gradle.kts`, `BtTunnel.kt`).
- Knopf „Karte“ an der Anschrift (Auftragsblatt, „Heute“ im Mein Bereich): Verweise `geo:` öffnen die Karten-App des Geräts – bisher reichte die App nur `tel:` und `mailto:` weiter (`MainActivity.kt`, Branch `fix/karte-oeffnen`).
- Eigenes Repository `pruefbuch-android` (bisher Ordner `android/` im gemeinsamen Repository): Hauptprogramm wird nach `HOST_REF` aus Pruefbuch-Host geholt, APK-Release mit der Version des Hauptprogramms, Pull Requests bauen ohne Release.
