# Mitarbeit – Android-App

Die Regeln stehen ausführlich in `MITARBEIT.md` von **Pruefbuch-Host** und gelten hier genauso: Branch je Aufgabe, Pull Request nach `main`, Freigabe durch die andere Person, nie direkt auf `main`.

Besonderheiten:
- Hier liegt nur die App-Hülle; Programmänderungen gehören nach Pruefbuch-Host.
- Fremde GitHub-Aktionen im Bauablauf nur mit Prüfsumme: `uses: besitzer/name@<volle Kennung, 40 Zeichen>  # v1.2.3` (Regel und Befehl dazu in `MITARBEIT.md` von Pruefbuch-Host). Neue Stände schlägt Dependabot vor.
- `HOST_REF` bestimmt, welcher Stand des Hauptprogramms in die APK kommt (Standard `main`). Nach einem Release in Pruefbuch-Host wird die App automatisch gebaut, wenn dort `ANDROID_DISPATCH_TOKEN` gesetzt ist; sonst Actions › „Android-APK bauen“ › „Run workflow“.
- Secrets (Settings › Secrets and variables › Actions): `HOST_TOKEN` (fein abgestufter Token mit Lesezugriff „Contents“ auf Pruefbuch-Host), `SB_KEYSTORE_B64`, `SB_KEYSTORE_PW`, `SB_KEY_ALIAS`, `SB_KEY_PW` (siehe unten „Signaturschlüssel“). Ohne diese vier Secrets bricht der Release-Lauf ab; Pull Requests bauen dann nur zur Probe mit einem Debug-Schlüssel.

## Vertrauliches – strenge Regeln (das Repository ist öffentlich)
Alles, was hier eingecheckt wird, kann jeder im Internet lesen – auch nach dem Löschen noch im Verlauf, in Pull Requests und in alten Releases.
- **Nie einchecken:** Signaturschlüssel (`*.jks`, `*.keystore`, `*.p12`), Kennwörter, Tokens, `.env`-Dateien, private Schlüssel (`*.pem`, `*.key`).
- **Nie einchecken:** echte Kunden-, Anlagen- oder Personendaten und Dateien aus dem Ordner „Fachwissen“ (Herstellerexporte, Kataloge, Fachbücher). Für Tests nur erfundene Daten (Firmen wie „Muster GmbH“, Adressen wie „Musterweg 1“, Mailadressen auf `example.org`/`.example`).
- Geheimnisse gehören in **Settings › Secrets and variables › Actions**, nicht in Dateien.
- `python ci/pruefen.py` prüft vor jedem Bau alle eingecheckten Dateien auf verbotene Dateiarten, private Schlüssel, Tokens und Kennwörter; `.gitignore` sperrt die üblichen Dateien. Schlägt die Prüfung an: Datei aus dem Commit nehmen, **nicht** die Prüfung abschwächen.
- Ist doch etwas Vertrauliches auf GitHub gelandet: sofort dem Repository-Inhaber melden. Ein Schlüssel oder Kennwort gilt dann als verbraucht und wird ersetzt – Löschen allein genügt nicht.

## Signaturschlüssel
Die APK wird mit einem festen Schlüssel signiert, damit jede neue Version die installierte App ohne Datenverlust aktualisiert. Der Schlüssel liegt **nur** in den Repository-Secrets und beim Inhaber (sicher verwahrt, z. B. Passwort-Manager); im Repository liegt er nicht.
- `SB_KEYSTORE_B64` – Keystore-Datei (.jks) als Base64 (`base64 -w0 datei.jks`)
- `SB_KEYSTORE_PW` – Kennwort des Keystores
- `SB_KEY_ALIAS` – Name des Schlüssels
- `SB_KEY_PW` – Kennwort des Schlüssels

Der bis 1.22.0 benutzte Schlüssel lag öffentlich im Repository und ist verbraucht. Eine APK mit neuem Schlüssel lässt sich **nicht** über die alte App installieren: auf jedem Handy erst abgleichen (nichts mehr offen), App deinstallieren, neue APK installieren, neu koppeln.
Lokal bauen: die vier Werte als Umgebungsvariablen setzen (`SB_KEYSTORE` = Pfad zur .jks-Datei außerhalb des Repositorys); ohne sie signiert Gradle mit dem Debug-Schlüssel des Rechners (nur zum Ausprobieren).
