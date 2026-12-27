#!/usr/bin/env python3
"""Semi-automated CleanYourTV upstream sync (device lists + launcher languages).

One documented step, no silent hand copying:

  scripts/sync-upstream.py --fetch            # shallow-clone upstream, print the report
  scripts/sync-upstream.py --fetch --apply    # same, then write the changes
  scripts/sync-upstream.py --upstream DIR --upstream-commit SHA [--apply]

What it does, and the safety gates it enforces before writing anything:
  * New upstream examples/<folder>/debloat.txt folders are copied in. A folder ships as a
    profile only when CURATION below names its match keys (model/device/brand/SDK), platform,
    stock launcher and Live TV app, read from its header by a person. Every group of a new
    profile is opt-in (ask), so Simple switches nothing off on a TV nobody here field-tested.
  * A new folder with no CURATION entry, or one in PARKED, goes to unconverted.txt with the
    reason, so the build stays green and the folder can never slip in silently (D2).
  * Protected packages (core/ops Denylist exact names, prefixes and Arabic streaming apps,
    plus accessibility/remote/pairing/TV-input name rules, the stock launcher, Live TV and
    setupwraith when the list keeps it) that a new list names are put in the profile's
    neverDisable list, so no plan can switch them off even if the person asks.
  * A new profile whose match keys collide with a shipped profile (same brand and a shared
    model or device at an overlapping SDK) is refused; park it with the reason instead.
  * Every package a new profile lists must have a facts.tsv row; FACTS below supplies the
    new ones, anything else missing fails the run before writing.
  * Existing folders whose upstream debloat.txt changed are reported, never overwritten:
    curated profiles change only after a person reads the diff (some upstream edits add
    protected packages such as the Assistant or TalkBack).
  * New launcher values-* languages are added filtered to the string keys our launcher
    already has, dropping keys we do not ship and any whose format specifiers differ from
    the base string. Existing languages (Arabic and English included) are never touched.
  * The pinned upstreamCommit in profile-meta.json does not move: this is a partial sync
    of new folders and languages, not the whole vendored tree.

Upstream files are read as text only; nothing from the upstream tree is executed.
Stdlib only. Exit 0 clean, 1 gate failure, 2 usage error.
"""
import argparse
import json
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
EXAMPLES = os.path.join(ROOT, "third_party/cleanyourtv/examples")
RES = os.path.join(ROOT, "third_party/cleanyourtv/launcher/app/src/main/res")
META = os.path.join(ROOT, "core/spec/src/main/resources/tv/cleanyour/core/spec/profile-meta.json")
FACTS_TSV = os.path.join(ROOT, "core/spec/src/main/resources/tv/cleanyour/core/spec/facts.tsv")
UNCONVERTED = os.path.join(ROOT, "core/spec/upstream-feedback/unconverted.txt")
DENYLIST = os.path.join(ROOT, "core/ops/src/main/kotlin/tv/cleanyour/core/ops/Denylist.kt")
UPSTREAM_URL = "https://github.com/Gathin23/cleanyourtv.git"

