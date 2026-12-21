package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mi5G v3 home customization (Projectivy bar): icon pack, custom category rows, wallpaper
 * brightness/blur and a boot target. Pure logic only, so plain JVM tests cover it.
 *
 * Storage: on-TV choices live in the {@code launcher_settings} SharedPreferences (Config.SETTINGS_NAME)
 * under the KEY_* names and survive reboot. The same values are read from the theme overlay
 * {@code config.json} (icon_pack, categories, wallpaper_brightness, wallpaper_blur, boot_target);
 * that file is the one the app's settings export carries nested (core/backup SettingsExport,
 * unknown keys carried as-is). Every on-TV edit is mirrored into config.json as well
 * (Config.mirrorCustomize, category rows included), so exported/imported settings actually keep
 * these choices. A prefs choice wins over config.json; "follow theme" clears both. @Midroid5G
 */
final class Customize {
    static final String KEY_ICON_PACK = "mi5g_icon_pack";
    static final String KEY_BRIGHTNESS = "mi5g_wallpaper_brightness";
    static final String KEY_BLUR = "mi5g_wallpaper_blur";
    static final String KEY_BOOT_TARGET = "mi5g_boot_target";
    static final String KEY_CATEGORIES = "mi5g_categories";

    static final int MAX_CATEGORIES = 8, MAX_APPS_PER_CATEGORY = 24;
    static final int MIN_BRIGHTNESS = -50, MAX_BRIGHTNESS = 50, MAX_BLUR = 25;
    /** Lite mode caps blur so a weak GPU only ever upscales a small bitmap. */
    static final int LITE_MAX_BLUR = 6;

    private Customize() {}

    // Same rules as HomeLayout's validators, kept local so this class stays pure JVM
    // (HomeLayout pulls in org.json/Android, which plain unit tests cannot load).
    static boolean validPackage(String p) {
        return p != null && p.length() <= 255
                && p.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+");
    }

    static boolean validId(String id) {
        return id != null && id.length() <= 200 && id.matches("[A-Za-z0-9._:/-]+");
    }

