#!/usr/bin/env python3
"""
Benchmark of the UI driver on a real emulator: `uiautomator dump` (before) against the dump server (after).
    python .claude/scripts/with-emulator.py -- python .claude/scripts/test/bench_ui_driver.py [--pkg P] [--steps F]
Read-only for the app's data. Prints the time of one dump, checks that both dumps describe the same nodes (id, text,
description, bounds) and, with --steps, runs that steps file both ways.
"""
import argparse
import os
import statistics
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parents[2] / 'skills' / 'adb-ui-test' / 'scripts'
sys.path.insert(0, str(SCRIPTS))
import bbadb  # noqa: E402


def nodes(raw):
    keys = ('resource-id', 'text', 'content-desc', 'bounds', 'clickable', 'enabled', 'class')
    return [tuple(n.get(k, '') for k in keys) for n in ET.fromstring(raw.strip()).iter('node')]


def timed(serial, n):
    raw, times = None, []
    for _ in range(n):
        t = time.perf_counter()
        raw = bbadb.ui_dump(serial)
        times.append(time.perf_counter() - t)
        if raw is None:
            print('  a dump failed')
    return raw, times


def main():
    p = argparse.ArgumentParser()
    p.add_argument('--pkg', default=bbadb.PKG)
    p.add_argument('--steps')
    p.add_argument('-n', type=int, default=6)
    a = p.parse_args()
    serial = bbadb.serial_of(None)
    if a.steps:
        for mode in ('0', '1'):
            r = subprocess.run([sys.executable, str(SCRIPTS / 'bbadb.py'), 'run-steps', a.steps, '--pkg', a.pkg, '--serial', serial],
                               env=dict(os.environ, BB_UI_SERVER=mode), capture_output=True, text=True, encoding='utf-8')
            fails = [l for l in r.stdout.splitlines() if '[FAIL]' in l]
            print(f"BENCH recorrido [{'antes' if mode == '0' else 'despues'}] {r.stdout.strip().splitlines()[-1]}", *fails, sep='\n  ')
    bbadb.adb('shell', 'am', 'start', '-n', f'{a.pkg}/{bbadb.NAMESPACE}.configuration.SplashActivity',
              '--ez', 'bb_skip_welcome', 'true', serial=serial)
    time.sleep(4)
    os.environ['BB_UI_SERVER'] = '0'
    old, slow = timed(serial, a.n)
    os.environ['BB_UI_SERVER'] = '1'
    t = time.perf_counter()
    if bbadb.ui_server(serial) is None:
        print('the dump server did not start')
        return 1
    start = time.perf_counter() - t
    new, quick = timed(serial, a.n)
    same = old and new and nodes(old) == nodes(new)
    print(f'BENCH volcado: {statistics.median(slow) * 1000:.0f} ms -> {statistics.median(quick) * 1000:.0f} ms '
          f'(mediana de {a.n}; arrancar el servidor una vez: {start * 1000:.0f} ms)')
    print(f'nodos: {len(nodes(old))} / {len(nodes(new))}, iguales: {bool(same)}')
    if not same:
        x, y = set(nodes(old)), set(nodes(new))
        for d in list(x - y)[:6]:
            print('  solo uiautomator', d)
        for d in list(y - x)[:6]:
            print('  solo servidor', d)
    return 0 if same else 1


if __name__ == '__main__':
    sys.exit(main())
