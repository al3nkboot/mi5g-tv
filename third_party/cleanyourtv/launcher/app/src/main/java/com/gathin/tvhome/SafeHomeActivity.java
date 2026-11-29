package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Mi5G 2.5 (UrTV idea): shown when Home keeps crashing and no stock home can be opened. */
public final class SafeHomeActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        float dp = getResources().getDisplayMetrics().density;
        Typeface cairo = null;
        try { cairo = getResources().getFont(R.font.cairo); } catch (Exception ignored) { }
        FrameLayout root = new FrameLayout(this);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(0xFF0B1F1E);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF20B1F1E);
        bg.setCornerRadius(24 * dp);
        bg.setStroke((int) (2 * dp), 0xFFD4AF37);
        card.setBackground(bg);
        int pad = (int) (32 * dp);
        card.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(this);
        title.setText(R.string.mi5g_safe_home_title);
        title.setTextColor(0xFFD4AF37);
        title.setTextSize(22f);
        if (cairo != null) title.setTypeface(cairo, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        card.addView(title);
        TextView body = new TextView(this);
        body.setTextColor(0xFFFFFFFF);
        body.setTextSize(16f);
        if (cairo != null) body.setTypeface(cairo);
        body.setGravity(Gravity.CENTER);
        body.setText(R.string.mi5g_safe_home_text);
        body.setPadding(0, (int) (12 * dp), 0, (int) (20 * dp));
        card.addView(body);
        card.addView(button(R.string.mi5g_safe_home_settings, v -> {
            try { startActivity(MainActivity.settingsIntent(this)); }
            catch (RuntimeException e) { try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (RuntimeException ignored) { } }
        }, cairo, dp));
        card.addView(button(R.string.mi5g_safe_home_all_apps, v -> {
            try { startActivity(new Intent(Settings.ACTION_APPLICATION_SETTINGS)); }
            catch (RuntimeException ignored) { }
        }, cairo, dp));
        card.addView(button(R.string.mi5g_safe_home_try, v -> {
            SafeMode.resetCrashes(this);
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(i);
            finish();
        }, cairo, dp));
        root.addView(card, new FrameLayout.LayoutParams((int) (560 * dp), -2, Gravity.CENTER));
        setContentView(root);
    }

    private Button button(int label, View.OnClickListener click, Typeface cairo, float dp) {
        Button b = new Button(this);
        b.setText(label);
        if (cairo != null) b.setTypeface(cairo, Typeface.BOLD);
        b.setAllCaps(false);
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = (int) (8 * dp);
        b.setLayoutParams(lp);
        return b;
    }
}