# Match keys and keep lists for new folders, read from each debloat.txt header by a person
# (2026-12-17 sync). Add an entry here to ship a future folder; without one it is parked.
CURATION = {
    "caixun-apollo-premium-4k": dict(
        models=["Apollo Premium4K TV"], devices=["marina"], brand="Caixun", sdk=30,
        platform="GOOGLE_TV", stock=["com.google.android.apps.tv.launcherx"],
        live="com.mediatek.wwtv.tvcenter", quirks=[],
        keep=["com.google.android.apps.tv.launcherx", "com.mediatek.wwtv.tvcenter"]),
    "continental-edison-celed43sauhd24b3": dict(
        models=["CELED43SAUHD24B3"], devices=["finch"], brand="Continental Edison", sdk=30,
        platform="ANDROID_TV", stock=["com.google.android.tvlauncher"],
        live="com.mediatek.wwtv.tvcenter", quirks=[],
        keep=["com.google.android.tvlauncher", "com.mediatek.wwtv.tvcenter", "com.vestel.vestelreporter"]),
    "hisense-hismart-4k-atv4-xinhaoshan": dict(
        models=["HiSmart 4K ATV4"], devices=["xinhaoshan"], brand="Hisense", sdk=28,
        platform="ANDROID_TV", stock=["com.google.android.tvlauncher"],
        live="com.mediatek.wwtv.tvcenter", quirks=[],
        keep=["com.google.android.tvlauncher", "com.mediatek.wwtv.tvcenter"]),
    "homatics-dongle-r-4k": dict(
        models=[], devices=["YQB"], brand="Homatics", sdk=34,
        platform="ANDROID_TV", stock=["com.google.android.tvlauncher"],
        live=None, quirks=[],
        keep=["com.google.android.tvlauncher"]),
    "philips-32e1s5900": dict(
        models=["V560V2_CPDP1_0_5900"], devices=["EBONY_V560"], brand="Philips", sdk=28,
        platform="ANDROID_TV", stock=["com.bestv.ott"],
        live=None, quirks=[],
        keep=["com.bestv.ott"]),
    "philips-4k-a1-funai": dict(
        models=["Philips 4K A1"], devices=["queenstown"], brand="Philips", sdk=30,
        platform="ANDROID_TV", stock=["com.google.android.apps.tv.launcherx"],
        live="com.mediatek.wwtv.tvcenter", quirks=["STOCK_LAUNCHER_KEEP_ENABLED"],
        keep=["com.google.android.apps.tv.launcherx", "com.google.android.tungsten.setupwraith"]),
    "realme-rmv2001": dict(
        models=["RMV2001"], devices=["gangbyeon"], brand="Realme", sdk=30,
        platform="ANDROID_TV", stock=["com.google.android.tvlauncher"],
        live="com.mediatek.wwtv.tvcenter", quirks=[],
        keep=["com.google.android.tvlauncher", "com.mediatek.wwtv.tvcenter", "com.mediatek.tvinput"]),
    "sharp-4t-m60q6ca": dict(
        models=["LCD_xxSUFOCB7CA"], devices=["CVTM648"], brand="SHARP", sdk=23,
        platform="ANDROID_TV", stock=["com.sharp.launcher3"],
        live="com.mstar.tvsetting", quirks=[],
        keep=["com.sharp.launcher3", "com.mstar.tvsetting", "com.sharp.fxc.shortcut"]),
    "snowa-55ssd-r2vm3": dict(
        models=[], devices=["m7332_eu"], brand="Snowa", sdk=30,
        platform="ANDROID_TV", stock=["ir.huma.android.launcher"],
        live="com.seraphic.hbbtv.mtk", quirks=[],
        keep=["ir.huma.android.launcher", "com.seraphic.hbbtv.mtk"]),
    "tcl-40s330": dict(
        models=["BeyondTV5"], devices=[], brand="TCL", sdk=28,
        platform="ANDROID_TV", stock=["com.google.android.tvlauncher"],
        live=None, quirks=[],
        keep=["com.google.android.tvlauncher"]),
    "challenger-qled-50kg190": dict(
        models=["4K SMART TV"], devices=["elliniko"], brand="Challenger", sdk=34,
        platform="GOOGLE_TV", stock=["com.google.android.apps.tv.launcherx"],
        live="com.mediatek.tv.oneworld.tvcenter", quirks=[],
        keep=["com.mediatek.tv.oneworld.tvcenter", "com.mediatek.tv.agent",
              "com.google.android.apps.mediashell", "com.google.android.katniss"]),
    "haier-oled-tv-ae": dict(
        models=["Haier OLED TV AE"], devices=["irvine"], brand="Haier", sdk=34,
        platform="GOOGLE_TV", stock=["com.google.android.apps.tv.launcherx"],
        live="com.mediatek.wwtv.tvcenter", quirks=["REENABLED_AT_BOOT"],
        keep=["com.mediatek.wwtv.tvcenter", "com.mediatek.tvinput", "com.mediatek.tv.service",
              "com.haier.apps", "com.mediatek.autopair", "com.google.android.tv.remote.service"]),
    "haier-s4-50": dict(
        models=["Haier Android TV FF Pro"], devices=["daan"], brand="Haier", sdk=34,
        platform="ANDROID_TV", stock=["com.google.android.tvlauncher"],
        live="com.mediatek.wwtv.tvcenter", quirks=[],
        keep=["com.mediatek.wwtv.tvcenter", "com.mediatek.tvinput", "com.mediatek.tv.service",
              "com.cltv.fast", "com.google.android.tungsten.setupwraith"]),
    "rocktek-g2-next": dict(
        models=["RT-G2 Next"], devices=[], brand="RockTek", sdk=34,
        platform="GOOGLE_TV", stock=["com.google.android.apps.tv.launcherx"], live=None,
        quirks=["STOCK_LAUNCHER_KEEP_ENABLED"],
        keep=["com.google.android.apps.tv.launcherx", "com.google.android.tungsten.setupwraith",
              "com.nes.blerc", "com.nes.tvglobalkeyhandler", "com.google.android.tv.remote.service"]),
    "sber-salute-tv-t5d": dict(
        models=["SaluteTV"], devices=[], brand="Sber", sdk=33,
        platform="ANDROID_TV", stock=[], live="ru.sberdevices.tvinputs",
        quirks=["STOCK_LAUNCHER_KEEP_ENABLED"],
        keep=["ru.sberdevices.starlauncher", "ru.sberdevices.tvinputs", "ru.sberdevices.starmarket",
              "ru.sberdevices.settings", "com.sberbank.settings", "ru.sberdevices.app.starkeyboard"]),
    "t-mobile-hy44g": dict(
        models=[], devices=["HY44G"], brand="T-Mobile", sdk=31,
        platform="ANDROID_TV", stock=["com.google.android.tvlauncher"],
        live="com.google.android.tv.dtvinput", quirks=[],
        keep=["com.google.android.tv.dtvinput", "com.google.android.tv.dtvprovider.service",
              "com.sdt.dt.cbs.dtvsetup", "com.google.android.tungsten.setupwraith",
              "com.google.android.apps.mediashell", "com.google.android.tv.remote.service",
              "com.droidlogic.otaupgrade"]),
    # The ROM reports ro.product.brand=Amlogic, so the brand key is Amlogic, not Tanix.
    # Its stock launcher is not in KnownLaunchers, so that group is category home (KEEP)
    # and the package is in neverDisable: recognition and opt-in only, Home untouched.
    "tanix-tx6s": dict(
        models=["TX6s"], devices=[], brand="Amlogic", sdk=29,
        platform="ANDROID_TV", stock=[], live=None,
        quirks=["STOCK_LAUNCHER_KEEP_ENABLED"], keep=["com.oranth.tvlauncher"],
        group_categories={"Stock launcher: com.oranth.tvlauncher (H616_Alice), disabled only after the replacement was Home.": "home"}),
    "tcl-t6d": dict(
        models=[], devices=["G14"], brand="TCL", sdk=34,
        platform="GOOGLE_TV", stock=["com.google.android.apps.tv.launcherx"],
        live="com.tcl.tv", quirks=["STOCK_LAUNCHER_KEEP_ENABLED"],
        keep=["com.google.android.apps.tv.launcherx", "com.google.android.tungsten.setupwraith",
              "com.tcl.tv", "com.tcl.tvinput", "com.tcl.channelplus"]),
    "wanbo-vali-1-pro": dict(
        models=["Vali1 Pro"], devices=["coorg"], brand="Wanbo", sdk=34,
        platform="GOOGLE_TV", stock=["com.google.android.apps.tv.launcherx"], live=None,
        quirks=["STOCK_LAUNCHER_KEEP_ENABLED", "WIRELESS_DEBUG_PAIRING_REQUIRED"],
        keep=["com.google.android.apps.tv.launcherx", "com.google.android.tungsten.setupwraith",
              "com.mediatek.tv.retaildemo", "com.mediatek.tis", "com.mediatek.tv.agent",
              "com.sdmc.service", "com.sdmc.btservice", "com.sdmc.remotecontrolservice",
              "com.mediatek.tv.systemupdater"]),
}

