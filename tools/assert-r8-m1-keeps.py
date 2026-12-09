#!/usr/bin/env python3
"""Fail closed if release packaging loses M1 reflection and app_process entry points."""
from pathlib import Path
import re
import sys

mapping = Path(sys.argv[1] if len(sys.argv) > 1 else "android/app/build/outputs/mapping/prodRelease/mapping.txt")
if not mapping.is_file():
    raise SystemExit(f"missing R8 mapping file: {mapping}")
text = mapping.read_text(errors="replace")
# Actual names in this repository (the M3 draft used obsolete WhaleShellEntry/WhaleAudioInjectorService names).
expected = [
    "com.rvc.app.inject.WhaleShellMain",
    "com.rvc.app.inject.WhaleInjectorService",
    "com.rvc.app.inject.WhaleShellBinderProvider",
]
missing = []
for original in expected:
    if not re.search(rf"^{re.escape(original)}\s+->\s+{re.escape(original)}:", text, re.M):
        missing.append(original)
if missing:
    raise SystemExit("R8 renamed or removed M1 reflection entry points: " + ", ".join(missing))
print("R8 M1 reflection entry points retained:", ", ".join(expected))
