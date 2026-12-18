package tv.cleanyour.core.spec

import tv.cleanyour.core.model.Component
import tv.cleanyour.core.model.EnabledState
import tv.cleanyour.core.model.HomeResolution
import tv.cleanyour.core.model.PackageState
import tv.cleanyour.core.model.GroupDefault
import tv.cleanyour.core.model.PackageGroup
import tv.cleanyour.core.model.PackageName

// The fixed set of plan groups every converted profile uses, in the order the plan shows them
// (UX 2, "rules behind the numbers"). Groups whose category is always a choice (updates, voice,
// casting, streaming, screensaver, accessibility) default to ASK, so Simple keeps them (D22 for
// updates); `home` packages are KEEP because the takeover section, not the debloat, handles them.
enum class ProfileCategory(val id: String, private val title: String, private val askTitle: String?, val alwaysAsk: Boolean) {
    ADS("ads", "Adverts and sponsored rows", "More promoted content", false),
    TRACKING("tracking", "Tracking and analytics", "More tracking services", false),
    PRELOADS("preloads", "Apps nobody asked for", "Apps you may not use", false),
    BRAND("brand", "%s extras", "More %s features", false),
    DEMO("demo", "Shop and demo mode", "Shop and demo mode", false),
    OTHER("other", "Other background services", "More background services", false),
    STREAMING("streaming", "Streaming apps you may not use", null, true),
    VOICE("voice", "Voice assistant", null, true),
    CASTING("casting", "Casting and mirroring", null, true),
    SCREENSAVER("screensaver", "Photo screensaver", null, true),
    ACCESSIBILITY("accessibility", "Accessibility helpers", null, true),
    UPDATES("updates", "Software updates", null, true),
    HOME("home", "Needed for the new home screen", null, false);

    fun default(ask: Boolean): GroupDefault = when {
        this == HOME -> GroupDefault.KEEP
        alwaysAsk || ask -> GroupDefault.ASK
        else -> GroupDefault.DISABLE
    }

    // Group id: the category, plus "-optional" for the owner's-choice half of a disable category.
    fun groupId(ask: Boolean): String = if (ask && !alwaysAsk && this != HOME) "$id-optional" else id

    fun title(ask: Boolean, brand: String): String {
        val t = if (ask && askTitle != null) askTitle else title
        return if ("%s" in t) t.format(brand) else t
    }

    companion object {
        fun of(id: String): ProfileCategory = entries.firstOrNull { it.id == id } ?: throw IllegalArgumentException("unknown category $id")

        // Fallback when a group title has no curated entry in profile-meta.json: keyword rules on
        // the upstream title, most specific first.
        fun guess(title: String): Pair<ProfileCategory, Boolean> {
            val t = title.lowercase()
            val ask = listOf("personal choice", "by choice", "owner's choice", "optional", "comment out", "skip to keep", "re-enable the ones you use", "off by choice")
                .any { it in t }
            val c = when {
                listOf("stock home", "stock launcher", "stock google tv launcher", "stock android tv launcher", "home-screen claimants", "setup wizard", "only after", "custom launcher")
                    .any { it in t } -> HOME
                listOf("firmware update", "ota", "software update", "updater").any { it in t } -> UPDATES
                listOf("telemetry", "analytics", "tracking", "metrics", "acr", "content recognition", "feedback").any { it in t } -> TRACKING
                listOf("advert", " ads", "ads,", "ads ", "sponsored", "promo", "recommendation", "content rows", "patchwall", "auto-install", "fast channels").any { it in t } || t.startsWith("ads") -> ADS
                listOf("demo", "store mode", "retail", "hotel", "shop").any { it in t } -> DEMO
                listOf("streaming").any { it in t } -> STREAMING
                listOf("voice", "assistant", "alexa").any { it in t } -> VOICE
                listOf("cast", "mirroring", "miracast", "airplay").any { it in t } -> CASTING
                listOf("screensaver", "ambient").any { it in t } -> SCREENSAVER
                listOf("preload", "apps", "games").any { it in t } -> PRELOADS
                listOf("background", "services", "extras", "vendor", "nagware").any { it in t } -> BRAND
                else -> OTHER
            }
            return c to ask
        }

        // D22: a firmware updater is a "Software updates" row wherever upstream filed it.
        private val UPDATER_SEGMENT = Regex("^(update|updates|updater|updateservice|upgrade|remoteupgrade|ota|fota|usbota|systemupdate|otaupdate)$", RegexOption.IGNORE_CASE)
        fun isUpdater(pkg: PackageName): Boolean = pkg.value.split('.').drop(1).any { UPDATER_SEGMENT.matches(it) }

        // A software updater by its name, or by its place in a profile's "Software updates" group:
        // the rows the Google Play build always keeps on (the planner's keepUpdatesOn, and the
        // Switched off screen, which then offers no Off pill for them).
        fun isUpdater(pkg: PackageName, groups: List<PackageGroup>): Boolean =
            isUpdater(pkg) || groups.any { g -> g.id == UPDATES.id && g.packages.any { it.name == pkg } }
    }
}