# New folders deliberately not shipped, with the reason written to unconverted.txt.
PARKED = {
    "kivi-65u710kb": "parked 2026-12-17: same model string, device bangbae, brand, SDK and "
                     "fingerprint build as the shipped kivi-43u740nb, so no key tells them apart; "
                     "its list also switches off TalkBack and the MediaTek setup wizard the "
                     "43-inch list keeps for its remote",
}

# facts.tsv rows for packages the new profiles list that have no row yet:
# package -> (friendly name at most 32 chars, description at most 70, category)
FACTS = {
    "android.autoinstalls.config.dt.cz.sk.hy44g": ("T-Mobile partner installs", "Installs partner apps without asking", "ads"),
    "by.game.binumbers": ("Binu Numbers Game", "Preloaded number-puzzle game", "games"),
    "com.android.exchange": ("Exchange Services", "Legacy corporate email sync", "system"),
    "com.android.noisefield": ("Noise Field", "Old Android live wallpaper", "preloads"),
    "com.android.phasebeam": ("Phase Beam", "Old Android live wallpaper", "preloads"),
    "com.android.provision": ("Provision", "Holds HOME priority on this Snowa build; disable so a new launcher can take over", "system"),
    "com.android.wallpaper": ("Wallpaper Picker", "Wallpaper picker and holospiral wallpaper", "preloads"),
    "com.android.wallpaper.holospiral": ("Holo Spiral Wallpaper", "Old Android live wallpaper", "preloads"),
    "com.bestv.ott": ("BestV Home", "Stock home screen of this China Philips set", "home"),
    "com.bydeluxe.d3.android.program.starz": ("Starz", "Streaming service preinstalled on the Telly bundle", "streaming"),
    "com.funshion.publicity": ("Funshion Publicity", "HuanSee promotional content pusher", "ads"),
    "com.hisense.tv.speedup": ("SystemSpeedup", "Hisense cleaner service", "cleaner"),
    "com.seraphic.hbbtv.mtk": ("HbbTV MTK", "Hybrid broadcast TV middleware", "preloads"),
    "com.sharp.app.userguide": ("SHARP User Guide", "On-screen user guide", "preloads"),
    "com.sharp.fxc.adservice": ("FXC Ad Service", "Sharp ad delivery", "ads"),
    "com.sharp.fxc.fxcscreensaver": ("FXC Screensaver", "Vendor screensaver", "preloads"),
    "com.sharp.fxc.fxctopactivity": ("FXC Top Activity", "Top-of-screen popup push", "ads"),
    "com.sharp.fxc.recordcollect": ("FXC Record Collect", "Usage reporting", "tracking"),
    "com.tpv.collectmac": ("TPV Collect MAC", "TPV MAC/report service with boot receiver and report service", "tracking"),
    "com.tpv.xmic.ota": ("TPV XMic OTA", "TPV board OTA updater with install and secure-settings permissions", "system"),
    "fusion.android.tv.overlay.demo": ("Retail Demo Overlay", "Retail demo overlay", "demo"),
    "ir.huma.android.launcher": ("Huma Launcher", "Stock home screen of this Snowa set", "home"),
    "ir.huma.humaplay": ("Huma Play", "Huma media/store player", "preloads"),
    "ir.huma.humastore": ("Huma Store", "Huma app store", "store"),
    "ir.huma.ssd.r2vm3.setup": ("Snowa SSD Setup", "Snowa R2VM3 setup helper", "preloads"),
    "ir.huma.taskmanager": ("Huma Task Manager", "Huma task cleaner", "cleaner"),
    "ir.huma.voiceassistant": ("Huma Voice Assistant", "Huma voice assistant", "voice"),
    "tv.fun.master": ("BestV Master", "BestV master service", "system"),
    "tv.fun.ottsecurity": ("BestV OTT Security", "BestV security module with overlay and boot permissions", "system"),
    "tv.fun.tvupgrade": ("BestV Upgrader", "Can reinstall the BestV home", "system"),
    "com.android.statementservice": ("Statement Service", "Android app links verification service", "system"),
    "com.google.android.apps.pixelmigrate": ("Pixel Migrate", "Phone to TV migration helper", "preloads"),
    "com.google.android.apps.restore": ("Restore", "Restores apps and data from a phone", "preloads"),
    "com.google.android.carriersetup": ("Carrier Setup", "Mobile carrier setup helper", "system"),
    "com.google.android.configupdater": ("Config Updater", "Google configuration updater", "system"),
    "com.haier.gamingbar": ("Haier Gaming Bar", "Haier gaming overlay bar", "brand"),
    "com.oranth.tvlauncher": ("Alice Launcher", "Stock home screen of this box", "home"),
    "ru.haier.evo": ("Haier Evo", "Haier content and advertising service", "ads"),
}

