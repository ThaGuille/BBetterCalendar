#!/usr/bin/env python3
"""
token_audit.py on small fixture trees: what accent_as_text and token_missing_in_a_mode flag and what they leave.
    python .claude/scripts/test/test_token_audit.py
"""
import json
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

AUDIT = Path(__file__).resolve().parents[1] / 'token_audit.py'
NS = 'xmlns:android="http://schemas.android.com/apk/res/android" xmlns:app="http://schemas.android.com/apk/res-auto"'
TOKENS = '<resources><color name="bb_primary">#000000</color></resources>'


def view(attr, value):
    return '<View %s %s="%s" />' % (NS, attr, value)


def style(name, item, value):
    return '<resources><style name="%s"><item name="%s">%s</item></style></resources>' % (name, item, value)


def selector(color):
    return '<selector %s><item android:color="@color/%s" /></selector>' % (NS, color)


def count(files, category):
    """Hits of the category in a tree with these res/ files (plus a matching day and night token)."""
    tree = {'values/colors.xml': TOKENS, 'values-notnight/colors.xml': TOKENS, **files}
    with tempfile.TemporaryDirectory() as root:
        script = Path(root, '.claude', 'scripts', AUDIT.name)
        script.parent.mkdir(parents=True)
        shutil.copy(AUDIT, script)
        for name, text in tree.items():
            path = Path(root, 'app', 'src', 'main', name if name.startswith('java/') else 'res/' + name)
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding='utf-8')
        out = subprocess.run([sys.executable, str(script), '--json'], capture_output=True, text=True,
                             encoding='utf-8', check=True).stdout
    return json.loads(out)['counts'][category]


def accent_cases():
    for attr in ('android:textColor', 'app:itemTextColor', 'app:itemIconTint', 'app:tabSelectedTextColor',
                 'app:tabIconTint', 'android:textColorHint', 'app:hintTextColor', 'app:helperTextTextColor',
                 'android:buttonTint', 'app:buttonIconTint', 'app:drawableStartTint'):
        for token in ('bb_primary', 'bb_accent_reward'):
            yield '%s %s' % (attr, token), {'layout/a.xml': view(attr, '@color/' + token)}, 1
        yield attr + ' bright', {'layout/a.xml': view(attr, '@color/bb_primary_bright')}, 0
    for attr in ('app:backgroundTint', 'app:indicatorColor', 'app:rippleColor'):
        yield attr + ' is a fill', {'layout/a.xml': view(attr, '@color/bb_primary')}, 0

    for item in ('colorPrimary', 'colorSecondary', 'colorAccent', 'colorControlActivated',
                 'android:colorPrimary', 'android:colorAccent'):
        yield 'theme ' + item, {'values/themes.xml': style('Theme.X', item, '@color/bb_primary')}, 1
        yield 'theme %s bright' % item, {'values/themes.xml': style('Theme.X', item, '@color/bb_primary_bright')}, 0
    picker = 'Theme.BBetter.PickerDialog'
    for item in ('android:colorPrimary', 'android:colorControlActivated'):
        yield 'picker ' + item, {'values/themes.xml': style(picker, item, '@color/bb_primary')}, 0
    yield 'picker colorAccent', {'values/themes.xml': style(picker, 'android:colorAccent', '@color/bb_primary')}, 1

    accent = {'color/sel.xml': selector('bb_primary')}
    plain = {'color/sel.xml': selector('bb_primary_bright')}
    for label, used in (('layout', {'layout/a.xml': view('android:textColor', '@color/sel')}),
                        ('tint', {'layout/a.xml': view('app:tint', '@color/sel')}),
                        ('style', {'values/styles.xml': style('S', 'iconTint', '@color/sel')}),
                        ('theme', {'values/themes.xml': style('Theme.X', 'colorPrimary', '@color/sel')}),
                        ('stroke', {'drawable/a.xml': '<shape %s><stroke android:color="@color/sel" /></shape>' % NS}),
                        ('java', {'java/A.java': 'v.setTextColor(ContextCompat.getColorStateList(c, R.color.sel));'})):
        yield 'selector with accent, ' + label, {**accent, **used}, 1
        yield 'selector without accent, ' + label, {**plain, **used}, 0
    yield 'selector with accent as a fill', {**accent, 'layout/a.xml': view('app:backgroundTint', '@color/sel')}, 0


def mode_cases():
    only = '<resources><color name="bb_primary">#000000</color><color name="bb_extra">#000000</color></resources>'
    yield 'both sets match', {}, 0
    yield 'missing in the day file', {'values/colors.xml': only}, 1
    yield 'missing in the night file', {'values-notnight/colors.xml': only}, 1


def main():
    fails = total = 0
    for category, cases in (('accent_as_text', accent_cases()), ('token_missing_in_a_mode', mode_cases())):
        for name, files, expected in cases:
            total += 1
            got = count(files, category)
            if got != expected:
                fails += 1
                print('FAIL %s: %s = %d, expected %d' % (name, category, got, expected))
    print('%d cases, %d failed' % (total, fails))
    return 1 if fails else 0


if __name__ == '__main__':
    sys.exit(main())
