package tv.cleanyour.core.spec

import tv.cleanyour.core.model.BlobRef
import tv.cleanyour.core.model.DeviceFacts
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.model.Profile
import tv.cleanyour.core.model.Sha256
import java.security.MessageDigest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

private fun resourceBytes(path: String): ByteArray? = BundledProfileSource::class.java.getResourceAsStream(path)?.use { it.readBytes() }

// Profiles shipped inside the APK (D28), converted at build time from the pinned upstream
// examples. resolve(): an exact profile by model or device (with brand, SDK range and
// fingerprint prefix when the profile sets them; the highest score, then the longest fingerprint
// prefix), else the brand sure set (D26), else None with the generic stock launcher allowlist.
class BundledProfileSource(private val bundle: ProfileBundle = bundled) : ProfileSource {
    override suspend fun all(): List<Profile> = bundle.profiles

    override suspend fun resolve(facts: DeviceFacts): ProfileResolution = resolveNow(facts)

    fun sureSets(): List<SureSet> = bundle.sureSets

    fun resolveNow(facts: DeviceFacts): ProfileResolution {
        val exact = bundle.profiles.mapNotNull { p -> score(p, facts)?.let { it to p } }
            .sortedWith(compareByDescending<Pair<Int, Profile>> { it.first }.thenByDescending { specificity(it.second) }.thenBy { it.second.id })
            .firstOrNull()?.second
        if (exact != null) return ProfileResolution.Exact(exact)
        val sure = bundle.sureSets.firstOrNull { it.brand.equals(facts.brand, ignoreCase = true) || it.brand.equals(facts.manufacturer, ignoreCase = true) }
        if (sure != null) return ProfileResolution.BrandSureSet(sure.brand, sure.groups, sure.stockLaunchers)
        return ProfileResolution.None(KnownLaunchers.generic)
    }

    companion object {
        val bundled: ProfileBundle by lazy {
            val bytes = resourceBytes(ProfileBundleJson.RESOURCE) ?: error("profiles.json missing from the :core:spec resources")
            ProfileBundleJson.decode(bytes.decodeToString())
        }

        // RF-PROFILES-63 ruling 1: of two profiles with the same score, the one whose fingerprint
        // prefix is longer names the firmware more exactly and wins (none counts as 0); only a pair
        // that is still level falls back to the id, and ProfilesTest pins every such pair.
        fun specificity(p: Profile): Int = p.match.fingerprintPrefix?.length ?: 0

        // 3 for model and device, 2 for the model, 1 for the device; null when it does not match.
        fun score(p: Profile, f: DeviceFacts): Int? {
            val m = p.match
            val model = m.models.any { it.equals(f.model, ignoreCase = true) }
            val device = m.devices.any { it.equals(f.device, ignoreCase = true) }
            if (!model && !device) return null
            val brand = m.brand
            if (brand != null && !brand.equals(f.brand, ignoreCase = true) && !brand.equals(f.manufacturer, ignoreCase = true)) return null
            val min = m.sdkMin
            val max = m.sdkMax
            val prefix = m.fingerprintPrefix
            if (min != null && f.sdk < min) return null
            if (max != null && f.sdk > max) return null
            if (prefix != null && !f.fingerprint.startsWith(prefix)) return null
            return (if (model) 2 else 0) + (if (device) 1 else 0)
        }
    }
}

// Friendly names and one-line descriptions (English) for packages in the profiles and the dock
// table, from facts.tsv: package, name, description, category.
class BundledFactsTable(private val facts: Map<PackageName, PackageFacts> = bundled) : FactsTable {
    override fun lookup(pkg: PackageName): PackageFacts? = facts[pkg]

    val size: Int get() = facts.size