PKG_LINE = re.compile(r"^\s*([A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+)+)\s*(?:#\s?(.*))?$")
GUARDED_WORDS = re.compile(
    r"talkback|accessib|marvin|remote|pairing|autopair|btservice|bluetooth|tvinput|"
    r"(^|_)rcu(_|$)|keyhandler|globalkey|virtualkey|fivekey|smartkey|keyintercept|inputkey")
KNOWN_LAUNCHERS = {"com.google.android.tvlauncher", "com.google.android.leanbacklauncher",
                   "com.google.android.apps.tv.launcherx", "com.amazon.tv.launcher",
                   "com.cvte.tv.launcher.mars"}
SETUPWRAITH = "com.google.android.tungsten.setupwraith"


def scan(text):
    """Port of DebloatTxt.scan: groups of package lines, title from the comment block above."""
    groups, block, in_pkg, seen = [], [], False, False
    for raw in text.split("\n"):
        line = raw.rstrip("\r")
        if not line.strip():
            block, in_pkg = [], False
            continue
        if line.lstrip().startswith("#"):
            if in_pkg and line[0] in " \t":
                continue
            if in_pkg:
                in_pkg, block = False, []
            block.append(line)
            continue
        m = PKG_LINE.match(line)
        if not m:
            raise ValueError(f"neither a package nor a comment: {line!r}")
        if not in_pkg:
            title = ""
            for b in block:
                t = b.strip().lstrip("#").strip().strip("-=* ").strip()
                if t:
                    title = t
                    break
            groups.append((title, []))
            block, in_pkg, seen = [], True, True
        groups[-1][1].append(m.group(1))
    if not seen:
        raise ValueError("no package lines")
    return groups


