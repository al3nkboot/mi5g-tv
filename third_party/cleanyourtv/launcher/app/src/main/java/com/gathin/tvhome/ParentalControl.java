package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Toast;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Parental control, a layer beside the kids profile (which it does not change): chosen apps — or,
 * with the launcher-wide switch, every app — ask for the parent PIN before they open, except inside
 * an allowed-time window. It shares the kids profile's PIN (one household PIN, kept as a salted
 * SHA-256 in private preferences, five wrong tries lock it for a minute; see {@link KidsProfile}),
 * so the PIN itself never travels in config.json: the phone may send the switches, the locked apps
 * and the windows (parental_enabled, parental_locked_apps, parental_schedule,
 * parental_lock_launcher), and nothing takes effect until a PIN is set on the TV. Off by default;
 * while off, nothing here changes how Home behaves. Like the kids profile this is a simple lock
 * for Home, not device security: the TV's own Settings, remote keys and inputs stay as they are.
 *
 * A window is "days:start-end", days being digits 1 (Monday) to 7 (Sunday) or * for every day and
 * the times HH:MM, for example "12345:16:00-18:30" or "*:20:00-07:00". An end at or before the
 * start crosses midnight and belongs to the day it starts on, so Friday 20:00-07:00 still allows
 * Saturday 06:00. Inside a window locked apps open freely; outside, the PIN opens them and keeps
 * them open for the session ({@link #SESSION_MS}).
 */
final class ParentalControl {
    private ParentalControl() {}

    static final String ON = "mi5g_parental_on";
    static final String LOCKED = "mi5g_parental_locked";
    static final String SCHEDULE = "mi5g_parental_schedule";
    static final String LOCK_LAUNCHER = "mi5g_parental_lock_launcher";
    static final String CONFIG_SIG = "mi5g_parental_config_sig";
    static final int MAX_WINDOWS = 14;

    /** A correct PIN keeps locked apps open this long, so one sitting asks once. */
    static final long SESSION_MS = 30 * 60_000L;
    private static long sessionAt;

    static SharedPreferences prefs(Context ctx) { return LauncherSwitches.prefs(ctx); }

    /** On only with a PIN set on this TV, so a config push alone can never lock anyone out. */
    static boolean on(Context ctx) { return prefs(ctx).getBoolean(ON, false) && KidsProfile.hasPin(ctx); }

    static void setOn(Context ctx, boolean on) {
        if (on && !KidsProfile.hasPin(ctx)) return;
        prefs(ctx).edit().putBoolean(ON, on).apply();
        if (on) forgetSession();
    }

    static Set<String> locked(Context ctx) {
        return new HashSet<>(prefs(ctx).getStringSet(LOCKED, new HashSet<>()));
    }

    static void setLocked(Context ctx, Set<String> pkgs) {
        prefs(ctx).edit().putStringSet(LOCKED, new HashSet<>(pkgs)).apply();
    }

    static boolean lockLauncher(Context ctx) { return prefs(ctx).getBoolean(LOCK_LAUNCHER, false); }

    static void setLockLauncher(Context ctx, boolean lock) {
        prefs(ctx).edit().putBoolean(LOCK_LAUNCHER, lock).apply();
    }

    static List<Window> windows(Context ctx) {
        return parseWindows(prefs(ctx).getString(SCHEDULE, ""));
    }

    static void setWindows(Context ctx, List<Window> windows) {
        StringBuilder b = new StringBuilder();
        for (Window w : windows) {
            if (b.length() > 0) b.append(';');
            b.append(w.format());
        }
        prefs(ctx).edit().putString(SCHEDULE, b.toString()).apply();
    }

    // ---- pure logic (unit-tested without Android) ----

    /** One allowed-time window: day mask (bit 0 = Monday .. bit 6 = Sunday), start/end minute of day. */
    static final class Window {
        final int days;
        final int start;
        final int end;

        Window(int days, int start, int end) { this.days = days; this.start = start; this.end = end; }

        String format() {
            StringBuilder d = new StringBuilder();
            if (days == 0x7F) d.append('*');
            else for (int i = 0; i < 7; i++) if ((days & (1 << i)) != 0) d.append(i + 1);
            return String.format(Locale.ROOT, "%s:%02d:%02d-%02d:%02d", d, start / 60, start % 60, end / 60, end % 60);
        }

        @Override public boolean equals(Object o) {
            return o instanceof Window && days == ((Window) o).days
                    && start == ((Window) o).start && end == ((Window) o).end;
        }

        @Override public int hashCode() { return (days * 1440 + start) * 1440 + end; }
    }

    /** Parses "days:HH:MM-HH:MM"; null when the text is not a window (the launcher skips it). */
    static Window parseWindow(String text) {
        if (text == null) return null;
        String[] parts = text.trim().split(":", 2);
        if (parts.length != 2) return null;
        int days = 0;
        if (parts[0].equals("*")) {
            days = 0x7F;
        } else {
            if (parts[0].isEmpty() || parts[0].length() > 7) return null;
            for (char c : parts[0].toCharArray()) {
                if (c < '1' || c > '7') return null;
                days |= 1 << (c - '1');
            }
        }
        String[] times = parts[1].split("-", 2);
        if (times.length != 2) return null;
        int start = minuteOf(times[0]), end = minuteOf(times[1]);
        if (start < 0 || end < 0 || start == end) return null;
        return new Window(days, start, end);
    }

    private static int minuteOf(String hhmm) {
        String[] p = hhmm.trim().split(":", 2);
        if (p.length != 2 || p[0].length() != 2 || p[1].length() != 2) return -1;
        try {
            int h = Integer.parseInt(p[0]), m = Integer.parseInt(p[1]);
            return h >= 0 && h < 24 && m >= 0 && m < 60 ? h * 60 + m : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Windows from a ";"-joined string; entries that do not parse are skipped, never fatal. */
    static List<Window> parseWindows(String joined) {
        List<Window> out = new ArrayList<>();
        if (joined == null) return out;
        for (String entry : joined.split(";")) {
            Window w = parseWindow(entry);
            if (w != null && out.size() < MAX_WINDOWS) out.add(w);
        }
        return out;
    }

    static List<Window> parseWindows(List<String> entries) {
        List<Window> out = new ArrayList<>();
        if (entries == null) return out;
        for (String entry : entries) {
            Window w = parseWindow(entry);
            if (w != null && out.size() < MAX_WINDOWS) out.add(w);
        }
        return out;
    }

    /**
     * True when {@code minute} on {@code day} (1 = Monday .. 7 = Sunday) is inside a window.
     * A window whose end is before its start crosses midnight: its evening part belongs to its
     * start day and its early-morning part to the day before, so both are checked.
     */
    static boolean inWindow(List<Window> windows, int day, int minute) {
        for (Window w : windows) {
            boolean today = (w.days & (1 << (day - 1))) != 0;
            boolean yesterday = (w.days & (1 << ((day + 5) % 7))) != 0;
            if (w.end > w.start) {
                if (today && minute >= w.start && minute < w.end) return true;
            } else {
                if (today && minute >= w.start) return true;
                if (yesterday && minute < w.end) return true;
            }
        }
        return false;
    }

    /** The whole gate decision, pure: does opening this package need the PIN right now? */
    static boolean needsPin(boolean on, boolean lockedPkg, boolean lockLauncher,
                            boolean inWindow, boolean sessionUnlocked) {
        return on && (lockedPkg || lockLauncher) && !inWindow && !sessionUnlocked;
    }

    // ---- session and gate ----

    static boolean sessionUnlocked(long now) {
        return (sessionAt > 0 && now - sessionAt < SESSION_MS) || KidsProfile.recentlyUnlocked(now);
    }

    static void forgetSession() { sessionAt = 0; }

    static boolean needsPinNow(Context ctx, String pkg) {
        if (!on(ctx) || pkg == null || pkg.equals(ctx.getPackageName())) return false;
        LocalDateTime now = LocalDateTime.now();
        return needsPin(true, locked(ctx).contains(pkg), lockLauncher(ctx),
                inWindow(windows(ctx), now.getDayOfWeek().getValue(), now.getHour() * 60 + now.getMinute()),
                sessionUnlocked(System.currentTimeMillis()));
    }

    /**
     * Opens {@code proceed} now, or asks for the PIN first when this package is locked right now.
     * Without an Activity to ask on (a remote-key helper), a locked package simply does not open.
     */
    static void tryOpen(Context ctx, String pkg, Runnable proceed) {
        if (!needsPinNow(ctx, pkg)) { proceed.run(); return; }
        if (!(ctx instanceof Activity)) {
            Toast.makeText(ctx, R.string.mi5g_parental_locked_remote, Toast.LENGTH_LONG).show();
            return;
        }
        KidsProfile.askPin((Activity) ctx, ctx.getString(R.string.mi5g_parental_pin_ask),
                () -> { }, () -> { sessionAt = System.currentTimeMillis(); proceed.run(); });
    }

    /**
     * Called first in a settings screen's onCreate, after KidsProfile.guard: with parental control
     * on, asks for the PIN and closes the screen on a wrong PIN or Back, so it cannot be switched
     * off without the PIN. When the kids profile is also on its dialog already asked (same PIN),
     * so this stays out of the way instead of stacking a second dialog.
     */
    static void guardSettings(Activity a) {
        if (!on(a) || sessionUnlocked(System.currentTimeMillis())) return;
        if (KidsProfile.on(a)) return;
        KidsProfile.askPin(a, a.getString(R.string.mi5g_parental_pin_ask), a::finish,
                () -> sessionAt = System.currentTimeMillis());
    }

    /**
     * Imports the parental keys of a pushed config.json, once per distinct set of values: a phone
     * push takes effect, edits made on the TV afterwards stand until the phone sends new values,
     * and a theme without the keys changes nothing. Only the keys present are imported.
     */
    static void applyConfig(Context ctx, Boolean enabled, List<String> lockedApps,
                            List<String> schedule, Boolean lockLauncher) {
        if (enabled == null && lockedApps == null && schedule == null && lockLauncher == null) return;
        String sig = enabled + "|" + lockedApps + "|" + schedule + "|" + lockLauncher;
        SharedPreferences p = prefs(ctx);
        if (sig.equals(p.getString(CONFIG_SIG, null))) return;
        SharedPreferences.Editor e = p.edit().putString(CONFIG_SIG, sig);
        if (enabled != null) e.putBoolean(ON, enabled);
        if (lockedApps != null) e.putStringSet(LOCKED, new HashSet<>(lockedApps));
        if (lockLauncher != null) e.putBoolean(LOCK_LAUNCHER, lockLauncher);
        e.apply();
        if (schedule != null) setWindows(ctx, parseWindows(schedule));
        forgetSession();
    }
}
