package com.gathin.tvhome;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/**
 * Mi5G v3: the owner's custom categories as named rows on Home, above the app grid and under the
 * recent row. Same tile row as RecentApps; apps keep the order they were given in the category,
 * uninstalled ones are skipped by the adapter. Hidden in the kids profile, like the recent row.
 * Edited from the phone arrange page (ArrangeServer) or config.json; stored via Customize.
 * @Midroid5G
 */
final class CategoryRows {
    private CategoryRows() {}

    static void refresh(Activity a, LinearLayout container, Config cfg) {
        container.removeAllViews();
        container.setVisibility(View.GONE);
        if (KidsProfile.on(a) || cfg.categories.isEmpty()) return;
        for (Customize.Category category : cfg.categories) {
            TextView label = new TextView(a);
            label.setText(category.name);
            label.setTypeface(a.getResources().getFont(R.font.cairo));
            label.setTextColor(0xFFD4AF37);
            label.setTextSize(17);
            label.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            RecyclerView rv = new RecyclerView(a);
            rv.setLayoutManager(new LinearLayoutManager(a, LinearLayoutManager.HORIZONTAL, false));
            rv.setHasFixedSize(true);
            AppAdapter adapter = new AppAdapter(a, new AppAdapter.TileListener() { }, 4, 0, cfg);
            adapter.reloadRecent(category.apps, true);
            if (adapter.getItemCount() == 0) continue;   // every app in it is gone: no empty row
            container.addView(label);
            rv.setAdapter(adapter);
            container.addView(rv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        if (container.getChildCount() > 0) container.setVisibility(View.VISIBLE);
    }
}
