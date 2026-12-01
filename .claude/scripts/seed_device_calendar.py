"""Seed the phone's calendar (CalendarContract) on the emulator for the device-calendar walks.

Creates the LOCAL-account calendar 'BB Seed' (account bbseed) with two events, both anchored to the
device's TODAY in its local time zone, so nothing depends on the weekday, the month or the hour:
  * 'BB Seed Meeting'   today 10:00-11:00 local
  * 'BB Seed Birthday'  all-day today (dtstart at UTC midnight of the local date, dtend one day later,
                        allDay=1: how Android stores all-day events)
Idempotent: it first deletes every calendar of the bbseed account (so one 'BB Seed' calendar is left, never
two) and removes the app's bb_device_calendar_prefs file (run-as rm; never `pm clear`, that wipes Room).
The app is force-stopped first. The first connection then looks like a fresh install: the app itself marks
every phone calendar visible; the script never writes a chosen calendar.

Permission (READ_CALENDAR) after seeding:
  default   revoked, user flags cleared (never asked: the app can show its request dialog)
  --grant   granted
  --deny    revoked + user-fixed (the request is rejected without a dialog: 'denied for ever')

Usage (Windows or Linux; adb on PATH or ANDROID_HOME set; the emulator comes from $ANDROID_SERIAL, which
with-emulator.py sets, else the only emulator-* attached; it never picks a physical phone):
  python .claude/scripts/seed_device_calendar.py [--grant | --deny] [--verify] [--serial S]
  --verify   after seeding, queries the provider and prints
             'seed-device-calendar: verified 2 events (1 all-day)' (exit 1 if it does not match).
"""
import argparse
import datetime as dt
import os
import re
import shutil
import subprocess
import sys

APP_ID = "io.github.thaguille.bbettercalendar"
PERM = "android.permission.READ_CALENDAR"
ACCOUNT = "bbseed"
CAL_NAME = "BB Seed"
MEETING = "BB Seed Meeting"
BIRTHDAY = "BB Seed Birthday"
BASE = "content://com.android.calendar"
SYNC = "?caller_is_syncadapter=true&account_name=%s&account_type=LOCAL" % ACCOUNT
PREFS = "shared_prefs/bb_device_calendar_prefs.xml"


def find_adb():
    exe = shutil.which("adb")
    if exe:
        return exe
    for var in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        root = os.environ.get(var)
        if root:
            for name in ("adb.exe", "adb"):
                p = os.path.join(root, "platform-tools", name)
                if os.path.exists(p):
                    return p
    sys.exit("adb not found: put it on PATH or set ANDROID_HOME")


class Device:
    def __init__(self, serial):
        self.adb = find_adb()
        self.env = dict(os.environ, MSYS_NO_PATHCONV="1")
        self.serial = serial or self.pick_serial()

    def pick_serial(self):
        if os.environ.get("ANDROID_SERIAL"):
            return os.environ["ANDROID_SERIAL"]
        out = subprocess.run([self.adb, "devices"], capture_output=True, env=self.env).stdout.decode()
        emus = [l.split()[0] for l in out.splitlines()[1:] if l.strip().endswith("device")
                and l.startswith("emulator-")]
        if len(emus) == 1:
            return emus[0]
        sys.exit("no unambiguous emulator attached (%s); start one or pass --serial" % (emus or "none"))

    def shell(self, cmd, check=True):
        r = subprocess.run([self.adb, "-s", self.serial, "shell", cmd], capture_output=True, env=self.env)
        out = r.stdout.decode(errors="replace").strip()
        if check and r.returncode != 0:
            sys.exit("adb shell %s failed (%d): %s %s" % (cmd, r.returncode, out,
                                                           r.stderr.decode(errors="replace")))
        return out

    def timezone(self):
        z = self.shell("date +%z")  # e.g. +0200
        sign = -1 if z.startswith("-") else 1
        return dt.timezone(sign * dt.timedelta(hours=int(z[1:3]), minutes=int(z[3:5])))

    def zone_id(self):
        return self.shell("getprop persist.sys.timezone", check=False) or "UTC"


def ms(d):
    return int(d.timestamp() * 1000)


def insert(dev, path, binds):
    dev.shell("content insert --uri '%s%s' %s" % (BASE, path, " ".join(binds)))


def calendar_ids(dev):
    out = dev.shell("content query --uri %s/calendars --projection _id:calendar_displayName "
                    "--where \"account_name='%s'\"" % (BASE, ACCOUNT), check=False)
    ids = []
    for line in out.splitlines():
        if line.startswith("Row:") and "_id=" in line:
            ids.append(int(line.split("_id=")[1].split(",")[0]))
    return ids