def guess_category(title):
    """Port of ProfileCategory.guess (category only; new profiles force ask)."""
    t = title.lower()
    rules = [
        (["stock home", "stock launcher", "stock google tv launcher", "stock android tv launcher",
          "home-screen claimants", "setup wizard", "only after", "custom launcher"], "home"),
        (["firmware update", "ota", "software update", "updater"], "updates"),
        (["telemetry", "analytics", "tracking", "metrics", "acr", "content recognition", "feedback"], "tracking"),
        (["advert", " ads", "ads,", "ads ", "sponsored", "promo", "recommendation", "content rows",
          "patchwall", "auto-install", "fast channels"], "ads"),
        (["demo", "store mode", "retail", "hotel", "shop"], "demo"),
        (["streaming"], "streaming"),
        (["voice", "assistant", "alexa"], "voice"),
        (["cast", "mirroring", "miracast", "airplay"], "casting"),
        (["screensaver", "ambient"], "screensaver"),
        (["preload", "apps", "games"], "preloads"),
        (["background", "services", "extras", "vendor", "nagware"], "brand"),
    ]
    for words, cat in rules:
        if any(w in t for w in words) or (cat == "ads" and t.startswith("ads")):
            return cat
    return "other"


def protected_names():
    """Denylist exact names, Arabic streaming apps and prefixes, read from the Kotlin source."""
    text = open(DENYLIST).read()
    names = set(re.findall(r'"([a-z][a-z0-9_.]+)"\s+to\s', text))
    prefixes = [n for n in names if n.endswith(".")]
    return names - set(prefixes), prefixes


def is_protected(pkg, exact, prefixes):
    if pkg in exact or any(pkg.startswith(p) for p in prefixes):
        return True
    if pkg == "com.amazon.device_remote_config_sync_service":
        return False
    return any(GUARDED_WORDS.search(seg.lower()) for seg in pkg.split(".")[1:])


