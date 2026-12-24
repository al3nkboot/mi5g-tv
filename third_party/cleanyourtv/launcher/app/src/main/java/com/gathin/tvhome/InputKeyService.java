package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import java.util.Collections;
import java.util.Map;

/**
 * Maps the remote's Input button to the system input switcher, from any app. Remotes such as the Chromecast voice
 * remote send KEYCODE_TV for it, others (KTC and Kalley Realtek Google TV remotes) KEYCODE_TV_INPUT; on Google TV
 * the stock launcher handles both, so with the stock launcher disabled the button does nothing. Buttons listed in
 * input_key_keycodes (config.xml or a theme) open the input switcher the same way, and app_keys start an app (a
 * YouTube button that only the stock launcher answered). Every other key passes through untouched.
 * Opt-in: INPUT_KEY_SERVICE=1 build-and-install.sh (or -InputKeyService on Windows) enables it.
 */
public class InputKeyService extends AccessibilityService {

    private static final String ACTION_VIEW_INPUTS = "com.android.tv.action.VIEW_INPUTS";

    private int[] inputKeycodes = new int[0];
    private Map<Integer, String> appKeys = Collections.emptyMap();
    // Button mapper: global and per-app rules from ButtonMap; reloaded on every connect and save.
    static InputKeyService instance;
    private final MappedKeys mapped = new MappedKeys();
    // Issue #60: some firmware drops volume auto-repeat while this service filters keys.
    private VolumeRepeat volumeRepeat;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        // From config.xml or a theme's config.json; theme.sh rebinds this service after a push.
        Config config = Config.load(this);
        inputKeycodes = config.inputKeycodes;
        appKeys = RemoteKeys.parseAppKeys(config.appKeys);
        instance = this;
        volumeRepeat = RemoteKeys.volumeRepeat(this);
        reloadMap();
        CecSwitch.register(this);   // Mi5G 2.3: this helper stays bound, so it hears One Touch Play outside Home too
        // Item 17: this service stays bound across app switches, so it is where the wake is heard.
        if (screenOn == null) {
            screenOn = new android.content.BroadcastReceiver() {
                @Override public void onReceive(android.content.Context c, Intent i) { WakeTarget.onScreenOn(c); }
            };
            registerReceiver(screenOn, new android.content.IntentFilter(Intent.ACTION_SCREEN_ON));
        }
    }

    private android.content.BroadcastReceiver screenOn;

    void reloadMap() { mapped.reload(this); }

    static void reloadIfRunning() { if (instance != null) instance.reloadMap(); }

    @Override
    public boolean onUnbind(Intent intent) {
        if (instance == this) instance = null;
        if (volumeRepeat != null) volumeRepeat.stop();
        if (screenOn != null) { unregisterReceiver(screenOn); screenOn = null; }
        return super.onUnbind(intent);
    }

    private boolean isInputKey(int keyCode) {
        if (keyCode == KeyEvent.KEYCODE_TV || keyCode == KeyEvent.KEYCODE_TV_INPUT) return true;
        for (int code : inputKeycodes) if (keyCode == code) return true;
        return false;
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (mapped.onKeyEvent(this, event)) {
            if (volumeRepeat != null && VolumeRepeat.directionFor(event.getKeyCode()) != 0) volumeRepeat.stop();
            return true;
        }
        String app = appKeys.get(event.getKeyCode());
        if (app == null && !isInputKey(event.getKeyCode())) {
            // Unhandled volume keys still pass through; VolumeRepeat only replaces the
            // auto-repeat some firmware drops while this service filters keys (issue #60).
            if (volumeRepeat != null) volumeRepeat.onKeyEvent(event);
            return false;
        }
        if (volumeRepeat != null && VolumeRepeat.directionFor(event.getKeyCode()) != 0) volumeRepeat.stop();
        if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
            if (app != null) {
                RemoteKeys.launch(this, app);
            } else {
                try {
                    startActivity(new Intent(ACTION_VIEW_INPUTS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (ActivityNotFoundException | SecurityException ignored) {
                }
            }
        }
        return true;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        mapped.onAccessibilityEvent(event);   // tracks the foreground app for per-app rules
    }

    @Override
    public void onInterrupt() {
    }
}
