package tv.cleanyour.core.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import tv.cleanyour.core.model.Level
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.spec.DecodeResult
import tv.cleanyour.core.spec.LauncherConfigCodec
import tv.cleanyour.core.spec.LauncherConfigDoc
import tv.cleanyour.core.spec.withoutSecretKeys

// One shareable settings file (docs/settings-export.md): the plan choices (kept / extraOff, the
// wizard's group choices), the dock and theme, and the launcher's own config.json as a nested
// object. It carries no TV identity, address or serial, and no wallpaper picture. Import only
// decodes and reviews it here; switching anything off still goes through the planner's
// SwitchOff/ApplyTheme plans, so the protected-package gates decide again on the target TV.
data class SettingsExport(
    val kept: List<PackageName> = emptyList(),
    val extraOff: List<PackageName> = emptyList(),
    val dock: List<PackageName> = emptyList(),
    val themeId: String? = null,
    val cards: Boolean? = null,
    val level: Level? = null,
    val curtain: Boolean? = null,
    val launcherConfig: LauncherConfigDoc? = null,
)

enum class SettingsImportError { NOT_SETTINGS_FILE, UNSUPPORTED_VERSION, CORRUPT }

sealed interface SettingsDecode {
    data class Ok(val export: SettingsExport) : SettingsDecode
    data class Rejected(val error: SettingsImportError, val detail: String) : SettingsDecode
}

object SettingsExportCodec {
    const val MAGIC = "mi5g-tv-settings"
    const val VERSION = 1
    const val MAX_BYTES = 256 * 1024
    const val FILE_SUFFIX = ".mi5g-settings.json"
    private const val MAX_PACKAGES = 500
    private const val MAX_DOCK = 100
    private val KEYS = setOf("magic", "version", "kept", "extraOff", "dock", "themeId", "cards", "level", "curtain", "launcherConfig")
    private val json = Json { prettyPrint = true }

    fun fileName(model: String, date: String): String {
        val safe = model.replace(Regex("[^A-Za-z0-9._-]+"), "-").trim('-', '.').take(40).ifEmpty { "tv" }
        return "mi5g-tv-settings-$safe-$date$FILE_SUFFIX"
    }

    fun encode(export: SettingsExport): ByteArray {
        require(export.kept.size <= MAX_PACKAGES && export.extraOff.size <= MAX_PACKAGES && export.dock.size <= MAX_DOCK) { "too many packages" }
        require(export.kept.intersect(export.extraOff.toSet()).isEmpty()) { "a package is both kept and switched off" }
        val root = buildJsonObject {
            put("magic", MAGIC)
            put("version", VERSION)
            put("kept", packages(export.kept))
            put("extraOff", packages(export.extraOff))
            put("dock", packages(export.dock))
            put("themeId", export.themeId?.let(::JsonPrimitive) ?: JsonNull)
            put("cards", export.cards?.let(::JsonPrimitive) ?: JsonNull)
            put("level", export.level?.name?.let(::JsonPrimitive) ?: JsonNull)
            put("curtain", export.curtain?.let(::JsonPrimitive) ?: JsonNull)
            // Canonical config.json bytes, nested as an object so the file stays one readable JSON.
            // A secret-named unknown key (parental_pin and the like) is dropped first: the PIN
            // lives only on the TV and is never exported (docs/parental-control.md).
            put("launcherConfig", export.launcherConfig?.let {
                Json.parseToJsonElement(LauncherConfigCodec.encode(it.withoutSecretKeys()).decodeToString()).jsonObject
            } ?: JsonNull)
        }
        return (json.encodeToString(JsonObject.serializer(), root) + "\n").encodeToByteArray()
    }