def folders(path):
    return {d for d in os.listdir(path) if os.path.isfile(os.path.join(path, d, "debloat.txt"))}


def packages_of(path):
    return [p for _, ps in scan(open(path).read()) for p in ps]


def string_keys(path):
    root = ET.parse(path).getroot()
    return {e.get("name"): "".join(e.itertext()) for e in root if e.tag in ("string", "plurals")}


def format_specs(s):
    return sorted(re.findall(r"%(?:\d+\$)?[dsf]", s))


def filter_language(src_dir, base):
    """Keep only string/plurals lines whose key our launcher has and whose format matches."""
    lines = open(os.path.join(src_dir, "strings.xml")).read().splitlines()
    kept, dropped, i = [], [], 0
    while i < len(lines):
        line = lines[i]
        m = re.search(r'<(string|plurals) name="([^"]+)"', line)
        if not m:
            if "<!--" not in line and line.strip() not in ("", "</resources>") and not line.startswith("<?xml") and "<resources>" not in line:
                dropped.append(line.strip()[:60])
            i += 1
            continue
        block = [line]
        if m.group(1) == "plurals":
            while "</plurals>" not in lines[i]:
                i += 1
                block.append(lines[i])
        key = m.group(2)
        text = "".join(block)
        if key in base and format_specs(text) == format_specs(base[key]):
            kept.extend(block)
        else:
            dropped.append(key)
        i += 1
    return kept, dropped


