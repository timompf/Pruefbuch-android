"""Startpunkt in der Android-App (Chaquopy). Das vollständige Servicebuch läuft lokal auf 127.0.0.1 mit eigener Datenbank im privaten Speicher
der App und ist von außen nicht erreichbar; mit dem gekoppelten Server gleicht es selbsttätig ab (siehe geraet.py, kopplung.py)."""
import os
import socket
import time

_port = 0


def start(daten_ordner):
    """Startet den Dienst (einmal je Prozess) und liefert den lokalen Port; 0 = der feste Port ist belegt. daten_ordner: privater Speicher der App."""
    global _port
    if _port:
        return _port
    import geraet
    os.makedirs(daten_ordner, exist_ok=True)
    web = os.path.join(os.path.dirname(os.path.abspath(geraet.__file__)), "web")
    for _ in range(20):          # nach einem Neustart der App kann der Port noch kurz belegt sein
        try:
            _port = geraet.start(daten=daten_ordner, web=web, port=geraet.PORT, app=True)
            break
        except OSError:
            time.sleep(0.25)
    if not _port:
        return 0
    for _ in range(100):         # bis der Dienst antwortet
        try:
            socket.create_connection(("127.0.0.1", _port), timeout=0.2).close()
            break
        except OSError:
            time.sleep(0.1)
    return _port


def lokal_token():
    """Zugangswert, den die App der Oberfläche mitgibt (MainActivity lädt …/#lk=<Wert>); andere Apps auf dem Handy kennen ihn nicht."""
    import server
    return str(server.cfg.get("lokal_token") or "")