    companion object {
        const val RESOURCE = "/tv/cleanyour/core/spec/facts.tsv"

        fun parse(text: String): Map<PackageName, PackageFacts> {
            val out = LinkedHashMap<PackageName, PackageFacts>()
            text.lineSequence().forEachIndexed { i, line ->
                if (line.isBlank() || line.startsWith("#")) return@forEachIndexed
                val f = line.split('\t')
                require(f.size == 4) { "facts.tsv:${i + 1}: expected 4 fields, got ${f.size}" }
                val pkg = PackageName(f[0])
                require(out.put(pkg, PackageFacts(f[1], f[2], f[3])) == null) { "facts.tsv:${i + 1}: ${f[0]} listed twice" }
            }
            return out
        }

        val bundled: Map<PackageName, PackageFacts> by lazy {
            parse(resourceBytes(RESOURCE)?.decodeToString() ?: error("facts.tsv missing from the :core:spec resources"))
        }
    }
}

// Every upstream theme, copied from the pinned submodule into the :core:spec resources at build
// time. RFC-THEMES-1: a theme is a config.json plus one wallpaper.jpg or a wallpapers/ collection.
// A picture is a bundled asset: BlobRef.path is "bundled:" plus the resource path, and bytes(blob)
// reads it back. The index written by indexThemes carries each picture's sha256 and size, so the
// picker never reads a picture to build its list; bytes are read only when a theme is sent.
class BundledThemeSource : ThemeSource {
    override fun bundled(): List<Theme> = themes

