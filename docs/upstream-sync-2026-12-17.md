# Upstream sync 2026-12-17

Semi-automated sync from CleanYourTV upstream commit `d91ee8b` by
`scripts/sync-upstream.py` (rerun: `scripts/sync-upstream.py --fetch` for the report,
add `--apply` to write). Upstream files were read as text only; nothing upstream was executed.

## Counts

- Device folders: 562 to 562
- Shipped profiles: 346 to 346
- New launcher languages: 0
- New facts.tsv rows: 0

## Shipped, every group opt-in

- none

Each new profile asks before switching anything off (no default-disable group), and any
protected package its list names (Denylist, Arabic streaming, accessibility, remote, pairing,
TV input, stock launcher, Live TV) is in its neverDisable list, so no plan can switch it off.
Sets whose firmware keeps the stock home (redirect instead of handover) carry
STOCK_LAUNCHER_KEEP_ENABLED and keep setupwraith enabled.

## Parked, not shipped

- none

Parked folders are copied in and listed in `core/spec/upstream-feedback/unconverted.txt`
with the reason, so the build fails if a future folder arrives without a decision.

## Excluded on purpose

- 88 existing folders changed upstream; none was overwritten.
  16 of them changed package lines, and of the shipped profiles
  these need a person to read the diff before any update: `amazon-fire-tv-stick-4k-2023`, `challenger-32t22bt`, `epson-ls800`, `google-tv-streamer-4k-kirkwood`, `prismplus-q65-ultra-r10g`, `skyworth-65a3f`, `sony-bravia-bf1`, `xgimi-mogo-2`. Some upstream edits
  add protected packages (the Assistant, TalkBack), so existing curated lists never sync
  automatically. The rest are header or comment edits only.
- Existing launcher languages were not touched, Arabic and English included. Upstream
  translations for them carry keys and wording for a newer launcher than the one we ship.
- The pinned upstreamCommit in profile-meta.json stays as it was: this sync adds new folders
  and languages only, it is not the whole vendored tree.

## Launcher languages added

Filtered to the string keys this launcher already ships; keys we do not ship and any string
whose format specifiers differ from the base were dropped, so a new language can never crash
on a missing argument. Missing keys fall back to English.

- none

## Maintainer next steps

- The launcher source changed (new languages), so the bundled launcher pack needs a rebuild,
  a versionCode raise and re-signing on the maintainer side before release. No APK was built
  or signed in this sync.
- Real-TV testing of the new profiles, especially the stock-home-keep sets, before any group
  stops being opt-in.
