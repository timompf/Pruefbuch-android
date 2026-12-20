# Änderungen an der Android-App

Neueste oben. Änderungen am Programm selbst stehen in `AENDERUNGEN.md` von Pruefbuch-Host.

## Unveröffentlicht
- Keine Verweise mehr auf Vorgängerprogramme in Kommentaren (`build.gradle.kts`, `BtTunnel.kt`).
- Knopf „Karte“ an der Anschrift (Auftragsblatt, „Heute“ im Mein Bereich): Verweise `geo:` öffnen die Karten-App des Geräts – bisher reichte die App nur `tel:` und `mailto:` weiter (`MainActivity.kt`, Branch `fix/karte-oeffnen`).
- Eigenes Repository `pruefbuch-android` (bisher Ordner `android/` im gemeinsamen Repository): Hauptprogramm wird nach `HOST_REF` aus Pruefbuch-Host geholt, APK-Release mit der Version des Hauptprogramms, Pull Requests bauen ohne Release.
