"""CI-Rauchtest: startet das Servicebuch wie in der App (android_main, Python 3.11) und prüft Oberfläche, eigene Datenbank und Koppel-Schnittstelle.
Aufruf: PYTHONPATH=host:host/lib:app/src/main/python python ci/smoke.py   (host/ = Klon von Pruefbuch-Host)"""
import json, sys, tempfile, urllib.request, urllib.error
import android_main, geraet
geraet.PORT = 0     # im Test ein freier Port (in der App fest)
port = android_main.start(tempfile.mkdtemp())
B = "http://127.0.0.1:%d" % port
LK = android_main.lokal_token()      # Zugangswert, den die App der Oberfläche mitgibt
def hol(p, daten=None, mit=True):
    try:
        r = urllib.request.Request(B + p, data=json.dumps(daten).encode() if daten is not None else None, headers=dict({"Content-Type": "application/json"}, **({"X-SB-Lokal": LK} if mit else {})))
        with urllib.request.urlopen(r, timeout=20) as x: return x.status, x.read()
    except urllib.error.HTTPError as e: return e.code, e.read()
fehler = []
def ok(b, t):
    print(("ok     " if b else "FEHLER ") + t); b or fehler.append(t)
ok(port > 0, "Servicebuch auf dem Gerät gestartet")
c, s = hol("/"); ok(c == 200 and b"BMA Servicebuch" in s, "Oberfläche")
for p in ("/js/app.js", "/js/scan.js", "/app.css", "/katalog.json", "/zxing/zx.js", "/zxing/zxing_reader.wasm"):
    c, s = hol(p); ok(c == 200 and len(s) > 100, "GET " + p)
ok(len(LK) >= 20 and hol("/geraet/status", mit=False)[0] == 403, "ohne Zugangswert der App: kein Zugriff (andere Apps)")
c, s = hol("/geraet/status"); st = json.loads(s); ok(c == 200 and st["geraet"] and st["app"] and not st["gekoppelt"] and not st["eingerichtet"], "Status: Gerät, nicht gekoppelt")
c, s = hol("/api/status"); ok(c == 200 and json.loads(s)["geraet"], "eigene Datenbank und Schnittstellen laufen ohne Server")
c, s = hol("/geraet/koppeln", {"adresse": "http://127.0.0.1:1", "code": "ABCD2345"}); ok(c == 502, "Koppeln ohne erreichbaren Server: verständlicher Fehler")
c, s = hol("/api/einrichten", {"login": "lokal", "name": "Lena Lokal", "passwort": "lokal12345"}); ok(c == 200 and json.loads(s)["token"], "ohne Server einrichten und anmelden")
try:
    import geraetupdate
except ImportError:
    geraetupdate = None
if geraetupdate:      # Updates der App (Hauptprogramm ab 1.31)
    t = json.loads(s)["token"]
    r = urllib.request.Request(B + "/api/geraet/update", headers={"X-SB-Lokal": LK, "Authorization": "Bearer " + t})
    u = json.loads(urllib.request.urlopen(r, timeout=20).read()); ok(u["art"] == "apk" and u["lage"] == "aktuell", "Updates der App eingeschaltet")
    ok(android_main.apk_bereit(geraetupdate.EIN["ordner"], "1.0.0", True) == "", "ohne geladene Version nichts zu installieren")
import kopplung
neu = hasattr(kopplung, "hintergrund_lauf")      # Abgleich im Hintergrund (Hauptprogramm ab 30.12.2026); ein älteres tut nichts
ok(android_main.hintergrund() == "aus", "Hintergrund: ohne Server kein Abgleich"); android_main.hintergrund_stopp()
st = json.loads(hol("/geraet/status")[1]); ok(not neu or st["hintergrund"]["moeglich"], "Hintergrund: in der App möglich")
ok(st["offen_daten"], "angemeldet: Daten geöffnet"); android_main.app_stand(False)
ok(not neu or not json.loads(hol("/geraet/status")[1])["offen_daten"], "App geschlossen: Daten verschlossen"); android_main.app_stand(True)
sys.exit(1 if fehler else 0)
