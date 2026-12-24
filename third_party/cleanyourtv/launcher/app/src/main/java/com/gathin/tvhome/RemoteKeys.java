package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * Remote buttons that only the stock launcher answered, for InputKeyService and HomeKeyService: app_keys
 * (config.xml or a theme) maps a keycode to the app it opens, as "190:com.google.android.youtube.tv" or
 * "KEYCODE_BUTTON_3:com.google.android.youtube.tv". One map for both services; whichever filters the key first
 * consumes it.
 */
final class RemoteKeys {
    private RemoteKeys() { }

    /** keycode -> package, with key names resolved by Android. */
    static Map<Integer, String> parseAppKeys(String[] entries) {
        return parseAppKeys(Arrays.asList(entries), KeyEvent::keyCodeFromString);
    }

    static Map<Integer, String> parseAppKeys(Iterable<String> entries) {
        return parseAppKeys(entries, KeyEvent::keyCodeFromString);
    }

    /**
     * keycode -> package. The key is a number or a KEYCODE_ name (resolved by {@code names}; 0, KEYCODE_UNKNOWN,
     * means it isn't one). Entries without a colon, with an unknown key or with no package are skipped; for a
     * keycode listed twice the last entry wins.
     */
    static Map<Integer, String> parseAppKeys(Iterable<String> entries, ToIntFunction<String> names) {
        Map<Integer, String> keys = new HashMap<>();
        for (String entry : entries) {
            if (entry == null) continue;
            String[] parts = entry.split(":", 2);
            if (parts.length != 2 || parts[1].trim().isEmpty()) continue;
            String key = parts[0].trim();
            int code;
            if (key.matches("[0-9]{1,6}")) {
                code = Integer.parseInt(key);
            } else if (key.matches("KEYCODE_[A-Z0-9_]+")) {
                code = names.applyAsInt(key);   // keyCodeFromString takes digits only from API 29, names always
            } else {
                continue;
            }
            if (code > 0) keys.put(code, parts[1].trim());
        }
        return keys;
    }

    /**
     * Opens an app from a remote button: its TV entry if it has one, else its phone entry. A SecurityException (an
     * activity that isn't exported or needs a permission) is caught like a missing one, so the bound helper is not
     * killed (Mi5G 2.3, after CleanYourTV PR #3636, commit 4a78ec26, MIT, Copyright (c) 2026 Gathin).
     */
    static void launch(Context ctx, String pkg) {
        // Parental control: a remote button cannot ask for the PIN, so a locked app stays shut.
        if (ParentalControl.needsPinNow(ctx, pkg)) {
            android.widget.Toast.makeText(ctx, R.string.mi5g_parental_locked_remote, android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        Intent open = ctx.getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
        if (open == null) open = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
        if (open == null) return;
        try {
            ctx.startActivity(open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException ignored) {
        }
    }

    /** Channel Up or Down, for home_ignore_channel_keys (CleanYourTV / Mi5G 2.2). */
    static boolean isChannelKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_CHANNEL_UP || keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN;
    }

    /**
     * The foreground package after an accessibility event, or {@code current} when the event does
     * not name a new one. Transient system overlays (the volume bar, a toast window) must not
     * replace the app underneath, or a per-app rule would stop working after every volume press;
     * our own panels do count, so a rule scoped to another app stays off while a panel is up.
     */
    static String foregroundAfter(AccessibilityEvent event, String current) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return current;
        CharSequence pkg = event.getPackageName();
        if (pkg == null || pkg.length() == 0) return current;
        String name = pkg.toString();
        if (name.equals("android") || name.equals("com.android.systemui")) return current;
        return name;
    }

    /** Pause between the steps of a composite shortcut, so the first step can take the screen. */
    static final long STEP_MS = 400;

    /**
     * Runs one button-mapper action for whichever accessibility service caught the key, so
     * InputKeyService and HomeKeyService share one implementation. A composite runs its steps in
     * order, {@link #STEP_MS} apart. Global actions need the service; the rest are plain intents.
     * Nothing here may throw out of onKeyEvent, which would kill the bound helper.
     */
    static void run(AccessibilityService svc, String action, Handler handler) {
        if (action == null) return;
        java.util.List<String> steps = ButtonMap.steps(action);
        for (int i = 0; i < steps.size(); i++) {
            String step = steps.get(i);
            if (i == 0 || handler == null) runStep(svc, step);
            else handler.postDelayed(() -> runStep(svc, step), STEP_MS * i);
        }
    }

    private static void runStep(AccessibilityService svc, String action) {
        switch (action) {
            case "ignore": break;
            case "home": svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME); break;
            case "back": svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); break;
            case "recents": svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS); break;
            // Sleep now: lock the screen, which is how Android TV turns the panel off.
            case "sleep": svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN); break;
            case "quick_panel": QuickPanelActivity.open(svc); break;
            case "control_center": ControlCenterActivity.open(svc); break;
            case "mute": toggleMute(svc); break;
            case "screensaver": startScreensaver(svc); break;
            case "store": openStore(svc); break;
            case "settings": start(svc, new Intent(Settings.ACTION_SETTINGS)); break;
            case "inputs": start(svc, new Intent("com.android.tv.action.VIEW_INPUTS")); break;
            default:
                if (action.startsWith("app:")) launch(svc, action.substring(4));
                else if (action.startsWith("input:")) InputLauncher.open(svc, action.substring(6));
        }
    }

    private static void start(Context ctx, Intent intent) {
        try {
            ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException ignored) {
        }
    }

    /** Mutes or unmutes the media stream, with the TV's own volume bar as feedback. */
    static void toggleMute(Context ctx) {
        AudioManager audio = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (audio == null) return;
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE,
                AudioManager.FLAG_SHOW_UI);
    }

    /**
     * Held-volume repeat for the key-filtering helpers (issue #60): steps the suggested
     * stream, the same stream the volume keys themselves adjust, with the TV's volume bar.
     */
    static VolumeRepeat volumeRepeat(Context ctx) {
        Handler handler = new Handler(Looper.getMainLooper());
        return new VolumeRepeat(direction -> {
            AudioManager audio = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (audio != null) {
                audio.adjustSuggestedStreamVolume(direction, AudioManager.USE_DEFAULT_STREAM_TYPE,
                        AudioManager.FLAG_SHOW_UI);
            }
        }, new VolumeRepeat.Scheduler() {
            @Override public void postDelayed(Runnable runnable, long delayMs) {
                handler.postDelayed(runnable, delayMs);
            }
            @Override public void remove(Runnable runnable) {
                handler.removeCallbacks(runnable);
            }
        });
    }

    static boolean isMuted(Context ctx) {
        AudioManager audio = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        return audio != null && audio.isStreamMute(AudioManager.STREAM_MUSIC);
    }

    /** Starts the launcher's screensaver now (the same city dream the settings preview opens). */
    static void startScreensaver(Context ctx) {
        start(ctx, new Intent(ctx, CityDreamActivity.class));
    }

    /** The app store: its market category first (Google TV hides its tile), then its TV entry. */
    static boolean openStore(Context ctx) {
        Intent market = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MARKET)
                .setPackage("com.android.vending");
        Intent tv = ctx.getPackageManager().getLeanbackLaunchIntentForPackage("com.android.vending");
        Intent open = ctx.getPackageManager().resolveActivity(market, 0) != null ? market : tv;
        if (open == null) return false;
        start(ctx, open);
        return true;
    }
}
