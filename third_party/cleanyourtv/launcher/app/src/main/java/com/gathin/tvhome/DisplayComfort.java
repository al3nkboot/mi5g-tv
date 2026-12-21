package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.Settings;
import android.view.Display;
import android.view.WindowManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Mi5G 3.0 display &amp; comfort (Grok task 3): display-mode/AFR choice and the night layer's
 * settings, stored in launcher_settings like the other Mi5G switches. A normal app cannot
 * switch the whole TV's mode — preferredDisplayModeId is a per-window request — so the choice
 * applies to the launcher's own windows (Home panels) and the panel says so; the TV-wide
 * picture settings stay one row away (PictureSettings). Every read is guarded: firmware that
 * reports no modes or refuses the overlay yields an explicit reason, never a crash.
 */
final class DisplayComfort {
    static final String MODE_KEY = "mi5g_comfort_mode_id";       // 0 = system default
    static final String AFR_KEY = "mi5g_comfort_afr";
    static final String NIGHT_ON_KEY = "mi5g_comfort_night_on";
    static final String NIGHT_DIM_KEY = "mi5g_comfort_night_dim";
    static final String NIGHT_WARMTH_KEY = "mi5g_comfort_night_warmth";
    static final int[] DIM_STEPS = {0, 20, 40, 60, 80};
    static final int[] WARMTH_STEPS = {0, 25, 50, 75, 100};

    private DisplayComfort() {}

    private static SharedPreferences prefs(Context ctx) { return LauncherSwitches.prefs(ctx); }

    /** The modes the system reports for the TV display, tidied; empty when unreadable. */
    static List<ComfortLogic.Mode> modes(Context ctx) {
        List<ComfortLogic.Mode> raw = new ArrayList<>();
        try {
            WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            Display d = wm == null ? null : wm.getDefaultDisplay();
            if (d != null) for (Display.Mode m : d.getSupportedModes())
                raw.add(new ComfortLogic.Mode(m.getModeId(), m.getPhysicalWidth(),
                        m.getPhysicalHeight(), m.getRefreshRate()));
        } catch (RuntimeException ignored) {
            // firmware without a readable mode list: the panel shows the no-modes reason
        }
        return ComfortLogic.tidy(raw);
    }

    /** The mode the display is in now, or null when unreadable. */
    static ComfortLogic.Mode current(Context ctx) {
        try {
            WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            Display d = wm == null ? null : wm.getDefaultDisplay();
            if (d == null) return null;
            Display.Mode m = d.getMode();
            return new ComfortLogic.Mode(m.getModeId(), m.getPhysicalWidth(),
                    m.getPhysicalHeight(), m.getRefreshRate());
        } catch (RuntimeException e) {
            return null;
        }
    }

    static String label(ComfortLogic.Mode m) {
        String hz = Math.abs(m.hz - Math.round(m.hz)) < 0.01f
                ? String.valueOf(Math.round(m.hz))
                : String.format(Locale.ROOT, "%.2f", m.hz);
        return m.width + "×" + m.height + " · " + hz + " Hz";
    }

    static boolean afr(Context ctx) { return prefs(ctx).getBoolean(AFR_KEY, false); }
    static void setAfr(Context ctx, boolean on) { prefs(ctx).edit().putBoolean(AFR_KEY, on).apply(); }

    static int selectedModeId(Context ctx) { return prefs(ctx).getInt(MODE_KEY, 0); }
    static void setSelectedModeId(Context ctx, int id) { prefs(ctx).edit().putInt(MODE_KEY, id).apply(); }

    /**
     * The mode the launcher windows should request: the AFR pick when AFR is on, else the
     * chosen mode while the system still offers it. Null = leave the system default.
     */
    static ComfortLogic.Mode wanted(Context ctx) {
        List<ComfortLogic.Mode> modes = modes(ctx);
        if (modes.size() < 2) return null;
        if (afr(ctx)) {
            ComfortLogic.Mode cur = current(ctx);
            return cur == null ? null : ComfortLogic.afrPick(modes, cur.width, cur.height);
        }
        int id = selectedModeId(ctx);
        for (ComfortLogic.Mode m : modes) if (m.id == id) return m;
        return null;
    }

    /** Applies the wanted mode to one launcher window; returns what was applied, or null. */
    static ComfortLogic.Mode applyToWindow(Activity a) {
        ComfortLogic.Mode want = wanted(a);
        if (want == null) return null;
        try {
            WindowManager.LayoutParams lp = a.getWindow().getAttributes();
            lp.preferredDisplayModeId = want.id;
            lp.preferredRefreshRate = want.hz;
            a.getWindow().setAttributes(lp);
            return want;
        } catch (RuntimeException e) {
            return null;   // the system refused the request; the panel keeps the default
        }
    }

    // ---- night layer ----

    static boolean nightOn(Context ctx) { return prefs(ctx).getBoolean(NIGHT_ON_KEY, false); }
    static int nightDim(Context ctx) { return ComfortLogic.clampPercent(prefs(ctx).getInt(NIGHT_DIM_KEY, 40)); }
    static int nightWarmth(Context ctx) { return ComfortLogic.clampPercent(prefs(ctx).getInt(NIGHT_WARMTH_KEY, 50)); }

    static void setNight(Context ctx, boolean on, int dim, int warmth) {
        prefs(ctx).edit().putBoolean(NIGHT_ON_KEY, on)
                .putInt(NIGHT_DIM_KEY, ComfortLogic.clampPercent(dim))
                .putInt(NIGHT_WARMTH_KEY, ComfortLogic.clampPercent(warmth)).apply();
    }

    static boolean canOverlay(Context ctx) {
        try {
            return Settings.canDrawOverlays(ctx);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The system screen where the owner grants "display over other apps" to the launcher. */
    static Intent overlayGrantIntent(Context ctx) {
        return new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + ctx.getPackageName()));
    }

    /**
     * Starts, updates or stops the night layer to match the saved settings. Safe to call from
     * any panel opening (that is also how it returns after a reboot: BootReceiver is outside
     * this task's units, so nothing restarts it until a Mi5G panel opens).
     */
    static void syncNight(Context ctx) {
        Context app = ctx.getApplicationContext();
        Intent i = new Intent(app, NightOverlayService.class);
        try {
            if (nightOn(app) && canOverlay(app)
                    && ComfortLogic.nightArgb(nightDim(app), nightWarmth(app)) != 0)
                app.startForegroundService(i);
            else app.stopService(i);
        } catch (RuntimeException ignored) {
            // a start refused from the background: the next panel opening tries again
        }
    }
}