    static String cleanName(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isISOControl(c) || (c >= '\u202A' && c <= '\u202E')
                    || (c >= '\u2066' && c <= '\u2069') || c == '\u2028' || c == '\u2029') continue;
            sb.append(c);
        }
        String t = sb.toString().trim();
        return t.length() > 40 ? t.substring(0, 40) : t;
    }

    // ---- wallpaper filters ---------------------------------------------------------------------

    static int clampBrightness(int v) { return Math.max(MIN_BRIGHTNESS, Math.min(MAX_BRIGHTNESS, v)); }

    static int clampBlur(int v) { return Math.max(0, Math.min(MAX_BLUR, v)); }

    /** Blur actually applied: capped in Lite, never negative. */
    static int effectiveBlur(int blur, boolean lite) {
        return Math.min(clampBlur(blur), lite ? LITE_MAX_BLUR : MAX_BLUR);
    }

    /** Downscale factor for the one-time blur: radius 25 -> 1/13 of the decoded size. */
    static int blurDivisor(int effectiveBlur) { return effectiveBlur <= 0 ? 1 : 1 + effectiveBlur / 2; }

    /** Colour-matrix scale for brightness -50..50 (0 = unchanged). */
    static float brightnessScale(int brightness) { return 1f + clampBrightness(brightness) / 100f; }

    // ---- icon pack resolution --------------------------------------------------------------------

    /**
     * Drawable names to try in the pack for one app, best first: the appfilter mapping for the
     * exact component, then banner_/icon_ names built from the package, then the bare package.
     * An empty list means "keep the app's own art" (no pack chosen or a bad package).
     */
    static List<String> iconCandidates(String pack, String pkg, String cls, Map<String, String> appfilter) {
        if (pack == null || pack.isEmpty() || !validPackage(pkg)) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        if (appfilter != null && cls != null) {
            String mapped = appfilter.get(pkg + "/" + cls);
            if (mapped == null && cls.startsWith(pkg)) mapped = appfilter.get(pkg + "/" + cls.substring(pkg.length()));
            if (mapped != null && !mapped.isEmpty()) out.add(mapped);
        }
        String flat = pkg.replace('.', '_');
        out.add("icon_" + flat);
        out.add(flat);
        return out;
    }

    /** Banner-set drawable names for one app in the pack, best first. */
    static List<String> bannerCandidates(String pack, String pkg) {
        if (pack == null || pack.isEmpty() || !validPackage(pkg)) return Collections.emptyList();
        String flat = pkg.replace('.', '_');
        List<String> out = new ArrayList<>();
        out.add("banner_" + flat);
        out.add(flat + "_banner");
        return out;
    }

    private static final Pattern APPFILTER_ITEM = Pattern.compile(
            "<item\\s+[^>]*component=\"ComponentInfo\\{([^}/]+)/([^}]+)\\}\"[^>]*drawable=\"([^\"]+)\"");

    /** Parses an icon pack's appfilter.xml text into "pkg/class" -> drawable. Never throws. */
    static Map<String, String> parseAppfilter(String xml) {
        Map<String, String> out = new LinkedHashMap<>();
        if (xml == null) return out;
        Matcher m = APPFILTER_ITEM.matcher(xml);
        while (m.find() && out.size() < 20000) {
            String pkg = m.group(1).trim(), cls = m.group(2).trim(), drawable = m.group(3).trim();
            if (validPackage(pkg) && !cls.isEmpty() && drawable.matches("[A-Za-z0-9_]+")) {
                out.put(pkg + "/" + cls, drawable);
            }
        }
        return out;
    }

    // ---- custom categories / rows ----------------------------------------------------------------

    static final class Category {
        final String name;
        final List<String> apps;   // package names, in row order
        Category(String name, List<String> apps) {
            this.name = name;
            this.apps = Collections.unmodifiableList(new ArrayList<>(apps));
        }
    }

    /**
     * Keeps only valid categories: cleaned non-empty name, valid packages, no app twice in one
     * category (an app may sit in several categories, unlike folders), capped counts. Order kept.
     */
    static List<Category> sanitize(List<Category> raw) {
        List<Category> out = new ArrayList<>();
        if (raw == null) return out;
        for (Category c : raw) {
            if (c == null || out.size() >= MAX_CATEGORIES) continue;
            String name = cleanName(c.name).replace('\t', ' ').replace('\n', ' ').trim();
            if (name.isEmpty()) continue;
            List<String> apps = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (String p : c.apps) {
                if (apps.size() >= MAX_APPS_PER_CATEGORY) break;
                if (validPackage(p) && seen.add(p)) apps.add(p);
            }
            if (!apps.isEmpty()) out.add(new Category(name, apps));
        }
        return out;
    }

    /** One category per line: {@code name<TAB>pkg,pkg,...}. The prefs/export string form. */
    static String encodeCategories(List<Category> categories) {
        StringBuilder sb = new StringBuilder();
        for (Category c : sanitize(categories)) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(c.name).append('\t');
            for (int i = 0; i < c.apps.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(c.apps.get(i));
            }
        }
        return sb.toString();
    }

    static List<Category> decodeCategories(String encoded) {
        List<Category> raw = new ArrayList<>();
        if (encoded != null) {
            for (String line : encoded.split("\n")) {
                int tab = line.indexOf('\t');
                if (tab <= 0) continue;
                List<String> apps = new ArrayList<>();
                for (String p : line.substring(tab + 1).split(",")) apps.add(p.trim());
                raw.add(new Category(line.substring(0, tab), apps));
            }
        }
        return sanitize(raw);
    }

    // ---- boot target -------------------------------------------------------------------------------

    enum BootAction { NONE, HOME, APP, INPUT }

    /** A boot target as stored: "" (Home), "app:<pkg>" or "input:<tv input id>" (WakeTarget's shape). */
    static String cleanBootTarget(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        if (t.startsWith("app:") && validPackage(t.substring(4))) return t;
        if (t.startsWith("input:") && validId(t.substring(6))) return t;
        return "";
    }

    /**
     * What BootReceiver should open. Only a real boot/quick-boot may launch the chosen app/input;
     * a package replacement never does. A missing app/input falls back to the old Home behaviour.
     */
    static BootAction bootDecision(String target, boolean bootEvent, boolean homeWanted,
                                   boolean appInstalled, boolean inputKnown) {
        String t = cleanBootTarget(target);
        if (bootEvent && t.startsWith("app:") && appInstalled) return BootAction.APP;
        if (bootEvent && t.startsWith("input:") && inputKnown) return BootAction.INPUT;
        return homeWanted ? BootAction.HOME : BootAction.NONE;
    }

    // ---- whole-settings round trip (export string form, also the test surface) ---------------------

    static String encodeSettings(String iconPack, int brightness, int blur, String bootTarget,
                                 List<Category> categories) {
        return KEY_ICON_PACK + "=" + (iconPack == null ? "" : iconPack) + "\n"
                + KEY_BRIGHTNESS + "=" + clampBrightness(brightness) + "\n"
                + KEY_BLUR + "=" + clampBlur(blur) + "\n"
                + KEY_BOOT_TARGET + "=" + cleanBootTarget(bootTarget) + "\n"
                + KEY_CATEGORIES + "=" + encodeCategories(categories).replace("\n", "\\n");
    }

    /** Lenient inverse of encodeSettings: unknown or bad lines are ignored, defaults stay. */
    static Map<String, String> decodeSettings(String encoded) {
        Map<String, String> out = new LinkedHashMap<>();
        out.put(KEY_ICON_PACK, "");
        out.put(KEY_BRIGHTNESS, "0");
        out.put(KEY_BLUR, "0");
        out.put(KEY_BOOT_TARGET, "");
        out.put(KEY_CATEGORIES, "");
        if (encoded == null) return out;
        for (String line : encoded.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq), v = line.substring(eq + 1);
            switch (k) {
                case KEY_ICON_PACK: out.put(k, validPackage(v) ? v : ""); break;
                case KEY_BRIGHTNESS: out.put(k, String.valueOf(clampBrightness(parseInt(v)))); break;
                case KEY_BLUR: out.put(k, String.valueOf(clampBlur(parseInt(v)))); break;
                case KEY_BOOT_TARGET: out.put(k, cleanBootTarget(v)); break;
                case KEY_CATEGORIES:
                    out.put(k, encodeCategories(decodeCategories(v.replace("\\n", "\n")))); break;
                default: break;
            }
        }
        return out;
    }

    private static int parseInt(String v) {
        try { return Integer.parseInt(v.trim()); } catch (Exception e) { return 0; }
    }
}
