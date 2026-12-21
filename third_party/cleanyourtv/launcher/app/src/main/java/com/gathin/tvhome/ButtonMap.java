package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Mi5G button mapper storage, in the launcher's settings.
 *
 * <p>Global rules (the original format, kept byte-for-byte so existing customisations survive the
 * upgrade): {@code "map.<keycode>.<1|2|3|H>"} = action.
 *
 * <p>Per-app rules: {@code "appmap.<package>.<keycode>.<1|2|3|H>"} = action. The package itself
 * contains dots, so it is parsed from the end: the last two segments are the keycode and the press
 * suffix and everything between the prefix and them is the package. A per-app rule fires only while
 * that app is in the foreground, and wins over a global rule for the same button and press.
 *
 * <p>Actions: {@code "app:<package>"}, {@code "input:<id>"} (a specific HDMI/input), the fixed
 * actions in {@link #FIXED_ACTIONS}, and a composite shortcut {@code "seq:<action>+<action>[+...]"}
 * of 2-4 non-composite actions run in order.
 */
final class ButtonMap {
    static final String PREFS = "button_map";
    static final String[] FIXED_ACTIONS = {"quick_panel", "control_center", "settings", "home", "back",
            "recents", "inputs", "mute", "sleep", "screensaver", "store", "ignore"};
    static final int MAX_SEQ = 4;

    private static final String PACKAGE = "[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+";

    /** All rules: global, plus per-app keyed by the foreground package they belong to. */
    static final class Rules {
        final Map<Integer, Map<String, String>> global;
        final Map<String, Map<Integer, Map<String, String>>> perApp;

        Rules(Map<Integer, Map<String, String>> global,
              Map<String, Map<Integer, Map<String, String>>> perApp) {
            this.global = global;
            this.perApp = perApp;
        }

        boolean isEmpty() { return global.isEmpty() && perApp.isEmpty(); }
    }

    static String key(int keyCode, int pattern) { return key(null, keyCode, pattern); }

    static String key(String scopePackage, int keyCode, int pattern) {
        return scopePackage == null
                ? "map." + keyCode + "." + PressPattern.suffix(pattern)
                : "appmap." + scopePackage + "." + keyCode + "." + PressPattern.suffix(pattern);
    }

    /** Parses a stored action; null when it is not one this version knows (ignored, never run). */
    static String validAction(String a) {
        if (a == null) return null;
        if (a.startsWith("seq:")) {
            String[] parts = a.substring(4).split("\\+", -1);
            if (parts.length < 2 || parts.length > MAX_SEQ) return null;
            for (String part : parts) {
                // No nested composites, and a step that does nothing is a mistake, not a step.
                if (part.startsWith("seq:") || "ignore".equals(part) || validAction(part) == null) return null;
            }
            return a;
        }
        if (a.startsWith("input:")) return HomeLayout.validId(a.substring(6)) ? a : null;
        if (a.startsWith("app:")) return a.substring(4).matches(PACKAGE) ? a : null;
        for (String f : FIXED_ACTIONS) if (f.equals(a)) return a;
        return null;
    }

    /** Whether an action may be one step of a composite: never "ignore" (a no-op step would
     *  invalidate the whole shortcut) and never a composite itself. The step picker offers only
     *  these, so a rule can never be silently lost to an invalid step. */
    static boolean isCompositeStep(String a) {
        return a != null && !"ignore".equals(a) && !a.startsWith("seq:") && validAction(a) != null;
    }

    /** The steps of a composite action, or a single-element list for a plain one. */
    static List<String> steps(String action) {
        if (action == null) return Collections.emptyList();
        if (!action.startsWith("seq:")) return Collections.singletonList(action);
        List<String> out = new ArrayList<>();
        Collections.addAll(out, action.substring(4).split("\\+", -1));
        return out;
    }

    /** Global rules only: keycode -> pattern suffix -> action. The original parse, unchanged. */
    static Map<Integer, Map<String, String>> parse(Map<String, ?> all) {
        Map<Integer, Map<String, String>> out = new TreeMap<>();
        for (Map.Entry<String, ?> e : all.entrySet()) {
            String[] p = e.getKey().split("\\.");
            if (p.length != 3 || !"map".equals(p[0]) || !(e.getValue() instanceof String)) continue;
            int code = keyCode(p[1]);
            String action = validAction((String) e.getValue());
            if (code <= 0 || action == null || !p[2].matches("[123H]")) continue;
            out.computeIfAbsent(code, c -> new TreeMap<>()).put(p[2], action);
        }
        return out;
    }

    /** Global and per-app rules together. Unknown or malformed entries are skipped, never run. */
    static Rules parseRules(Map<String, ?> all) {
        Map<String, Map<Integer, Map<String, String>>> perApp = new TreeMap<>();
        for (Map.Entry<String, ?> e : all.entrySet()) {
            String k = e.getKey();
            if (!k.startsWith("appmap.") || !(e.getValue() instanceof String)) continue;
            String[] p = k.substring("appmap.".length()).split("\\.");
            if (p.length < 4) continue;   // package (2+ segments) + keycode + suffix
            String suffix = p[p.length - 1];
            int code = keyCode(p[p.length - 2]);
            StringBuilder pkg = new StringBuilder(p[0]);
            for (int i = 1; i < p.length - 2; i++) pkg.append('.').append(p[i]);
            String action = validAction((String) e.getValue());
            if (code <= 0 || action == null || !suffix.matches("[123H]")
                    || !pkg.toString().matches(PACKAGE)) continue;
            perApp.computeIfAbsent(pkg.toString(), x -> new TreeMap<>())
                    .computeIfAbsent(code, c -> new TreeMap<>()).put(suffix, action);
        }
        return new Rules(parse(all), perApp);
    }

    private static int keyCode(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException x) { return -1; }
    }

    /**
     * The action for one press while {@code foreground} is on screen: the foreground app's own rule
     * first, then the global one. A rule scoped to another app never resolves here, so it cannot
     * fire outside its app. {@code foreground} may be null (not known yet): global rules only.
     */
    static String resolve(Rules rules, int keyCode, String suffix, String foreground) {
        if (foreground != null) {
            Map<Integer, Map<String, String>> scoped = rules.perApp.get(foreground);
            String action = scoped == null ? null : get(scoped.get(keyCode), suffix);
            if (action != null) return action;
        }
        return get(rules.global.get(keyCode), suffix);
    }

    /**
     * Every press of one button that is live while {@code foreground} is on screen (global merged
     * with that app's rules, the app's winning). Empty means the button is not ours right now and
     * the key must pass through to the foreground app untouched.
     */
    static Map<String, String> effective(Rules rules, int keyCode, String foreground) {
        Map<String, String> out = new TreeMap<>();
        Map<String, String> global = rules.global.get(keyCode);
        if (global != null) out.putAll(global);
        if (foreground != null) {
            Map<Integer, Map<String, String>> scoped = rules.perApp.get(foreground);
            Map<String, String> mine = scoped == null ? null : scoped.get(keyCode);
            if (mine != null) out.putAll(mine);
        }
        return out;
    }

    private static String get(Map<String, String> byPattern, String suffix) {
        return byPattern == null ? null : byPattern.get(suffix);
    }

    static SharedPreferences prefs(Context ctx) { return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static Map<Integer, Map<String, String>> load(Context ctx) { return parse(prefs(ctx).getAll()); }

    static Rules loadRules(Context ctx) { return parseRules(prefs(ctx).getAll()); }

    static void put(Context ctx, int keyCode, int pattern, String action) {
        put(ctx, null, keyCode, pattern, action);
    }

    /** Saves one rule; {@code scopePackage} null is a global rule. A null action removes the rule.
     *  An action this version cannot run is refused, keeping any existing rule instead of
     *  storing a value the parser would silently drop. */
    static void put(Context ctx, String scopePackage, int keyCode, int pattern, String action) {
        if (action != null && validAction(action) == null) return;
        SharedPreferences.Editor e = prefs(ctx).edit();
        if (action == null) e.remove(key(scopePackage, keyCode, pattern));
        else e.putString(key(scopePackage, keyCode, pattern), action);
        e.apply();
    }

    static List<Integer> keys(Map<Integer, Map<String, String>> map) { return new ArrayList<>(map.keySet()); }
}
