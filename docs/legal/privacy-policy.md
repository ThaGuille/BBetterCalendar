---
title: BBetter — Privacy Policy
permalink: /legal/privacy-policy/
---

# BBetter — Privacy Policy

**Version:** 1.4 (the in-app accessibility disclosure now also explains that block mode covers the other apps
during a focus round, so `ConsentRecord.ACCESSIBILITY_DISCLOSURE_VERSION` is 3; the data BBetter reads has not
changed). 1.3 (BBetter can now also save the events you create to your phone's calendar, only if you turn it
on, and keep your own notes about a phone event). 1.2: limits can now cover part of the day, or the whole phone, and are set in the Blocking tab;
the accessibility disclosure changed with them, so that version was 2;
`ConsentRecord.USAGE_ACCESS_DISCLOSURE_VERSION` stays at 1. 1.1 added the phone calendar.
**Last updated:** 2026-12-28
**Public URL:** <https://thaguille.github.io/BBetterCalendar/legal/privacy-policy/>
(GitHub Pages, source `main` / `docs`; this file is the source rendered there and linked from
both in-app disclosures and the Play listing)
**Scope at this version:** Phase 2 — phone & app-usage measurement (`PACKAGE_USAGE_STATS`); Phase 3 —
optional time limits (per hour, per few hours or per day, for one app or for the whole phone) with
notifications, computed from the same on-device usage data; and Phase 4a — optional **pausing** of apps
that reached a limit, via an Accessibility service that detects the foreground app and covers it (no new
data type, no network, on-device only); and
the optional **phone calendar** connection (`READ_CALENDAR`), which shows your phone's events inside BBetter,
and the separate option to save your BBetter events to it (`WRITE_CALENDAR`).

> This in-repo file is the **source of truth**. The public privacy-policy page linked from the Play
> listing and from inside the app mirrors this text verbatim. Keep them in sync; bump the version
> when the substance changes (which also re-triggers the in-app disclosure + consent).

## Summary (the whole policy in one line)

BBetter is a personal productivity & digital-wellbeing app. The usage information and the calendar
events it reads **stay on your device, are never uploaded or shared by BBetter, and are never used for ads or
analytics.** You choose which apps to limit and which calendars to show, and you can turn it all off at
any time.

## What we access

With your explicit consent (you grant **Usage access** in system Settings), BBetter reads:

- **Per-app foreground time** — how long each app has been in the foreground, via Android's
  `UsageStatsManager`. We use this to show the time you spend in each app and on the phone, by hour, day,
  week or month, and to count it against the limits you set.
- **The list of installed apps** — to let you pick which apps to limit and to show each app's name
  and icon. This is read from the device's `PackageManager`.

- **The foreground app's package name (only if you turn on the Accessibility service, Phase 4a)** — so that
  a limit can pause an app and not only warn you, BBetter uses an **Accessibility service** that receives a
  signal when an app comes to the foreground. It reads **only the package name** of that app to decide
  whether one of your limits (for that app or for the whole phone) or the focus shield of a running
  pomodoro applies to it. It does **not** retrieve window content (`canRetrieveWindowContent="false"`), read
  text on screen or capture keystrokes. When a limit is reached, BBetter draws its own full-screen cover
  over the app (and, as a fallback, sends you to the home screen).

**Your phone's calendar (optional).** Only if you tap **Connect** in the Calendar screen and grant the
Android **Calendar** permission, BBetter reads:

- **The list of calendars on your phone** — name, colour, the account each one belongs to, and whether it
  is read-only — so you can choose which ones to show.
- **The events of the calendars you chose** — title, start and end, all-day flag, location and
  description — to show them next to your BBetter entries.

BBetter does not change or delete those events and does not read the guest list. They are read when they are
shown and are **not copied** into BBetter's database, with one exception: if you add something of your own to
an event (a project, a tag, a note, a "done" mark or a focus session), BBetter saves that together with the
event's title, description, start and end, only on your device.