def main():
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--upstream", help="path to an upstream checkout (read as text only)")
    ap.add_argument("--fetch", action="store_true", help="shallow-clone upstream to /tmp first")
    ap.add_argument("--upstream-commit", default="unknown", help="upstream commit being synced")
    ap.add_argument("--date", default="2026-12-17", help="sync date for notes and the docs file")
    ap.add_argument("--apply", action="store_true", help="write changes (default: report only)")
    args = ap.parse_args()

    upstream = args.upstream
    commit = args.upstream_commit
    if args.fetch:
        upstream = "/tmp/cleanyourtv-upstream-sync"
        if not os.path.isdir(os.path.join(upstream, "examples")):
            subprocess.run(["git", "clone", "--depth", "1", UPSTREAM_URL, upstream], check=True)
        commit = subprocess.run(["git", "-C", upstream, "rev-parse", "--short", "HEAD"],
                                capture_output=True, text=True, check=True).stdout.strip()
    if not upstream or not os.path.isdir(os.path.join(upstream, "examples")):
        ap.error("give --upstream DIR or --fetch")

    meta = json.load(open(META))
    profiles = meta["profiles"]
    facts = {l.split("\t")[0] for l in open(FACTS_TSV) if l.strip() and not l.startswith("#")}
    exact, prefixes = protected_names()
    local_folders, up_folders = folders(EXAMPLES), folders(os.path.join(upstream, "examples"))
    new_folders = sorted(up_folders - local_folders)
    changed = []
    for f in sorted(local_folders & up_folders):
        a = open(os.path.join(EXAMPLES, f, "debloat.txt"), "rb").read()
        b = open(os.path.join(upstream, "examples", f, "debloat.txt"), "rb").read()
        if a != b:
            changed.append((f, packages_of(os.path.join(EXAMPLES, f, "debloat.txt")) !=
                            packages_of(os.path.join(upstream, "examples", f, "debloat.txt"))))

    errors, shipped, parked, new_entries, facts_to_add = [], [], [], {}, {}
    for folder in new_folders:
        text = open(os.path.join(upstream, "examples", folder, "debloat.txt")).read()
        try:
            groups = scan(text)
        except ValueError as e:
            errors.append(f"{folder}: {e}")
            continue
        pkgs = [p for _, ps in groups for p in ps]
        if folder in PARKED or folder not in CURATION:
            parked.append((folder, PARKED.get(folder, "parked: no curation entry yet; a person "
                                                       "must read the header and add match keys")))
            continue
        c = CURATION[folder]
        # Match-key collision gate against shipped profiles.
        for pid, p in profiles.items():
            m = p["match"]
            if not m["brand"] or m["brand"].lower() != c["brand"].lower():
                continue
            shared = ({x.lower() for x in c["models"]} & {x.lower() for x in m["models"]}) | \
                     ({x.lower() for x in c["devices"]} & {x.lower() for x in m["devices"]})
            sdk_overlap = (m["sdkMin"] is None or m["sdkMin"] <= c["sdk"]) and \
                          (m["sdkMax"] is None or c["sdk"] <= m["sdkMax"])
            if shared and sdk_overlap:
                errors.append(f"{folder}: match key {sorted(shared)} collides with {pid}")
        never = list(c["keep"])
        for pkg in pkgs:
            if pkg == SETUPWRAITH or pkg in KNOWN_LAUNCHERS:
                continue  # the parser lifts these out of the groups itself
            if is_protected(pkg, exact, prefixes) and pkg not in never:
                never.append(pkg)
            if pkg not in facts:
                if pkg in FACTS:
                    facts_to_add[pkg] = FACTS[pkg]
                else:
                    errors.append(f"{folder}: {pkg} has no facts.tsv row and no FACTS entry")
        overrides = c.get("group_categories", {})
        new_entries[folder] = {
            "match": {"models": c["models"], "devices": c["devices"], "brand": c["brand"],
                      "sdkMin": c["sdk"], "sdkMax": c["sdk"], "fingerprintPrefix": None},
            "platform": c["platform"], "stockLaunchers": c["stock"], "liveTv": c["live"],
            "setupWraith": None, "quirks": c["quirks"], "neverDisable": never,
            "suggestedDock": [],
            "tested": {"by": f"Upstream CleanYourTV list ({commit}), owner tested there; "
                             f"Mi5G sync {args.date}, every group opt-in until a Mi5G field "
                             f"report confirms it",
                       "firmware": None, "daysLivedWith": None, "rebootTested": False},
            "groups": {title: {"category": overrides.get(title, guess_category(title)), "ask": True}
                       for title, _ in groups},
            "packages": {},
        }
        shipped.append(folder)

    # Launcher languages: new values-* folders only, filtered to our keys.
    up_res = os.path.join(upstream, "launcher/app/src/main/res")
    base = string_keys(os.path.join(RES, "values/strings.xml"))
    base_bools = {e.get("name") for e in ET.parse(os.path.join(RES, "values/bools.xml")).getroot()}
    languages = []
    for d in sorted(os.listdir(up_res)):
        if not d.startswith("values-") or os.path.isdir(os.path.join(RES, d)):
            continue
        if not os.path.isfile(os.path.join(up_res, d, "strings.xml")):
            continue
        kept, dropped = filter_language(os.path.join(up_res, d), base)
        bools = []
        bools_path = os.path.join(up_res, d, "bools.xml")
        if os.path.isfile(bools_path):
            names = {e.get("name") for e in ET.parse(bools_path).getroot()}
            if names and names <= base_bools:
                bools = open(bools_path).read().splitlines()
        languages.append((d, kept, dropped, bools))

    report = {
        "upstream_commit": commit, "date": args.date,
        "folders_before": len(local_folders), "folders_after": len(local_folders) + len(new_folders),
        "profiles_before": len(profiles), "profiles_after": len(profiles) + len(shipped),
        "shipped": shipped, "parked": parked,
        "changed_existing": [f for f, _ in changed],
        "changed_package_lines": [f for f, pc in changed if pc],
        "changed_converted_package_lines": [f for f, pc in changed if pc and f in profiles],
        "languages": [(d, len(k), len(dr)) for d, k, dr, _ in languages],
        "facts_added": sorted(facts_to_add), "errors": errors,
    }
    print(json.dumps(report, indent=2, ensure_ascii=False))
    if errors:
        print("gate failures, nothing written", file=sys.stderr)
        return 1
    if not args.apply:
        print("report only; rerun with --apply to write")
        return 0

    for folder in new_folders:
        dst = os.path.join(EXAMPLES, folder)
        os.makedirs(dst, exist_ok=True)
        with open(os.path.join(upstream, "examples", folder, "debloat.txt")) as src, \
                open(os.path.join(dst, "debloat.txt"), "w") as out:
            out.write(src.read())
    profiles.update(new_entries)
    with open(META, "w") as out:
        out.write(json.dumps(meta, indent=2, ensure_ascii=False) + "\n")
    if facts_to_add:
        with open(FACTS_TSV, "a") as out:
            for pkg in sorted(facts_to_add):
                name, desc, cat = facts_to_add[pkg]
                out.write(f"{pkg}\t{name}\t{desc}\t{cat}\n")
    if parked:
        lines = open(UNCONVERTED).read().splitlines()
        body = [l for l in lines if l.strip() and not l.startswith("#")]
        head = [l for l in lines if not l.strip() or l.startswith("#")]
        for folder, reason in parked:
            body.append(f"{folder}    # {reason}")
        body.sort(key=lambda l: l.split("#")[0].strip())
        with open(UNCONVERTED, "w") as out:
            out.write("\n".join(head + body) + "\n")
    for d, kept, dropped, bools in languages:
        dst = os.path.join(RES, d)
        os.makedirs(dst, exist_ok=True)
        with open(os.path.join(dst, "strings.xml"), "w") as out:
            out.write('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n')
            out.write(f"    <!-- Upstream CleanYourTV {commit} sync {args.date}: filtered to the "
                      f"keys this launcher ships; {len(dropped)} upstream keys dropped. -->\n")
            out.write("\n".join(kept) + "\n</resources>\n")
        if bools:
            with open(os.path.join(dst, "bools.xml"), "w") as out:
                out.write("\n".join(bools) + "\n")

    docs = os.path.join(ROOT, "docs", f"upstream-sync-{args.date}.md")
    with open(docs, "w") as out:
        out.write(docs_text(report, languages))
    print(f"applied; wrote {docs}")
    return 0


