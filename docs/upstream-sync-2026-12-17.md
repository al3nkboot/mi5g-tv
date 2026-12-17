# Upstream sync 2026-12-17

Semi-automated sync from CleanYourTV upstream commit `2dddc26` by
`scripts/sync-upstream.py` (rerun: `scripts/sync-upstream.py --fetch` for the report,
add `--apply` to write). Upstream files were read as text only; nothing upstream was executed.

## Counts

- Device folders: 542 to 552
- Shipped profiles: 326 to 335
- New launcher languages: 15
- New facts.tsv rows: 9

## Shipped, every group opt-in

- `challenger-qled-50kg190`
- `haier-oled-tv-ae`
- `haier-s4-50`
- `rocktek-g2-next`
- `sber-salute-tv-t5d`
- `t-mobile-hy44g`
- `tanix-tx6s`
- `tcl-t6d`
- `wanbo-vali-1-pro`

Each new profile asks before switching anything off (no default-disable group), and any
protected package its list names (Denylist, Arabic streaming, accessibility, remote, pairing,
TV input, stock launcher, Live TV) is in its neverDisable list, so no plan can switch it off.
Sets whose firmware keeps the stock home (redirect instead of handover) carry
STOCK_LAUNCHER_KEEP_ENABLED and keep setupwraith enabled.

## Parked, not shipped

- `kivi-65u710kb`: parked 2026-12-17: same model string, device bangbae, brand, SDK and fingerprint build as the shipped kivi-43u740nb, so no key tells them apart; its list also switches off TalkBack and the MediaTek setup wizard the 43-inch list keeps for its remote

Parked folders are copied in and listed in `core/spec/upstream-feedback/unconverted.txt`
with the reason, so the build fails if a future folder arrives without a decision.

## Excluded on purpose

- 80 existing folders changed upstream; none was overwritten.
  14 of them changed package lines, and of the shipped profiles
  these need a person to read the diff before any update: `amazon-fire-tv-stick-4k-2023`, `challenger-32t22bt`, `epson-ls800`, `google-tv-streamer-4k-kirkwood`, `prismplus-q65-ultra-r10g`, `skyworth-65a3f`, `xgimi-mogo-2`. Some upstream edits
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

- `values-ast`: 97 string lines kept, 22 keys dropped
- `values-b+es+419`: 100 string lines kept, 50 keys dropped
- `values-da`: 73 string lines kept, 28 keys dropped
- `values-el`: 99 string lines kept, 50 keys dropped
- `values-hu`: 100 string lines kept, 39 keys dropped
- `values-ja`: 95 string lines kept, 51 keys dropped
- `values-ko`: 95 string lines kept, 50 keys dropped
- `values-nb`: 99 string lines kept, 15 keys dropped
- `values-nl`: 99 string lines kept, 15 keys dropped
- `values-pt-rPT`: 3 string lines kept, 7 keys dropped
- `values-sk`: 95 string lines kept, 36 keys dropped
- `values-sl`: 96 string lines kept, 52 keys dropped
- `values-sv`: 99 string lines kept, 26 keys dropped
- `values-uk`: 96 string lines kept, 51 keys dropped
- `values-uz`: 99 string lines kept, 15 keys dropped

## Maintainer next steps

- The launcher source changed (new languages), so the bundled launcher pack needs a rebuild,
  a versionCode raise and re-signing on the maintainer side before release. No APK was built
  or signed in this sync.
- Real-TV testing of the new profiles, especially the stock-home-keep sets, before any group
  stops being opt-in.
