# Settings export / import file

One shareable file for a TV's launcher settings and plan choices, exported and imported from
**Restore point → Export/Import settings and plan**. Maintainer: @midroid5G.

## Format (version 1)

A single UTF-8 JSON object, at most 256 KB, named
`mi5g-tv-settings-<model>-<yyyymmdd>.mi5g-settings.json`:

```json
{
  "magic": "mi5g-tv-settings",
  "version": 1,
  "kept": ["com.example.keep"],
  "extraOff": ["com.example.ads"],
  "dock": ["com.example.keep"],
  "themeId": "midnight",
  "cards": true,
  "level": "CUSTOM",
  "curtain": false,
  "launcherConfig": { "dock_apps": ["com.example.keep"], "columns": 5 }
}
```

- `magic` / `version` identify the file. A file without this magic is foreign; a `version`
  newer than the app reads is refused with an "update the app" message. Both, and any malformed
  file (bad package names, wrong types, unknown keys, a package both kept and switched off, a
  `launcherConfig` the launcher would partly ignore), are rejected whole: nothing changes.
- `kept` / `extraOff` are the plan choices (the wizard's group choices plus the net switch-offs
  this app made). `dock`, `themeId`, `cards`, `level` and `curtain` are the stored choices.
- `launcherConfig` is the launcher's own `config.json` (canonical form, see
  `LauncherConfigCodec`), nested as an object, or `null`. No wallpaper picture is carried.
- The file holds no TV identity, serial, address or network detail.

## Import safety

Importing only opens a review sheet: what would be switched off, what is skipped (protected,
the home screen, Arabic-streaming, or not installed on this TV), what is kept, the dock/theme,
and whether launcher settings are included. Nothing is applied until the person confirms.

On confirm, the existing guarded plans run: `PlanRequest.SwitchOff` for the reviewed
switch-offs and `PlanRequest.ApplyTheme` for the launcher config. The planner refuses
protected/launcher/Arabic-streaming packages and the engine re-checks with live facts before
each switch-off, so a hand-edited file cannot switch those off. Kept packages are only
recorded, never switched back on automatically. Stored choices on the phone are saved only
after the TV plans succeed.