    companion object {
        const val PREFIX = "bundled:"
        private const val DIR = "/tv/cleanyour/core/spec/themes"
        private const val INDEX = "$DIR/index.json"

        private data class Meta(val id: String, val name: String, val description: String)
        private data class Entry(val name: String, val sha256: String, val size: Long)

        // id, name, one line. The order is the order the picker shows: the plain looks first, then
        // the pictures (single wallpaper and rotating collections), then the festive ones. Every id
        // is a folder with a config.json at the pinned upstream commit.
        private val catalogue = listOf(
            Meta("default", "Default", "Black, four tiles a row, the dock at the very bottom."),
            Meta("minimal", "Minimal", "Nothing but the apps: no greeting, no glow, no clock."),
            Meta("onyx", "Onyx", "Deep OLED dark, rim-only focus, the app library on."),
            Meta("six-columns", "Six columns", "Six smaller tiles a row, one row showing under the dock."),
            Meta("dock-glass", "Dock glass", "One frosted-glass dock row, everything else out of the way."),
            Meta("aurora", "Aurora", "A dark aurora picture on navy behind the apps."),
            Meta("glass", "Glass", "Dark navy with teal and violet light, a frosted dock."),
            Meta("cinematic", "Cinematic", "True colour, six columns, no glow, the clock when idle."),
            Meta("orba", "Orba", "Midnight blue with light waves, five floating tiles."),
            Meta("blocky", "Blocky", "Eleven pixel-art scenes that follow the time of day."),
            Meta("glass-gallery", "Glass gallery", "Three abstract pictures behind a translucent dock."),
            Meta("ridgelines", "Ridgelines", "Eight drawn ridgelines, one after another."),
            Meta("scenes", "Scenes", "Fourteen quiet scenes in a slow rotation."),
            Meta("retro", "Retro", "Warm retro pictures with a soft, faded dock."),
            Meta("weeb", "Weeb", "Five illustrated skies with a light dock."),
            Meta("ambient-glass", "Ambient glass", "Alpine and desert landscapes behind a frosted dock."),
            Meta("stockholm", "Stockholm", "Eight Stockholm pictures in a slow rotation."),
            Meta("sweden", "Sweden", "Three Swedish views with a glass dock."),
            Meta("storm", "Storm", "Four storm skies, dark and wide."),
            Meta("twilight", "Twilight", "Three twilight views, calm and dim."),
            Meta("istanbul", "Istanbul", "Topkapı, Hagia Sophia and Galata drawn in flat layers."),
            Meta("istanbul_v2", "Istanbul II", "Three Istanbul skylines: morning, sunset and night."),
            Meta("midnight-glass", "Midnight glass", "Five dark backdrops and a glass dock."),
            Meta("nature-calm", "Nature calm", "Twelve calm nature photos, a new one every five minutes."),
            Meta("aerial", "Aerial", "Ten views from orbit, a new one every fifteen minutes."),
            Meta("red-rain", "Red rain", "Red rain streaks over a dark sky."),
            Meta("ruska", "Ruska", "Autumn colours of the far north."),
            Meta("dussehra", "Dussehra", "Marigold garland, gold rangoli and a petal shower."),
            Meta("diwali", "Diwali", "Eight Diwali pictures, lamps and fireworks."),
            Meta("halloween", "Halloween", "A haunted house and seven night pictures."),
            Meta("christmas", "Christmas", "Seven Christmas pictures, a new one every twenty minutes."),
            Meta("new-year", "New year", "Four fireworks pictures from four cities."),
            Meta("family", "Family", "A family drawn in single lines, recoloured for the time of day."),
        )

        val themes: List<Theme> by lazy {
            val index = index()
            catalogue.map { meta ->
                val config = resourceBytes("$DIR/${meta.id}/config.json") ?: error("theme ${meta.id} missing from the :core:spec resources")
                val doc = when (val r = LauncherConfigCodec.decode(config)) {
                    is DecodeResult.Ok -> r.doc
                    is DecodeResult.Rejected -> error("bundled theme ${meta.id} does not decode: ${r.reason}")
                }
                val captions = captions(meta.id)
                val images = index[meta.id].orEmpty().map { e ->
                    val path = DIR.removePrefix("/") + "/${meta.id}/wallpapers/" + e.name
                    ThemeImage(e.name, BlobRef(Sha256(e.sha256), e.size, PREFIX + path), captions[e.name])
                }
                val wallpaper = resourceBytes("$DIR/${meta.id}/wallpaper.jpg")?.let {
                    BlobRef(sha256(it), it.size.toLong(), PREFIX + DIR.removePrefix("/") + "/${meta.id}/wallpaper.jpg")
                }
                Theme(meta.id, meta.name, meta.description, doc, wallpaper, images)
            }
        }

        // theme id -> its pictures, from the index the build writes beside them.
        private fun index(): Map<String, List<Entry>> {
            val text = resourceBytes(INDEX)?.decodeToString() ?: error("themes/index.json missing from the :core:spec resources")
            val root = Json.parseToJsonElement(text).jsonObject["themes"]?.jsonObject ?: return emptyMap()
            return root.mapValues { (_, theme) ->
                theme.jsonObject["files"]?.jsonArray.orEmpty().map { f ->
                    Entry(
                        name = f.jsonObject["name"]!!.jsonPrimitive.content,
                        sha256 = f.jsonObject["sha256"]!!.jsonPrimitive.content,
                        size = f.jsonObject["size"]!!.jsonPrimitive.long,
                    )
                }
            }
        }

        // The theme's own wallpapers/captions.txt: "file<TAB>name" a line, blank lines, # lines and
        // lines without a tab skipped and names cut to 80 characters, as the launcher reads it.
        private fun captions(id: String): Map<String, String> {
            val text = resourceBytes("$DIR/$id/wallpapers/captions.txt")?.decodeToString() ?: return emptyMap()
            val names = mutableMapOf<String, String>()
            for (line in text.lineSequence()) {
                val t = line.trim()
                if (t.isEmpty() || t.startsWith("#")) continue
                val tab = line.indexOf('\t')
                if (tab <= 0) continue
                val file = line.substring(0, tab).trim()
                val name = line.substring(tab + 1).trim()
                if (file.isEmpty() || name.isEmpty()) continue
                names[file] = if (name.length > 80) name.substring(0, 80).trim() else name
            }
            return names
        }

        // Licensing: the theme author's own CREDITS.md, bundled beside the pictures. The credits
        // screen shows it exactly as written: an attribution is the author's text, never rewritten.
        fun credits(id: String): String? =
            resourceBytes("$DIR/$id/CREDITS.md")?.decodeToString()?.trim()?.takeIf { it.isNotEmpty() }

        // Bytes of a bundled theme asset, or null when the ref is not one of ours.
        fun bytes(blob: BlobRef): ByteArray? {
            if (!blob.path.startsWith(PREFIX)) return null
            val b = resourceBytes("/" + blob.path.removePrefix(PREFIX)) ?: return null
            return b.takeIf { sha256(it) == blob.sha256 }
        }

        private fun sha256(b: ByteArray) = Sha256(MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it.toInt() and 0xff) })
    }
}
