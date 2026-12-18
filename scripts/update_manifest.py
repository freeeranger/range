#!/usr/bin/env python3
"""Describe a built APK for the in-app updater, and copy it out for a GitHub release.

Usage: python3 -I scripts/update_manifest.py <app> <apk-name> <out-dir> [--since <tag>]
Reads the app's github release build (apps/<app>/build/outputs/apk/github/release), copies the
APK to <out-dir>/<apk-name> and writes <out-dir>/<app>.json:

  {"app", "versionCode", "versionName", "apk", "sha256", "changes": [{"code", "text"}]}

"changes" lists the app's recent feat, fix and perf commits, newest first, each with the
version code (commit count) it arrived in, so the app can show what's new since the version
it has. With --since, <out-dir>/<app>-notes.md lists the changes after that tag, for a release.
"""

import hashlib
import json
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LIMIT = 50


def git(*args):
    return subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True, check=True).stdout.strip()


def changes(app):
    pattern = re.compile(rf"^(feat|fix|perf)\({re.escape(app)}\)!?: (.+)$")
    found = []
    for line in git("log", "--format=%H %s", "-n", "2000", "HEAD").splitlines():
        sha, _, subject = line.partition(" ")
        match = pattern.match(subject)
        if match:
            text = match.group(2)
            found.append({"code": int(git("rev-list", "--count", sha)), "text": text[0].upper() + text[1:]})
            if len(found) == LIMIT:
                break
    return found


def main():
    args = sys.argv[1:]
    since = None
    if "--since" in args:
        i = args.index("--since")
        since = args[i + 1] if i + 1 < len(args) else ""
        del args[i:i + 2]
    app, apk_name, out = args
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)

    build = ROOT / f"apps/{app}/build/outputs/apk/github/release"
    element = json.loads((build / "output-metadata.json").read_text())["elements"][0]
    apk = build / element["outputFile"]
    shutil.copyfile(apk, out / apk_name)

    manifest = {
        "app": app,
        "versionCode": element["versionCode"],
        "versionName": element["versionName"],
        "apk": apk_name,
        "sha256": hashlib.sha256(apk.read_bytes()).hexdigest(),
        "changes": changes(app),
    }
    (out / f"{app}.json").write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n")

    if since is not None:
        floor = int(git("rev-list", "--count", since)) if since else 0
        notes = [f"- {c['text']}" for c in manifest["changes"] if c["code"] > floor]
        (out / f"{app}-notes.md").write_text("\n".join(notes or ["- First release"]) + "\n")
    print(f"{app} {manifest['versionName']} ({manifest['versionCode']}): {len(manifest['changes'])} changes listed")


if __name__ == "__main__":
    main()
