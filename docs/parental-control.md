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

## Not done yet

- **Phone UI**: the codec carries the keys and a theme/doc can set them, but the phone app has
  no parental screen yet and does not persist a per-TV parental choice (`HomeScreenMachine` /
  `HomeChoice` / `Look.encode` untouched, to keep this change small). A future screen needs:
  on/off, locked-app picker from the TV's apps, window editor, and a note that the PIN is set
  on the TV. Until then, parental control is set up on the TV (Mi5G settings → Parental
  control) or by pushing a config with the keys above.
- Rebuilding and re-signing the launcher pack (and its versionCode bump) is the maintainer's
  release step, as with any launcher source change.
