package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Mi5G v3: installed icon packs / banner sets. A pack is any installed app answering the usual
 * theme intents, or simply the package named in the settings (config.json icon_pack / on-TV pick);
 * its art is read from its own resources: appfilter.xml for icons, banner_<pkg> drawables for
 * banners. Every miss returns null so the tile keeps the app's own art. @Midroid5G
 */
final class IconPacks {
    private IconPacks() {}

    static final class Pack {
        final String pkg, label;
        Pack(String pkg, String label) { this.pkg = pkg; this.label = label; }
    }

    /** Packs the TV can offer in the picker, by label; empty when none is installed. */
    static List<Pack> installed(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        Map<String, String> found = new LinkedHashMap<>();
        String[] actions = {
                "org.adw.launcher.THEMES",
                "com.gau.go.launcherex.theme",
                "org.adw.launcher.icons.ACTION_PICK_ICON",
        };
        for (String action : actions) {
            try {
                for (ResolveInfo ri : pm.queryIntentActivities(new Intent(action), 0)) {
                    if (ri.activityInfo == null) continue;
                    String pkg = ri.activityInfo.packageName;
                    if (pkg.equals(ctx.getPackageName()) || found.containsKey(pkg)) continue;
                    CharSequence label = ri.loadLabel(pm);
                    found.put(pkg, label == null ? pkg : label.toString());
                }
            } catch (RuntimeException ignored) { }
        }
        List<Pack> out = new ArrayList<>();
        for (Map.Entry<String, String> e : found.entrySet()) out.add(new Pack(e.getKey(), e.getValue()));
        Collections.sort(out, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return out;
    }

    // One pack's parsed appfilter, cached; a pack switch or update simply re-reads it.
    private static String cachedPack;
    private static Map<String, String> cachedFilter = Collections.emptyMap();

    private static synchronized Map<String, String> appfilter(Context ctx, String pack) {
        if (pack.equals(cachedPack)) return cachedFilter;
        Map<String, String> parsed = Collections.emptyMap();
        try {
            Resources res = ctx.getPackageManager().getResourcesForApplication(pack);
            int id = res.getIdentifier("appfilter", "xml", pack);
            if (id != 0) {
                try (InputStream in = res.openRawResource(id)) {
                    byte[] buf = new byte[Math.min(in.available(), 2 * 1024 * 1024)];
                    int n = 0, r;
                    while (n < buf.length && (r = in.read(buf, n, buf.length - n)) > 0) n += r;
                    parsed = Customize.parseAppfilter(new String(buf, 0, n, StandardCharsets.UTF_8));
                }
            }
        } catch (Exception ignored) {
            // no appfilter (or an unreadable pack): the name-based candidates still apply
        }
        cachedPack = pack;
        cachedFilter = parsed;
        return parsed;
    }

    private static Drawable drawable(Context ctx, String pack, List<String> names) {
        if (names.isEmpty()) return null;
        try {
            Resources res = ctx.getPackageManager().getResourcesForApplication(pack);
            for (String name : names) {
                int id = res.getIdentifier(name, "drawable", pack);
                if (id == 0) id = res.getIdentifier(name, "mipmap", pack);
                if (id != 0) {
                    try { return res.getDrawable(id, null); }
                    catch (Resources.NotFoundException ignored) { }
                }
            }
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
            // pack uninstalled since it was chosen: fall back to the app's own art
        }
        return null;
    }

    /** The pack's icon for one app, or null to keep the app's own icon. */
    static Drawable icon(Context ctx, String pack, String pkg, String cls) {
        if (pack == null || pack.isEmpty()) return null;
        return drawable(ctx, pack, Customize.iconCandidates(pack, pkg, cls, appfilter(ctx, pack)));
    }

    /** The pack's banner for one app, or null to keep the usual banner chain. */
    static Drawable banner(Context ctx, String pack, String pkg) {
        if (pack == null || pack.isEmpty()) return null;
        Drawable d = drawable(ctx, pack, Customize.bannerCandidates(pack, pkg));
        return d != null && AppAdapter.isBannerShaped(d.getIntrinsicWidth(), d.getIntrinsicHeight()) ? d : null;
    }
}
