"""Prüfungen am App-Projekt (früher Teil von tests/sicherheit_test.py des Hauptprogramms): kein Kennwort des Signaturschlüssels im Quelltext,
Lauf auf GitHub nimmt den Schlüssel aus den Secrets, HOST_REF gesetzt. Aufruf: python ci/pruefen.py"""
import os, re, sys
B = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
fehler = []
def ok(b, t):
    print(("ok     " if b else "FEHLER ") + t); b or fehler.append(t)
g = open(os.path.join(B, "app", "build.gradle.kts"), encoding="utf-8").read()
ok(not re.search(r'(storePassword|keyPassword)\s*=\s*"', g), "kein Kennwort des Signaturschlüssels in build.gradle.kts")
w = open(os.path.join(B, ".github", "workflows", "apk.yml"), encoding="utf-8").read()
ok("SB_KEYSTORE_B64" in w and "secrets." in w, "Lauf auf GitHub nimmt den Schlüssel aus den Secrets")
ok(open(os.path.join(B, "HOST_REF"), encoding="utf-8").read().strip() != "", "HOST_REF nennt den Stand des Hauptprogramms")
sys.exit(1 if fehler else 0)
