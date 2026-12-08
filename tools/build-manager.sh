#!/usr/bin/env bash
# Packs manager/manager.html and its icon into one file, out/Yorkes-Kitchen-Manager.ps1,
# with the Firebase project's web key from app/google-services.json (not a secret: what it
# can do is limited by firestore.rules).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
mkdir -p "$ROOT/out"
python3 - "$ROOT" <<'PY'
import base64, json, sys
root = sys.argv[1]
gs = json.load(open(f"{root}/app/google-services.json"))
key = gs["client"][0]["api_key"][0]["current_key"]
html = open(f"{root}/manager/manager.html", encoding="utf-8").read().replace("@@FIREBASE_KEY@@", key)
ico = open(f"{root}/manager/yorkes-kitchen.ico", "rb").read()
ps = open(f"{root}/manager/manager.ps1", encoding="utf-8").read()
ps = ps.replace("@@HTML@@", base64.b64encode(html.encode("utf-8")).decode()).replace("@@ICO@@", base64.b64encode(ico).decode())
open(f"{root}/out/Yorkes-Kitchen-Manager.ps1", "w", encoding="utf-8", newline="\r\n").write(ps)
print("Built out/Yorkes-Kitchen-Manager.ps1")
PY
