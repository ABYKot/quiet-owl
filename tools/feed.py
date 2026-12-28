#!/usr/bin/env python3
"""Writes windows-update.txt, the signed notice that tells installed copies about a new version.
Usage: feed.py signing.p12 Quiet-Owl-Setup.exe 1.4 v5.6 2026-12-28 out.txt "note" "note" ...   (needs openssl)"""
import base64, hashlib, json, os, subprocess, sys
key, setup, version, tag, date, out = sys.argv[1:7]
body = json.dumps({"version": version, "date": date,
    "url": "https://github.com/ayk-arena/quiet-owl/releases/download/" + tag + "/Quiet-Owl-Setup.exe",
    "sha256": hashlib.sha256(open(setup, "rb").read()).hexdigest(), "notes": sys.argv[7:]}, ensure_ascii=False).encode()
pem = subprocess.run(["openssl", "pkcs12", "-in", key, "-nodes", "-nocerts", "-passin", "pass:" + os.environ.get("QO_PASS", "quietstream")], capture_output=True, check=True).stdout
tmp = out + ".key"
try:
    with open(tmp, "wb") as f: f.write(pem)
    sig = subprocess.run(["openssl", "dgst", "-sha256", "-sign", tmp], input=body, capture_output=True, check=True).stdout
finally:
    if os.path.exists(tmp): os.remove(tmp)
with open(out, "wb") as f: f.write(base64.b64encode(sig) + b"\n" + body)