**Saving your events to the phone's calendar (optional, off by default).** Only if you turn on **Save my events
to the phone too** and allow it, each event you create in BBetter from then on is also saved in the calendar
you choose. BBetter changes or deletes there only the events it created, when you edit or delete them in
BBetter. If that calendar belongs to an account (for example Google), your phone syncs it with that service
like any other event of yours; that is done by your phone and the account provider, not by BBetter.

We do **not** read the contents of any app, your messages, your keystrokes, your location, your
contacts, your files, or anything you type. BBetter has no account and no login.

## Why we access it

Solely to display **your own** information back to you inside the app and to apply the limits you set: your
usage (in the Progress screen and the Blocking tab) and, if you connect it, your phone's calendar (in the
Calendar screen). There is no other purpose.

**Limits (optional, Phase 3):** if you set a limit for an app or for the whole phone, BBetter compares your
on-device usage against it and shows a plain notification when you're close to it or reach it. This is
computed and stored entirely on-device — the limits, the "already warned" markers, the record of the pauses
of the last 90 days and the check itself never leave your phone.

**Pausing apps (optional, Phase 4a):** if you also turn on the Accessibility service, BBetter covers the app
with a full-screen notice once a limit is reached, until the hour or the day it counts ends. A limit for the
whole phone covers every app except the ones that must keep working (phone calls, the home screen, the
keyboard, the system) and the ones you mark as always allowed. The phone's **Settings** and the uninstall
dialog are never covered, so you can always turn BBetter off or remove it. This, and the focus shield you can turn on for
a pomodoro, are the **only** things the Accessibility service does — it is not a screen reader or assistive
tool, and it reads no screen content.

## Where it goes

**Nowhere.** All of the above is processed and stored **only on your device**:

- No backend server, no cloud sync, no user account.
- The data is **never transmitted off the device** — not to us, not to any third party.
- No third-party analytics or advertising SDKs receive this data. BBetter shows no ads.
- The only on-device storage is the app's local database (your limits, a daily total per app, and your
  acknowledgement that you accepted this disclosure) and its settings (which calendars you chose to show).

If you use Android's own backup, your phone may include BBetter's local database in the backup it makes to your
Google account, or copy it when you move to a new phone, like the data of your other apps. That backup is yours:
BBetter has no access to it, and you can turn it off in system **Settings → Google → Backup**. Your choice of
calendars is never part of it.

## How to revoke

You are always in control:

- **Stop all usage reading:** open system **Settings → Apps → Special app access → Usage access →
  BBetter** and turn it off. The Blocking tab and the usage charts stop reading
  anything.
- **Remove a limit:** open the **Blocking** tab, tap **Edit** (or the app) and then **Remove rule**; the limit
  for the whole phone has its own switch there. A pause already running ends at its time.
- **Revoke the Accessibility permission entirely:** open system **Settings → Accessibility → BBetter**
  and turn it off. The service stops receiving any foreground signal.
- **Hide a calendar:** open the phone calendars sheet from the Calendar screen and untick it.
- **Stop saving your events to the phone:** turn off **Save my events to the phone too** in the same sheet.
  The events already saved stay in your phone's calendar until you delete them.
- **Disconnect the phone calendar entirely:** open system **Settings → Apps → BBetter → Permissions →
  Calendar** and choose "Don't allow". BBetter stops showing its events; your calendar is not touched.
- **Remove all stored data:** clearing the app's storage (or uninstalling) deletes the local
  database, including your limits and consent record.

## Children

BBetter is a general-audience productivity app and is not directed at children. It collects no
personal data and transmits nothing off the device.

## Changes to this policy

If the substance of what we access or how we use it changes, we bump the version number above. The
in-app disclosure is keyed to that version, so a material change re-shows the disclosure and asks for
your consent again before any data is read under the new terms.

## Contact

Questions: yonkiporki@gmail.com

---

# Appendix A — Play Console: Permissions declaration (Usage Access)

Draft answers for the Play Console **Permissions declaration** for `PACKAGE_USAGE_STATS`
(submission is a manual external step; this is the prepared content).

