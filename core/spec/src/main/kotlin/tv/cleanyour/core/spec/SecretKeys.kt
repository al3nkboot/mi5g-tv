package tv.cleanyour.core.spec

// A config.json can carry unknown keys through the codec (a newer launcher's keys, kept as is).
// One kind never travels: a key that names a secret (parental_pin, kids_password, ...). The
// parental PIN lives only on the TV as a salted hash (docs/parental-control.md); if a config
// read from a TV or a theme somehow holds such a key, the phone drops it before pushing the
// config back or writing it into a settings backup, so the value is never propagated. Matching
// is by whole word parts, so an innocent key like "shipping" (which contains "pin") stays.
private val SECRET_WORDS = setOf("pin", "password", "passwd", "secret")

fun isSecretConfigKey(key: String): Boolean =
    key.lowercase().split(Regex("[^a-z0-9]+")).any { it in SECRET_WORDS }

fun LauncherConfigDoc.withoutSecretKeys(): LauncherConfigDoc =
    if (unknown.keys.none(::isSecretConfigKey)) this
    else copy(unknown = unknown.filterKeys { !isSecretConfigKey(it) })
