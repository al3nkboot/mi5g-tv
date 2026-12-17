package tv.cleanyour.core.flows

import java.util.Locale
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.spec.LauncherConfigDoc

// RFC-PARENTAL-1, phone side: the parental choice this phone keeps for one TV and pushes in
// config.json (parental_enabled / parental_locked_apps / parental_schedule /
// parental_lock_launcher). The PIN is never here: it is set on the TV and kept there as a salted
// hash (docs/parental-control.md), so nothing in this file can carry it into a push or a backup.

// One allowed-time window: on [days] (1 = Monday .. 7 = Sunday) locked apps open freely from
// [startMinute] to [endMinute] (minutes after midnight); an end before the start crosses
// midnight and belongs to the day it starts on, as the launcher reads it.
data class ParentalWindow(val days: Set<Int>, val startMinute: Int, val endMinute: Int) {
    init {
        require(days.isNotEmpty() && days.all { it in 1..7 }) { "days $days" }
        require(startMinute in 0..1439 && endMinute in 0..1439) { "minutes $startMinute-$endMinute" }
        require(startMinute != endMinute) { "an allowed window needs a start before its end, or across midnight" }
    }

    // The config.json grammar (ParentalControl.parseWindow): "*" for every day, else the day
    // digits in order, then HH:MM-HH:MM.
    fun encode(): String {
        fun time(m: Int) = String.format(Locale.US, "%02d:%02d", m / 60, m % 60)
        val d = if (days.size == 7) "*" else days.sorted().joinToString("")
        return "$d:${time(startMinute)}-${time(endMinute)}"
    }

    companion object {
        // Null for anything the launcher would skip, so a stored or imported window the TV
        // ignores never shows on the phone as if it worked.
        fun parse(text: String): ParentalWindow? {
            val parts = text.trim().split(":", limit = 2)
            if (parts.size != 2) return null
            val days = when {
                parts[0] == "*" -> (1..7).toSet()
                parts[0].length in 1..7 && parts[0].all { it in '1'..'7' } -> parts[0].map { it - '0' }.toSet()
                else -> return null
            }
            val times = parts[1].split("-", limit = 2)
            if (times.size != 2) return null
            fun minute(s: String): Int? {
                val p = s.trim().split(":", limit = 2)
                if (p.size != 2 || p[0].length != 2 || p[1].length != 2) return null
                val h = p[0].toIntOrNull() ?: return null
                val m = p[1].toIntOrNull() ?: return null
                return if (h in 0..23 && m in 0..59) h * 60 + m else null
            }
            val start = minute(times[0]) ?: return null
            val end = minute(times[1]) ?: return null
            return runCatching { ParentalWindow(days, start, end) }.getOrNull()
        }
    }
}

data class ParentalChoice(
    val enabled: Boolean = false,
    val lockedApps: List<PackageName> = emptyList(),
    val schedule: List<ParentalWindow> = emptyList(),
    val lockEveryApp: Boolean = false,
) {
    // What the phone actually pushes: no app or window twice, and no more windows than the
    // launcher keeps (14, docs/parental-control.md).
    fun normalized(): ParentalChoice = copy(
        lockedApps = lockedApps.distinct(),
        schedule = schedule.distinct().take(MAX_WINDOWS),
    )

    fun applyTo(doc: LauncherConfigDoc): LauncherConfigDoc = normalized().let { c ->
        doc.copy(
            parentalEnabled = c.enabled,
            parentalLockedApps = c.lockedApps,
            parentalSchedule = c.schedule.map { it.encode() },
            parentalLockLauncher = c.lockEveryApp,
        )
    }

    companion object {
        const val MAX_WINDOWS = 14

        // The choice a config.json carries, or null when it carries no parental key at all (a
        // theme or an older push: the TV's own parental settings then stand untouched).
        fun fromDoc(doc: LauncherConfigDoc?): ParentalChoice? {
            if (doc == null) return null
            if (doc.parentalEnabled == null && doc.parentalLockedApps == null &&
                doc.parentalSchedule == null && doc.parentalLockLauncher == null
            ) return null
            return ParentalChoice(
                enabled = doc.parentalEnabled ?: false,
                lockedApps = doc.parentalLockedApps.orEmpty(),
                schedule = doc.parentalSchedule.orEmpty().mapNotNull { ParentalWindow.parse(it) },
                lockEveryApp = doc.parentalLockLauncher ?: false,
            ).normalized()
        }
    }
}
