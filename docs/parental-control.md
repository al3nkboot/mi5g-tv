# Parental control (RFC-PARENTAL-1)

A layer beside the kids profile, which it does not change. Off by default; while off, Home
behaves exactly as before.

## What it does

- Chosen apps ask for the parent PIN before they open — from Home, the dock, All apps, the app
  library, Continue watching, Live TV / VPN shortcuts, and remote-button app keys (a remote
  button cannot ask, so a locked app simply stays shut there). Optionally **every** app asks
  ("Lock every app"). Inputs (HDMI etc.) are not gated.
- **Allowed times**: inside a window, locked apps open freely; outside, the PIN opens them.
  A window is `days:start-end`, days being digits `1` (Monday) to `7` (Sunday) or `*` for every
  day, times `HH:MM` — for example `12345:16:00-18:30` or `*:20:00-07:00`. An end before the
  start crosses midnight and belongs to the day it starts on (Friday `20:00-07:00` still allows
  Saturday 06:00). Up to 14 windows.
- A correct PIN keeps locked apps open for a 30-minute session. Five wrong tries lock the PIN
  for a minute.
- While it is on, Mi5G settings and the parental screen itself ask for the PIN, so it cannot be
  switched off without it. "Prepare to uninstall" (Advanced) turns it off with the kids profile.

## The PIN

One household PIN, shared with the kids profile: set or changed on the TV, kept only as a
salted SHA-256 in the launcher's private preferences (`KidsProfile`). It is **never** in
`config.json` and never sent by the phone. Nothing takes effect until a PIN exists on the TV,
so a config push alone can never lock anyone out. Like the kids profile this is a simple lock
for Home, not device security: the TV's own Settings, remote keys and inputs stay as they are.

## config.json keys (phone → TV)

| Key | Type | Meaning |
|---|---|---|
| `parental_enabled` | boolean | on/off |
| `parental_locked_apps` | string list | package names that ask for the PIN |
| `parental_schedule` | string list | allowed-time windows, grammar above |
| `parental_lock_launcher` | boolean | every app asks, not only the locked ones |

The launcher imports a pushed set of these keys once per distinct set of values
(`ParentalControl.applyConfig`): a phone push takes effect, edits made on the TV afterwards
stand until the phone sends new values, and a theme without the keys changes nothing. Only the
keys present are imported; badly typed keys read as absent and unreadable windows are skipped,
as with every other key. The phone codec models all four keys
(`LauncherConfigDoc.parental*`, RFC-PARENTAL-1 in `LauncherConfig.kt`) with decode warnings
and encode-time window validation, held to `Config.java` by the differential test.

## Phone UI

Home screen → Parental control on the phone: on/off, "Lock every app", the locked apps picked
from the TV's apps, and the allowed times as day chips and quarter-hour sliders (no typed
numbers), with a note that the PIN is set on the TV. Saving pushes the four keys with the dock
and look as one `config.json`; the choice is kept per TV (`HomeChoice.parental` in
`tvs/<id>/home.txt`, no PIN anywhere in it), so later dock/theme pushes carry the same set and
the TV's once-per-set import keeps edits made on the TV itself standing. While the phone has
never set a choice, pushes carry no parental keys and the TV's settings are untouched; the
sheet then shows whatever parental keys the config last read from the TV carries. The settings
export carries the parental keys in its nested config, and a secret-named key
(`parental_pin`, `kids_password`, ...) read from a TV is dropped before a push or an export,
so a PIN value is never propagated by the phone.

## Not done yet

- Rebuilding and re-signing the launcher pack (and its versionCode bump) is the maintainer's
  release step, as with any launcher source change.
