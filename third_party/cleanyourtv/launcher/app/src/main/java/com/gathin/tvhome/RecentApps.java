package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/** Mi5G 2.5 (issue 48): the apps Home opened most recently, as a row above the app grid. */
final class RecentApps {
    static final String KEY = "mi5g_recent_apps_row";

    private RecentApps() { }

    /** The packages to show, newest first, already filtered for installed/enabled apps. */
    static List<String> packages(Context ctx) {
        List<String> out = new ArrayList<>();
        for (String pkg : LastOpened.recent(ctx, 8)) {
            if (pkg == null || pkg.equals(ctx.getPackageName())) continue;
            if (pkg.toLowerCase().contains("settings")) continue;
            try {
                android.content.pm.ApplicationInfo ai = ctx.getPackageManager().getApplicationInfo(pkg, 0);
                if (!ai.enabled) continue;
            } catch (PackageManager.NameNotFoundException e) {
                continue;
            }
            if (ctx.getPackageManager().getLaunchIntentForPackage(pkg) == null
                    && ctx.getPackageManager().getLeanbackLaunchIntentForPackage(pkg) == null) continue;
            out.add(pkg);
            if (out.size() >= 8) break;
        }
        return out;
    }

    static boolean enabled(Context ctx) {
        // Default ON (2.7.2: Settings can turn the row off).
        return ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY, true);
    }

    static void refresh(Activity a, LinearLayout container) {
        container.removeAllViews();
        container.setVisibility(View.GONE);
        if (!enabled(a) || KidsProfile.on(a)) return;
        List<String> pkgs = packages(a);
        if (pkgs.isEmpty()) return;
        float d = a.getResources().getDisplayMetrics().density;
        TextView label = new TextView(a);
        label.setText(R.string.mi5g_recent_apps);
        label.setTypeface(a.getResources().getFont(R.font.cairo));
        label.setTextColor(0xFFD4AF37);
        label.setTextSize(17);
        container.addView(label);
        RecyclerView rv = new RecyclerView(a);
        rv.setLayoutManager(new LinearLayoutManager(a, LinearLayoutManager.HORIZONTAL, false));
        rv.setHasFixedSize(true);
        AppAdapter adapter = new AppAdapter(a, new AppAdapter.TileListener() { }, 4, 0, Config.load(a));
        adapter.reloadRecent(pkgs);
        rv.setAdapter(adapter);
        container.addView(rv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        container.setVisibility(View.VISIBLE);
    }
}
