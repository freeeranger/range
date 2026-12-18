#!/usr/bin/env python3
"""Print the apps a push to main changed, for the nightly build: "apps=tasks lift".

Usage: python3 -I scripts/changed_apps.py <before-sha> <after-sha>
A change to shared code (range-ui, build-logic, Gradle files, the nightly workflow or these
scripts) counts for every app. A push that GitHub can't diff (a new branch, a forced push, a
manual run) builds them all. Changes to docs alone build nothing.
"""

import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
APPS = sorted(p.name for p in (ROOT / "apps").iterdir() if (p / "build.gradle.kts").exists())
SHARED = (
    "range-ui/",
    "build-logic/",
    "gradle/",
    "build.gradle.kts",
    "settings.gradle.kts",
    "gradle.properties",
    ".github/workflows/nightly.yml",
    "scripts/changed_apps.py",
    "scripts/update_manifest.py",
)


def changed_files(before, after):
    if not before or set(before) == {"0"}:
        return None
    result = subprocess.run(["git", "diff", "--name-only", before, after], cwd=ROOT, capture_output=True, text=True)
    if result.returncode != 0:
        return None
    return [line for line in result.stdout.splitlines() if line]


def main():
    before = sys.argv[1] if len(sys.argv) > 1 else ""
    after = sys.argv[2] if len(sys.argv) > 2 else "HEAD"
    files = changed_files(before, after)
    if files is None or any(f.startswith(SHARED) for f in files):
        apps = APPS
    else:
        apps = [app for app in APPS if any(f.startswith(f"apps/{app}/") for f in files)]
    print("apps=" + " ".join(apps))


if __name__ == "__main__":
    main()
