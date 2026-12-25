#!/usr/bin/env python3
"""Generate core/spec safety-tiers.tsv: one safety tier per package in facts.tsv.

Methodology (UAD-ng / ADB TV PRO style, adapted to this app's shipped data).
Every package gets exactly one tier and the id of the first rule that matched,
so the whole table is auditable: change a rule, rerun, diff the table.

Inputs are only the shipped data: facts.tsv (name, description, category) and
profile-meta.json (stockLaunchers, liveTv, setupWraith, neverDisable), plus
the explicit exception lists below. No package is classified by hand outside
those lists.

Tiers, safest to switch off first:
  recommended  موصى به   ads, tracking, preloads, streaming, demo: off is the point
  advanced     متقدم     vendor extras and background services; a feature may go
  expert       خبير      system/voice/casting/updates/accessibility, or a package
                         some shipped profile says neverDisable: know why first
  unsafe       غير آمن   home screen, Live TV/inputs, Settings, setup wizard,
                         remote/keyboard core, or a Denylist core name: locked
                         by default in the planner and the app manager; only an
                         explicit per-package unlock lets a plan switch it off

Rule order (first match wins):
  X1  explicit exception (below) wins over everything
  U1  Denylist core name (core/ops Denylist.exact/prefixes, minus X1)
  U2  a shipped profile's stock launcher, Live TV app or setup wizard
  U3  facts category launcher, or home with a home-screen description
  U4  TV input / tuner / Live TV by package segment or description
  U5  the TV's Settings app by segment (settings/setting/tvsettings) and a
      settings-app description, or a quick-settings / source panel
  U6  remote, pairing, key handling or keyboard core by segment
  U7  facts category system and some profile's neverDisable (needed to boot
      or to use that TV, per the curated profile)
  E1  facts category system, accessibility, updates, voice or casting
  E2  some shipped profile's neverDisable (device-critical there)
  E3  home-category leftovers (factory, cleaner, partner rows for the stock home)
  A1  facts category brand, other, screensaver, games, store or cleaner
  R1  facts category ads, tracking, preloads, streaming or demo

Usage: generate-safety-tiers.py [--check]   (--check: fail if the file is stale)
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SPEC = ROOT / "core/spec/src/main/resources/tv/cleanyour/core/spec"
OUT = SPEC / "safety-tiers.tsv"

# X1: explicit exceptions, each with its reason. These are choice-group rows the
# person may switch off after reading the row (voice/casting ask groups), or
# names that look critical but are not; locking them unsafe would remove a
# choice the profiles deliberately offer. They stay expert, never recommended.
EXCEPTIONS = {
    # Denylist-protected, but the voice ask group is the person's choice (D22-style).
    "com.google.android.katniss": ("expert", "X1-voice-choice"),
    # Chromecast built-in: the casting ask group is the person's choice.
    "com.google.android.apps.mediashell": ("expert", "X1-casting-choice"),
    # TCL art mode: Denylist keeps it available; it is a display mode, not core.
    "com.tcl.exhibit": ("expert", "X1-display-mode"),
    # Settings downloaded from Amazon's servers, not the remote (ProfilesTest).
    "com.amazon.device_remote_config_sync_service": ("advanced", "X1-not-the-remote"),
    # Empty placeholder and settings search: not the Settings app itself.
    "com.amazon.dummy.settings": ("advanced", "X1-placeholder"),
    "com.android.settings.intelligence": ("advanced", "X1-settings-search"),
    # Camera settings, not the TV's Settings.
    "com.sony.dtv.sensingcamera.settings": ("advanced", "X1-accessory-settings"),
    # Name lookalikes: a radio app and an online-channels preload, not TV inputs.
    "com.appgeneration.itunerfree": ("recommended", "X1-radio-app"),
    "ru.sberdevices.starlivetv": ("recommended", "X1-online-channels"),
    # The stock launcher's weather widget, not the home screen itself.
    "com.cvte.tv.weather": ("expert", "X1-home-weather"),
    # A USB media player a profile keeps; expert, not boot-critical.
    "com.tianci.localmedia": ("expert", "X1-media-player"),
}

# U1: core names from core/ops Denylist (exact + prefixes). Kept in step by
# SafetyTiersTest, which asserts every Denylist name present in facts.tsv is
# unsafe or an X1 exception above.
DENYLIST_CORE = {
    "com.android.systemui", "com.android.settings", "com.android.tv.settings",
    "com.android.tvsettings", "com.mediatek.wwtv.tvcenter",
    "com.mediatek.wwtv.setupwizard", "com.android.tv", "com.google.android.tv",
    "com.android.packageinstaller", "com.google.android.packageinstaller",
    "com.android.permissioncontroller", "com.google.android.permissioncontroller",
    "com.android.providers.settings", "com.android.providers.tv",
    "com.android.providers.media", "com.android.providers.media.module",
    "com.google.android.providers.media.module", "com.android.shell",
    "com.android.adbd", "com.android.keychain", "com.android.se",
    "com.android.location.fused", "com.android.bluetooth",
    "com.google.android.tv.btservices", "com.droidlogic.ble", "com.droidlogic",
    "com.droidlogic.tvinput", "com.droidlogic.tv.settings",
    "com.droidlogic.overlay", "com.google.android.gms", "com.google.android.gsf",
    "com.android.vending", "com.android.sdksandbox",
    "com.google.android.sdksandbox", "com.android.adservices.api",
    "com.google.android.adservices.api", "com.ctv.android.tvboot",
    "com.tianci.movieplatform", "com.droidlogic.mboxlauncher",
}
DENYLIST_PREFIXES = (
    "com.android.networkstack", "com.android.wifi.", "com.android.providers.media.",
    "com.android.tv.settings.", "com.google.android.tvsettings",
    "com.mediatek.wwtv.tvcenter.", "com.android.tv.inputsetup",
)

HOME_DESC = re.compile(r"home screen|stock launcher|claims home|setup wizard|first-run", re.I)
INPUT_SEG = re.compile(r"tvinput|hitvinput|tuner|livetv|inputsetup")
INPUT_DESC = re.compile(r"live tv.*(hdmi|tuner|input)|handles tv and hdmi inputs|tuner and hdmi|hdmi and tuner inputs", re.I)
SETTINGS_SEG = {"settings", "setting", "tvsettings"}
SETTINGS_DESC = re.compile(r"settings app|system settings|quick settings|source.*settings panel|settings overlay|picture, sound", re.I)
REMOTE_SEG = re.compile(r"^(bluetooth|btservice|btservices|pairing|autopair|keyhandler|globalkey|virtualkey|fivekey|smartkey|keyintercept|inputkey|ime|keyboard)$|autopair|pairingservice")


def classify(pkg, name, desc, cat, meta_sets):
    launchers, live_tv, wizards, never = meta_sets
    if pkg in EXCEPTIONS:
        return EXCEPTIONS[pkg]
    if pkg in DENYLIST_CORE or pkg.startswith(DENYLIST_PREFIXES):
        return "unsafe", "U1-denylist-core"
    if pkg in launchers:
        return "unsafe", "U2-stock-launcher"
    if pkg in live_tv:
        return "unsafe", "U2-live-tv"
    if pkg in wizards:
        return "unsafe", "U2-setup-wizard"
    if cat == "launcher" or (cat == "home" and HOME_DESC.search(desc)):
        return "unsafe", "U3-home-screen"
    segs = pkg.lower().split(".")
    if any(INPUT_SEG.search(s) for s in segs) or INPUT_DESC.search(desc):
        return "unsafe", "U4-tv-input"
    if (any(s in SETTINGS_SEG for s in segs) and SETTINGS_DESC.search(desc)) or "quicksettings" in segs:
        return "unsafe", "U5-settings"
    if any(REMOTE_SEG.search(s) for s in segs):
        return "unsafe", "U6-remote-core"
    if cat == "system" and pkg in never:
        return "unsafe", "U7-system-never-disable"
    if cat in ("system", "accessibility", "updates", "voice", "casting"):
        return "expert", f"E1-{cat}"
    if pkg in never:
        return "expert", "E2-never-disable"
    if cat == "home":
        return "expert", "E3-home-adjacent"
    if cat in ("brand", "other", "screensaver", "games", "store", "cleaner"):
        return "advanced", f"A1-{cat}"
    if cat in ("ads", "tracking", "preloads", "streaming", "demo"):
        return "recommended", f"R1-{cat}"
    raise SystemExit(f"no rule for {pkg} ({cat})")


def render():
    facts = []
    for line in (SPEC / "facts.tsv").read_text(encoding="utf-8").splitlines():
        if not line or line.startswith("#"):
            continue
        pkg, name, desc, cat = line.split("\t")
        facts.append((pkg, name, desc, cat))
    meta = json.loads((SPEC / "profile-meta.json").read_text(encoding="utf-8"))
    launchers, live_tv, wizards, never = set(), set(), set(), set()
    for p in meta["profiles"].values():
        launchers.update(p.get("stockLaunchers", []))
        if p.get("liveTv"):
            live_tv.add(p["liveTv"])
        if p.get("setupWraith"):
            wizards.add(p["setupWraith"])
        never.update(p.get("neverDisable", []))
    rows = []
    for pkg, name, desc, cat in facts:
        tier, rule = classify(pkg, name, desc, cat, (launchers, live_tv, wizards, never))
        rows.append(f"{pkg}\t{tier}\t{rule}")
    # A shipped profile's stock launcher / Live TV / setup wizard is a shipped
    # package too, even when facts.tsv has no description row for it: it is unsafe
    # by U2 alone, so the table carries it without inventing a description.
    known = {pkg for pkg, *_ in facts}
    for pkg in sorted((launchers | live_tv | wizards) - known):
        rule = "U2-stock-launcher" if pkg in launchers else "U2-live-tv" if pkg in live_tv else "U2-setup-wizard"
        rows.append(f"{pkg}\tunsafe\t{rule}")
    header = [
        "# package\ttier\trule",
        "# Safety tier per package (recommended/advanced/expert/unsafe), generated by",
        "# scripts/generate-safety-tiers.py from facts.tsv and profile-meta.json.",
        "# Do not edit by hand: change a rule or an explicit exception there and rerun.",
        "# Every shipped profile package needs a row here (ProfilesTest).",
    ]
    return "\n".join(header + rows) + "\n", rows


def main():
    text, rows = render()
    if "--check" in sys.argv:
        if not OUT.exists() or OUT.read_text(encoding="utf-8") != text:
            print("safety-tiers.tsv is stale; run scripts/generate-safety-tiers.py")
            return 1
        print(f"safety-tiers.tsv up to date ({len(rows)} packages)")
        return 0
    OUT.write_text(text, encoding="utf-8")
    from collections import Counter
    print(len(rows), Counter(r.split("\t")[1] for r in rows))
    return 0


if __name__ == "__main__":
    sys.exit(main())
