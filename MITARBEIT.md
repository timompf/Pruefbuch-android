# Mitarbeit – Android-App

Die Regeln stehen ausführlich in `MITARBEIT.md` von **Pruefbuch-Host** und gelten hier genauso: Branch je Aufgabe, Pull Request nach `main`, Freigabe durch die andere Person, nie direkt auf `main`.

Besonderheiten:
- Hier liegt nur die App-Hülle; Programmänderungen gehören nach Pruefbuch-Host.
- `HOST_REF` bestimmt, welcher Stand des Hauptprogramms in die APK kommt (Standard `main`). Nach einem Release in Pruefbuch-Host wird die App automatisch gebaut, wenn dort `ANDROID_DISPATCH_TOKEN` gesetzt ist; sonst Actions › „Android-APK bauen“ › „Run workflow“.
- Secrets (Settings › Secrets and variables › Actions): `HOST_TOKEN` (fein abgestufter Token mit Lesezugriff „Contents“ auf Pruefbuch-Host), `SB_KEYSTORE_B64`, `SB_KEYSTORE_PW`, `SB_KEY_ALIAS`, `SB_KEY_PW` (siehe `keystore/LIES-MICH.txt`).