def docs_text(r, languages):
    shipped = "\n".join(f"- `{f}`" for f in r["shipped"]) or "- none"
    parked = "\n".join(f"- `{f}`: {reason}" for f, reason in r["parked"]) or "- none"
    langs = "\n".join(f"- `{d}`: {k} string lines kept, {dr} keys dropped" for d, k, dr in r["languages"]) or "- none"
    changed_pkg = ", ".join(f"`{f}`" for f in r["changed_converted_package_lines"]) or "none"
    return f"""# Upstream sync {r['date']}

Semi-automated sync from CleanYourTV upstream commit `{r['upstream_commit']}` by
`scripts/sync-upstream.py` (rerun: `scripts/sync-upstream.py --fetch` for the report,
add `--apply` to write). Upstream files were read as text only; nothing upstream was executed.

## Counts

- Device folders: {r['folders_before']} to {r['folders_after']}
- Shipped profiles: {r['profiles_before']} to {r['profiles_after']}
- New launcher languages: {len(r['languages'])}
- New facts.tsv rows: {len(r['facts_added'])}

## Shipped, every group opt-in

{shipped}

Each new profile asks before switching anything off (no default-disable group), and any
protected package its list names (Denylist, Arabic streaming, accessibility, remote, pairing,
TV input, stock launcher, Live TV) is in its neverDisable list, so no plan can switch it off.
Sets whose firmware keeps the stock home (redirect instead of handover) carry
STOCK_LAUNCHER_KEEP_ENABLED and keep setupwraith enabled.

## Parked, not shipped

{parked}

Parked folders are copied in and listed in `core/spec/upstream-feedback/unconverted.txt`
with the reason, so the build fails if a future folder arrives without a decision.

## Excluded on purpose

- {len(r['changed_existing'])} existing folders changed upstream; none was overwritten.
  {len(r['changed_package_lines'])} of them changed package lines, and of the shipped profiles
  these need a person to read the diff before any update: {changed_pkg}. Some upstream edits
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

{langs}

## Maintainer next steps

- The launcher source changed (new languages), so the bundled launcher pack needs a rebuild,
  a versionCode raise and re-signing on the maintainer side before release. No APK was built
  or signed in this sync.
- Real-TV testing of the new profiles, especially the stock-home-keep sets, before any group
  stops being opt-in.
"""


if __name__ == "__main__":
    sys.exit(main())
