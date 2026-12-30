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
    _updates(daten_ordner)
    web = os.path.join(os.path.dirname(os.path.abspath(geraet.__file__)), "web")
    for _ in range(20):          # nach einem Neustart der App kann der Port noch kurz belegt sein
        try:
            _port = geraet.start(daten=daten_ordner, web=web, port=geraet.PORT, app=True)
            break
        except OSError:
            time.sleep(0.25)
    if not _port:
        return 0
    k = _abgleich()
    if k:
        k.HINTERGRUND["moeglich"] = True
    for _ in range(100):         # bis der Dienst antwortet
        try:
            socket.create_connection(("127.0.0.1", _port), timeout=0.2).close()
            break
        except OSError:
            time.sleep(0.1)
    return _port


def _abgleich():
    """Abgleich mit dem Server (kopplung.py), wenn er im Hintergrund laufen kann; None beim älteren Hauptprogramm."""
    import kopplung
    return kopplung if hasattr(kopplung, "hintergrund_lauf") else None


def hintergrund():
    """Ein Abgleich im Hintergrund → Ergebnis; "aus" = die App streicht die Aufgabe bis zum nächsten Verlassen."""
    k = _abgleich() if _port else None
    return k.hintergrund_lauf() if k else "aus"


def hintergrund_stopp():
    k = _abgleich() if _port else None
    if k:
        k.hintergrund_stopp()


def app_stand(offen):
    """Die Oberfläche wurde geöffnet bzw. geschlossen. Geschlossen: kein Abgleich mehr, Daten verschließen."""
    k = _abgleich() if _port else None
    if k:
        (k.app_offen if offen else k.app_zu)()


def _updates(daten_ordner):
    """Updates dieser App einschalten (lib/geraetupdate.py) und das Ergebnis der letzten Installation feststellen. Ein Fehler hier hält den Start nicht auf."""
    try:
        import geraetupdate as G
        import server
        if "apk" in G.DATEI:
            G.EIN.update(art="apk", ordner=daten_ordner, huelle=1)
            G.beim_start(daten_ordner, server.VERSION)
    except ImportError:              # älteres Hauptprogramm
        pass
    except Exception as e:
        print("Updates:", e)


def apk_bereit(daten_ordner, version, still):
    import geraetupdate as G
    G.EIN.update(art="apk", ordner=daten_ordner, huelle=1)       # auch ohne laufenden Dienst (Wecker)
    return G.apk_bereit(daten_ordner, version, bool(still))


def apk_abgebrochen(daten_ordner, text):
    import geraetupdate as G
    G.apk_abgebrochen(daten_ordner, str(text))


def lokal_token():
    """Zugangswert, den die App der Oberfläche mitgibt (MainActivity lädt …/#lk=<Wert>); andere Apps auf dem Handy kennen ihn nicht."""
    import server
    return str(server.cfg.get("lokal_token") or "")
