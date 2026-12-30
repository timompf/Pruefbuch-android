"""Prüfungen am App-Projekt (früher Teil von tests/sicherheit_test.py des Hauptprogramms): kein Signaturschlüssel und kein Kennwort im
Repository (das Repository ist öffentlich), Lauf auf GitHub nimmt den Schlüssel nur aus den Secrets, HOST_REF gesetzt. Aufruf: python ci/pruefen.py"""
import os, re, subprocess, sys
B = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
fehler = []
def ok(b, t):
    print(("ok     " if b else "FEHLER ") + t); b or fehler.append(t)
g = open(os.path.join(B, "app", "build.gradle.kts"), encoding="utf-8").read()
ok(not re.search(r'(storePassword|keyPassword)\s*=\s*"', g), "kein Kennwort des Signaturschlüssels in build.gradle.kts")
w = open(os.path.join(B, ".github", "workflows", "apk.yml"), encoding="utf-8").read()
ok("SB_KEYSTORE_B64" in w and "secrets." in w, "Lauf auf GitHub nimmt den Schlüssel aus den Secrets")
ok(open(os.path.join(B, "HOST_REF"), encoding="utf-8").read().strip() != "", "HOST_REF nennt den Stand des Hauptprogramms")
ok(not re.search(r'keystore/|signatur\.properties|storePassword\s*=\s*sb', g), "build.gradle.kts greift auf keinen Schlüssel im Repository zurück")
ok(re.search(r'exit 1', w[w.find("name: Signaturschlüssel"):w.find("name: APK bauen")]) is not None, "ohne Signatur-Secrets kein Release (Lauf bricht ab)")
# Fremde Bausteine des Laufs stehen mit Prüfsumme da (30.12.2026): volle Kennung des Standes (40 Zeichen), Version als Kommentar dahinter
for z in w.split("\n"):
    u = re.match(r'^\s*(?:-\s*)?uses:\s*(\S+)(.*)$', z)
    if u and not u.group(1).startswith("./"):
        ok(re.fullmatch(r'[\w.-]+/[\w./-]+@[0-9a-f]{40}', u.group(1)) is not None and re.search(r'#\s*v\d+(\.\d+){0,2}\b', u.group(2)) is not None,
           "GitHub-Aktion mit voller Kennung und Version als Kommentar: " + u.group(1).split("@")[0])
dp = os.path.join(B, ".github", "dependabot.yml")
ok(os.path.isfile(dp) and "github-actions" in open(dp, encoding="utf-8").read(), "Dependabot schlägt neue Stände der Aktionen vor")

m = open(os.path.join(B, "app", "src", "main", "AndroidManifest.xml"), encoding="utf-8").read()
ok(re.search(r'android:name="\.UpdateEmpfaenger" android:exported="false"', m) is not None, "Installation neuer Versionen ist von anderen Apps nicht erreichbar")
ok(re.search(r'android:name="\.HintergrundDienst" android:permission="android\.permission\.BIND_JOB_SERVICE" android:exported="false"', m) is not None, "Abgleich im Hintergrund startet nur Android selbst")

# Vertrauliches: verbotene Dateiarten und Inhalte in allen eingecheckten Dateien
VERBOTEN = re.compile(r'(^|/)(keystore/|Fachwissen/|signatur\.properties$|\.env(\..*)?$|GitHub-Secrets[^/]*$)|\.(jks|keystore|p12|pfx|pem|key|p8)$', re.I)
INHALT = [
    (re.compile(rb'-----BEGIN [A-Z ]*PRIVATE KEY-----'), "privater Schlüssel"),
    (re.compile(rb'\b(gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,})'), "GitHub-Token"),
    (re.compile(rb'(?im)\b(store|key)Pass(word)?\s*[=:]\s*["\']?[^\s"\'(){}$]{4,}["\']?\s*$'), "Kennwort eines Schlüssels"),
]
try:
    dateien = subprocess.run(["git", "-C", B, "ls-files", "-z"], capture_output=True, check=True).stdout.decode("utf-8").split("\0")
except (OSError, subprocess.CalledProcessError):
    dateien = []
ok(bool(dateien), "Dateiliste aus git gelesen")
for f in filter(None, dateien):
    ok(not VERBOTEN.search(f), "keine verbotene Datei im Repository: " + f) if VERBOTEN.search(f) else None
    pfad = os.path.join(B, f)
    if os.path.isfile(pfad) and os.path.getsize(pfad) < 5_000_000 and f != "ci/pruefen.py":
        d = open(pfad, "rb").read()
        for r, art in INHALT:
            if r.search(d): ok(False, "%s in %s" % (art, f))
ok(True, "%d eingecheckte Dateien auf Schlüssel, Tokens und verbotene Dateiarten geprüft" % len([f for f in dateien if f]))
sys.exit(1 if fehler else 0)