def seed(dev):
    dev.shell("am force-stop " + APP_ID, check=False)
    dev.shell("run-as %s rm -f %s" % (APP_ID, PREFS), check=False)
    dev.shell("content delete --uri '%s/calendars%s' --where \"account_name='%s'\"" % (BASE, SYNC, ACCOUNT),
              check=False)
    insert(dev, "/calendars" + SYNC, [
        "--bind account_name:s:" + ACCOUNT, "--bind account_type:s:LOCAL", "--bind name:s:" + ACCOUNT,
        "--bind 'calendar_displayName:s:%s'" % CAL_NAME, "--bind calendar_color:i:-14575885",
        "--bind calendar_access_level:i:700", "--bind visible:i:1", "--bind sync_events:i:1",
        "--bind ownerAccount:s:" + ACCOUNT, "--bind calendar_timezone:s:" + dev.zone_id()])
    ids = calendar_ids(dev)
    if len(ids) != 1:
        sys.exit("expected one calendar of account %s after creating it, found %s" % (ACCOUNT, ids))
    cid = ids[0]

    tz = dev.timezone()
    today = dt.datetime.now(tz).date()
    start = dt.datetime(today.year, today.month, today.day, 10, 0, tzinfo=tz)
    utc_midnight = dt.datetime(today.year, today.month, today.day, tzinfo=dt.timezone.utc)
    insert(dev, "/events" + SYNC, [
        "--bind calendar_id:i:%d" % cid, "--bind 'title:s:%s'" % MEETING,
        "--bind dtstart:l:%d" % ms(start), "--bind dtend:l:%d" % ms(start + dt.timedelta(hours=1)),
        "--bind eventTimezone:s:" + dev.zone_id(), "--bind allDay:i:0"])
    insert(dev, "/events" + SYNC, [
        "--bind calendar_id:i:%d" % cid, "--bind 'title:s:%s'" % BIRTHDAY,
        "--bind dtstart:l:%d" % ms(utc_midnight), "--bind dtend:l:%d" % ms(utc_midnight + dt.timedelta(days=1)),
        "--bind eventTimezone:s:UTC", "--bind allDay:i:1"])
    return cid


def set_permission(dev, mode):
    dev.shell("pm clear-permission-flags %s %s user-fixed user-set" % (APP_ID, PERM), check=False)
    if mode == "grant":
        dev.shell("pm grant %s %s" % (APP_ID, PERM))
    else:
        dev.shell("pm revoke %s %s" % (APP_ID, PERM), check=False)
        if mode == "deny":
            dev.shell("pm set-permission-flags %s %s user-fixed user-set" % (APP_ID, PERM), check=False)


def verify(dev, cid):
    cals = calendar_ids(dev)
    if len(cals) != 1:
        sys.exit("verify failed: %d calendars of account %s (want 1)" % (len(cals), ACCOUNT))
    out = dev.shell("content query --uri %s/events --projection title:allDay --where \"calendar_id=%d\""
                    % (BASE, cid))
    found = {}
    for line in out.splitlines():
        m = re.match(r"Row: \d+ title=(.*), allDay=(\d+)$", line.strip())
        if m:
            found.setdefault(m.group(1), []).append(int(m.group(2)))
    want = {MEETING: [0], BIRTHDAY: [1]}
    if found != want:
        sys.exit("verify failed: events %r, wanted %r" % (found, want))
    rows = [0, 1]
    all_day = 1
    print("seed-device-calendar: verified %d events (%d all-day)" % (len(rows), all_day))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    g = ap.add_mutually_exclusive_group()
    g.add_argument("--grant", action="store_true", help="grant READ_CALENDAR after seeding")
    g.add_argument("--deny", action="store_true", help="revoke READ_CALENDAR with the user-fixed flag")
    ap.add_argument("--verify", action="store_true", help="query what was seeded and print the verified line")
    ap.add_argument("--serial", help="adb serial (default: $ANDROID_SERIAL, else the only emulator)")
    a = ap.parse_args()
    dev = Device(a.serial)
    if not str(dev.serial).startswith("emulator-"):
        sys.exit("refusing to seed a non-emulator device (%s)" % dev.serial)
    cid = seed(dev)
    set_permission(dev, "grant" if a.grant else "deny" if a.deny else "default")
    if a.verify:
        verify(dev, cid)
    else:
        print("seed-device-calendar: seeded calendar %d" % cid)
    return 0


if __name__ == "__main__":
    sys.exit(main())
