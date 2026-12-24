package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import java.util.Collections;
import java.util.Map;

/**
 * Sends the remote's Home button to this launcher on remotes that emit KEYCODE_ALL_APPS for Home
 * (Xiaomi sticks and boxes). Android TV 9 routes that key only to the system-image launcher, so once
 * the stock launcher is disabled the button does nothing. Every other key passes through untouched.
 *
 * Enable over adb:
 *   settings put secure enabled_accessibility_services com.gathin.tvhome/.HomeKeyService
 *   settings put secure accessibility_enabled 1
 */
public class HomeKeyService extends AccessibilityService {

    /** Remote buttons that should open Settings (config.xml, settings_key_scancodes and settings_key_keycodes). */
    private int[] settingsScancodes = new int[0];
    private int[] settingsKeycodes = new int[0];
    private boolean settingsPanel;
    /** app_keys, the same map InputKeyService reads, for setups that run only this service. */
    private Map<Integer, String> appKeys = Collections.emptyMap();
    /**
     * Button-mapper rules, run here only while InputKeyService is not running: a setup with just
     * this helper still gets its mapped buttons (global and per-app), and with both services on
     * InputKeyService alone fires them, never both.
     */
    static HomeKeyService instance;
    private final MappedKeys mapped = new MappedKeys();
    // Issue #60: same dropped volume auto-repeat as InputKeyService; runs here only
    // while that service is not running, so the two never step together.
    private VolumeRepeat volumeRepeat;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        settingsScancodes = getResources().getIntArray(R.array.settings_key_scancodes);
        // Keycodes and the panel choice can also come from a theme; theme.sh restarts this service.
        Config config = Config.load(this);
        settingsKeycodes = config.settingsKeycodes;
        settingsPanel = config.settingsKeyPanel;
        appKeys = RemoteKeys.parseAppKeys(config.appKeys);
        instance = this;
        volumeRepeat = RemoteKeys.volumeRepeat(this);
        mapped.reload(this);
    }

    static void reloadIfRunning() { if (instance != null) instance.mapped.reload(instance); }

    @Override
    public boolean onUnbind(Intent intent) {
        if (instance == this) instance = null;
        if (volumeRepeat != null) volumeRepeat.stop();
        return super.onUnbind(intent);
    }

    private boolean isSettingsKey(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_SETTINGS) return true;
        for (int code : settingsScancodes) if (event.getScanCode() == code) return true;
        for (int code : settingsKeycodes) if (event.getKeyCode() == code) return true;
        return false;
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (InputKeyService.instance == null && mapped.onKeyEvent(this, event)) {
            if (volumeRepeat != null && VolumeRepeat.directionFor(event.getKeyCode()) != 0) volumeRepeat.stop();
            return true;
        }
        // The stock launcher handled the remote's Settings button; with it disabled the button does nothing.
        if (isSettingsKey(event)) {
            if (volumeRepeat != null && VolumeRepeat.directionFor(event.getKeyCode()) != 0) volumeRepeat.stop();
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                Intent open = settingsPanel ? new Intent(this, QuickSettingsActivity.class)
                        : new Intent(Settings.ACTION_SETTINGS);
                int flags = Intent.FLAG_ACTIVITY_NEW_TASK;
                if (!settingsPanel && LauncherSwitches.settingsKeyClearTask(this)) {
                    flags |= Intent.FLAG_ACTIVITY_CLEAR_TASK;
                }
                startSafely(open.addFlags(flags));
            }
            return true;
        }
        String app = appKeys.get(event.getKeyCode());
        if (app != null) {
            if (volumeRepeat != null && VolumeRepeat.directionFor(event.getKeyCode()) != 0) volumeRepeat.stop();
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) RemoteKeys.launch(this, app);
            return true;
        }
        if (event.getKeyCode() != KeyEvent.KEYCODE_ALL_APPS) {
            if (InputKeyService.instance == null && volumeRepeat != null) volumeRepeat.onKeyEvent(event);
            return false;
        }
        if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
            Intent home = new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .setPackage(getPackageName())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startSafely(home);
        }
        return true;
    }

    /**
     * Mi5G 2.3: a target that can't start (not exported, refused, gone) must not throw out of onKeyEvent, which kills
     * this helper until the next boot. After CleanYourTV PR #3636 (commit 4a78ec26), MIT, Copyright (c) 2026 Gathin.
     */
    private void startSafely(Intent intent) {
        try {
            startActivity(intent);
        } catch (android.content.ActivityNotFoundException | SecurityException ignored) {
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        mapped.onAccessibilityEvent(event);   // tracks the foreground app for per-app rules
    }

    @Override
    public void onInterrupt() {
    }
}