// Stock home screens we know by component. Stock launcher detection is an allowlist, never
// "whatever answers HOME" (PLAN 6.5, issue #85). tvlauncher is verified on the reference TV's
// capture; the other class names follow the platform builds and should be matched on the package
// as well when a TV reports a different class.
object KnownLaunchers {
    val TVLAUNCHER = Component(PackageName("com.google.android.tvlauncher"), ".MainActivity")
    val LEANBACK = Component(PackageName("com.google.android.leanbacklauncher"), ".MainActivity")
    val LAUNCHERX = Component(PackageName("com.google.android.apps.tv.launcherx"), ".home.HomeActivity")
    val FIRE_TV = Component(PackageName("com.amazon.tv.launcher"), ".ui.HomeActivity_vNext")
    // CVTE's own home on HiDPT sets (issues #27, #57): named only by that profile, never generic,
    // so an unknown TV handing HOME to it is still treated as the person's choice.
    val CVTE_MARS = Component(PackageName("com.cvte.tv.launcher.mars"), ".ui.home.HomeActivity")
    // Zeasn's own home on the Amlogic t950s_be30ak (issue #60): named only by that profile,
    // never generic. The reporter warns the inputs and boot are tied to it, so it stays enabled.
    val ZEASN = Component(PackageName("com.zeasn.launcher"), ".ui.MainActivity")

    val byPackage: Map<PackageName, Component> = listOf(TVLAUNCHER, LEANBACK, LAUNCHERX, FIRE_TV, CVTE_MARS, ZEASN).associateBy { it.pkg }

    // What an unknown model may hand HOME back to (ProfileResolution.None and the sure sets).
    val generic: List<Component> = listOf(TVLAUNCHER, LEANBACK, LAUNCHERX)

    val SETUPWRAITH = PackageName("com.google.android.tungsten.setupwraith")

    // 2.3: Google TV's home screen installed by the person on an Android TV (Leanback) set, where it
    // claims Home next to the TV's own tvlauncher. Only when every sign agrees, so a real Google TV is
    // never taken for one: launcherx listed with its details read and not a system app, on, not what
    // Home answers to, every claim at priority 0 or less (Android caps a non-system app at 0), and
    // tvlauncher or leanback on the TV as a system app or claiming Home above 0. `packages` null is
    // never one. Ported from cleanyourtv-app HomeFit.sideloadedGoogleTvHome (0.5.0, commit f8cb15f,
    // issues #5539, #5744, #5911, #4177, #4551), MIT, Copyright (c) 2026 udhaykumarbala.
    fun sideloadedGoogleTvHome(home: HomeResolution, packages: Map<PackageName, PackageState>?): Boolean {
        val state = packages?.get(LAUNCHERX.pkg) ?: return false
        if (state.system || state.versionCode <= 0) return false
        if (state.enabled == EnabledState.DISABLED_USER || state.enabled == EnabledState.DISABLED) return false
        if (home.resolved?.pkg == LAUNCHERX.pkg) return false
        if (home.claimants.any { it.component.pkg == LAUNCHERX.pkg && it.priority > 0 }) return false
        return listOf(TVLAUNCHER.pkg, LEANBACK.pkg).any { p ->
            packages[p]?.system == true || home.claimants.any { it.component.pkg == p && it.priority > 0 }
        }
    }
}