- **Permission requested:** `android.permission.PACKAGE_USAGE_STATS` (special app access, granted by
  the user in system Settings → Usage access — not a runtime permission).
- **Core feature it enables:** Personal digital-wellbeing statistics — showing the user how much time
  they spend in each app and on the phone, and applying the limits they set (Progress and Blocking).
- **Is it core to the app?** Yes — the usage figures and the limits of the Blocking tab do not
  function without it. The rest of the app (Pomodoro timer, habit streaks, calendar) works without it.
- **User-initiated:** Access is requested only after the user taps "Turn on usage access" and accepts
  a prominent in-app disclosure; the app then deep-links to system Settings where the user grants it.
- **Data handling:** Processed and stored on-device only; never transmitted, shared, or sold.

# Appendix B — Play Console: Data safety form

Draft answers for the **Data safety** section.

- **Does the app collect or share any of the required user data types?**
  - App activity → **App interactions / other app usage**: *Collected* (processed on device),
    **Not shared**.
  - "Installed apps" inventory: read on-device to power the picker; **not** transmitted or shared.
  - Calendar → **Calendar events**: read on-device to show them in the Calendar screen, only with the
    `READ_CALENDAR` permission; **not** transmitted or shared. With `WRITE_CALENDAR` (option off by default)
    the user's own BBetter events are written to the calendar they choose on the device; BBetter itself
    transmits nothing.
- **Is all of the user data encrypted in transit?** Not applicable — no data is transmitted off the
  device.
- **Do you provide a way for users to request that their data is deleted?** Yes — clearing app
  storage or uninstalling deletes all locally stored data; revoking Usage access stops collection.
- **Is data processed ephemerally / on-device?** On-device. No off-device processing.
- **Third-party sharing:** None. No analytics or advertising SDKs receive this data.
- **Data types NOT collected:** location, contacts, messages, photos/videos, files, financial info,
  health, calendar contents transmitted off device, identifiers sent off device — none are
  transmitted; the app has no network transmission of user data.

# Appendix C — Where each artifact lives in the app

| Artifact | Location |
|---|---|
| Prominent disclosure (shown before the Settings deep-link) | `UsageDisclosureDialog` + `dialog_permission_disclosure.xml`; copy in `strings_permissions.xml` (`usage_disclosure_*`) |
| Affirmative consent capture | "Continue in Settings" in `UsageDisclosureDialog` → `ConsentRecord("usage_access", acceptedAt, version)` |
| Consent record storage | Room table `consent_record` (`stats/ConsentRecord.java`) |
| Revoke path | Blocking tab "Remove rule" (one limit) + system Settings → Usage access (full revoke) |
| Permission re-check on return | `BlockingFragment.onResume()` and `ProgressFragment.onResume()` |
| **Accessibility disclosure** (shown before the Accessibility-settings deep-link) | `blocking/AccessibilityDisclosureDialog` + `dialog_permission_disclosure.xml`; copy in `strings_permissions.xml` (`accessibility_disclosure_*`) |
| **Accessibility affirmative consent** | "I agree, open Settings" in `AccessibilityDisclosureDialog` → `ConsentRecord("accessibility_blocking", acceptedAt, version)` |
| **Accessibility service** (foreground-package detection + own overlay) | `blocking/BlockerAccessibilityService` + `res/xml/blocker_accessibility_config.xml` (`isAccessibilityTool="false"`, `canRetrieveWindowContent="false"`, `typeWindowStateChanged` only) |
| **Stop pausing apps (no OS revoke)** | Blocking tab: phone switch and "Remove rule" → `limits/data/LimitRulesRepository` |
| **Accessibility re-check on return** | `BlockingFragment.onResume()` (re-reads `AccessibilityAccess.isEnabled`) |

> **On-device-only is an architectural invariant** (see `docs/progress/07-legal-and-compliance.md` §4).
> Adding any cloud sync, analytics, or remote logging of this data would invalidate this policy, the
> Data-safety answers, and the disclosure — and must not be done without revisiting all three.