    // Strict: a foreign file, a newer version, or anything malformed is rejected whole, so the
    // caller changes no state at all on a bad file.
    fun decode(bytes: ByteArray): SettingsDecode {
        if (bytes.size > MAX_BYTES) return rejected(SettingsImportError.CORRUPT, "larger than $MAX_BYTES bytes")
        val text = bytes.decodeToString().removePrefix("\uFEFF")
        val root = try {
            Json.parseToJsonElement(text).jsonObject
        } catch (e: Exception) {
            // A truncated settings file still carries its magic: corrupt, not foreign.
            return if ("\"$MAGIC\"" in text) rejected(SettingsImportError.CORRUPT, "truncated or damaged JSON")
            else rejected(SettingsImportError.NOT_SETTINGS_FILE, "not a JSON object")
        }
        if ((root["magic"] as? JsonPrimitive)?.takeIf { it.isString }?.content != MAGIC) {
            return rejected(SettingsImportError.NOT_SETTINGS_FILE, "magic is not $MAGIC")
        }
        val version = (root["version"] as? JsonPrimitive)?.takeIf { !it.isString }?.let { runCatching { it.int }.getOrNull() }
            ?: return rejected(SettingsImportError.CORRUPT, "version is missing or not a number")
        if (version > VERSION) return rejected(SettingsImportError.UNSUPPORTED_VERSION, "version $version, this app reads up to $VERSION")
        if (version < 1) return rejected(SettingsImportError.CORRUPT, "version $version")
        return try {
            val unknown = root.keys - KEYS
            require(unknown.isEmpty()) { "unknown keys $unknown" }
            val kept = packages(root, "kept", MAX_PACKAGES)
            val extraOff = packages(root, "extraOff", MAX_PACKAGES)
            require(kept.intersect(extraOff.toSet()).isEmpty()) { "a package is both kept and switched off" }
            SettingsDecode.Ok(SettingsExport(
                kept = kept,
                extraOff = extraOff,
                dock = packages(root, "dock", MAX_DOCK),
                themeId = optString(root, "themeId")?.also { require(it.length in 1..80) { "themeId length" } },
                cards = optBool(root, "cards"),
                level = optString(root, "level")?.let { Level.valueOf(it) },
                curtain = optBool(root, "curtain"),
                launcherConfig = launcherConfig(root),
            ))
        } catch (e: Exception) {
            rejected(SettingsImportError.CORRUPT, e.message?.take(160) ?: "malformed")
        }
    }

    private fun rejected(error: SettingsImportError, detail: String) = SettingsDecode.Rejected(error, detail)

    private fun packages(list: List<PackageName>) = JsonArray(list.map { JsonPrimitive(it.value) })

    private fun packages(root: JsonObject, key: String, max: Int): List<PackageName> {
        val array = (root[key] ?: throw IllegalArgumentException("$key is missing")).jsonArray
        require(array.size <= max) { "$key holds more than $max packages" }
        val out = array.map {
            val prim = it.jsonPrimitive
            require(prim.isString) { "$key holds a non-string" }
            PackageName(prim.content)
        }
        require(out.distinct().size == out.size) { "$key holds a package twice" }
        return out
    }

    private fun optString(root: JsonObject, key: String): String? {
        val v = root[key] ?: throw IllegalArgumentException("$key is missing")
        if (v is JsonNull) return null
        val prim = v.jsonPrimitive
        require(prim.isString) { "$key is not a string" }
        return prim.content
    }

    private fun optBool(root: JsonObject, key: String): Boolean? {
        val v = root[key] ?: throw IllegalArgumentException("$key is missing")
        if (v is JsonNull) return null
        val prim = v.jsonPrimitive
        require(!prim.isString) { "$key is not true or false" }
        return prim.boolean
    }

    private fun launcherConfig(root: JsonObject): LauncherConfigDoc? {
        val v = root["launcherConfig"] ?: throw IllegalArgumentException("launcherConfig is missing")
        if (v is JsonNull) return null
        // The launcher's own codec decides: a config it would ignore, or partly ignore (warnings),
        // is corrupt here rather than silently half-applied.
        return when (val r = LauncherConfigCodec.decode(v.jsonObject.toString().encodeToByteArray())) {
            is DecodeResult.Ok -> {
                require(r.warnings.isEmpty()) { "launcherConfig: ${r.warnings.first()}" }
                r.doc
            }
            is DecodeResult.Rejected -> throw IllegalArgumentException("launcherConfig: ${r.reason}")
        }
    }
}
