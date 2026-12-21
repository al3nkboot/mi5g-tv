package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The button mapper's key handling, shared by InputKeyService (the usual runner) and HomeKeyService
 * (only while InputKeyService is not running, so a setup with just the Home helper still gets its
 * mapped buttons, and the two never fire the same press twice).
 *
 * <p>Per-app rules: the foreground package is tracked from window-state events. A button whose only
 * rules belong to another app is not consumed at all, so the foreground app receives it untouched.
 * The action is resolved again at the moment it fires, against the app then in the foreground, so a
 * scoped rule cannot fire after its app has left the screen.
 */
final class MappedKeys {
    private ButtonMap.Rules rules = new ButtonMap.Rules(new java.util.TreeMap<>(), new java.util.TreeMap<>());
    private final Map<Integer, PressPattern> patterns = new HashMap<>();
    private final Set<Integer> consumed = new HashSet<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String foreground;

    void reload(Context ctx) {
        rules = ButtonMap.loadRules(ctx);
        patterns.clear();
        consumed.clear();
        handler.removeCallbacksAndMessages(null);
    }

    void onAccessibilityEvent(AccessibilityEvent event) {
        foreground = RemoteKeys.foregroundAfter(event, foreground);
    }

    /** True when the key was ours (and consumed); false lets it reach the foreground app. */
    boolean onKeyEvent(AccessibilityService svc, KeyEvent event) {
        int code = event.getKeyCode();
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            Map<String, String> live = ButtonMap.effective(rules, code, foreground);
            if (live.isEmpty()) return false;   // no global rule, and none for this app: not ours
            consumed.add(code);
            handle(svc, event, live);
            return true;
        }
        if (event.getAction() != KeyEvent.ACTION_UP || !consumed.remove(code)) return false;
        handle(svc, event, ButtonMap.effective(rules, code, foreground));
        return true;
    }

    private void handle(AccessibilityService svc, KeyEvent event, Map<String, String> live) {
        int code = event.getKeyCode();
        long now = SystemClock.uptimeMillis();
        // Only single press mapped: fire on release without waiting for a possible second press.
        boolean onlySingle = live.size() == 1 && live.containsKey("1");
        PressPattern p = patterns.computeIfAbsent(code, c -> new PressPattern());
        int r;
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            r = onlySingle ? PressPattern.NONE : p.down(now, event.getRepeatCount());
        } else {
            if (event.isCanceled()) return;
            r = onlySingle ? PressPattern.SINGLE : p.up(now);
            long at = p.deadline();
            if (r == PressPattern.NONE && at > 0) {
                handler.postAtTime(() -> fire(svc, code, p.timeout(SystemClock.uptimeMillis())), code, at);
            }
        }
        fire(svc, code, r);
    }

    private void fire(AccessibilityService svc, int code, int pattern) {
        if (pattern == PressPattern.NONE) return;
        String action = ButtonMap.resolve(rules, code, PressPattern.suffix(pattern), foreground);
        RemoteKeys.run(svc, action, handler);
    }
}
