#!/usr/bin/env python3
"""
The per-edit hook (check-legacy-palette.js through run-hook.js): what it flags, and how long it takes.
    python .claude/scripts/test/test_palette_hook.py [--against <run-hook.js of another checkout>]
--against compares verdict and flagged categories with another version of the hook, and the time of both.
"""
import json
import re
import statistics
import subprocess
import sys
import time
from pathlib import Path

HOOK = Path(__file__).resolve().parents[2] / 'hooks' / 'run-hook.js'
RES = 'C:\\\\repo\\\\app\\\\src\\\\main\\\\res\\\\'.replace('\\\\', '\\')
CASES = [  # (file, added text, expected number of flagged categories)
    ('Foo.java', 'int a = R.color.bb_surface;', 0),
    ('Foo.java', 'int a = R.color.verde; int b = R.color.verde;', 1),
    ('Foo.java', 'int a = R.color.white_smoke;', 0),
    ('Foo.java', 'v.setTextSize(14); setTheme(R.style.X); Color.WHITE', 3),
    ('Foo.kt', 'Color.parseColor("#fff"); R.font.nunito; R.color.amber_400', 3),
    (RES + 'layout\\a.xml', 'android:background="#FF00AA" android:textSize="14sp"', 2),
    (RES + 'layout\\a.xml', 'android:text="&#8230;" app:tint="@color/bb_primary"', 0),
    (RES + 'drawable\\ic_launcher_background.xml', 'android:fillColor="#FF00AA"', 0),
    (RES + 'values\\colors.xml', '<color name="x">@color/amber_400</color>', 0),
    (RES + 'values\\styles_x.xml', '<item name="android:fontFamily">@font/fraunces</item>', 2),
    (RES + 'values\\styles_typography.xml', '<item name="android:fontFamily">@font/nunito</item>', 0),
    ('README.md', '@color/white', 0),
]


def run(hook, payload):
    t = time.perf_counter()
    r = subprocess.run(['node', str(hook), 'check-legacy-palette'], input=payload, capture_output=True, text=True, encoding='utf-8')
    return r.returncode, re.findall(r'^  - (.+?):', r.stderr, re.M), time.perf_counter() - t


def main():
    other = Path(sys.argv[2]) if sys.argv[1:2] == ['--against'] else None
    fails, mine, theirs = 0, [], []
    for i, (file, text, expected) in enumerate(CASES):
        tool = [{'new_string': text}, {'content': text}, {'edits': [{'new_string': text}]}][i % 3]
        payload = json.dumps({'tool_input': {'file_path': file, **tool}})
        code, labels, secs = run(HOOK, payload)
        mine.append(secs)
        ok = len(labels) == expected and code == (2 if expected else 0)
        if other:
            code2, labels2, secs2 = run(other, payload)
            theirs.append(secs2)
            ok = ok and (code2, labels2) == (code, labels)
        fails += 0 if ok else 1
        print(f'  {"ok  " if ok else "FAIL"} {file.split(chr(92))[-1]}: {text[:60]}  -> {code} {labels}')
    before = f'{statistics.median(theirs) * 1000:.0f} ms -> ' if theirs else ''
    print(f'BENCH hook-por-edicion: {before}{statistics.median(mine) * 1000:.0f} ms (mediana de {len(CASES)})')
    print('test-palette-hook: ' + ('all good' if not fails else f'{fails} FAILED'))
    return 1 if fails else 0


if __name__ == '__main__':
    sys.exit(main())
