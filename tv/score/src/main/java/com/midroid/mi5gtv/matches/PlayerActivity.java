package com.midroid.mi5gtv.matches;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;

/** Mi5G 2.7: one player — headshot, numbers and the stats ESPN published, all from the intent. */
public class PlayerActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        android.content.Intent in = getIntent();
        String name = in.getStringExtra("name");
        if (name == null || name.trim().isEmpty()) { finish(); return; }
        LinearLayout page = Screens.page(this, name, in.getStringExtra("team"));
        ScrollView sv = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        sv.addView(body);
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(page);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, Screens.dp(this, 16), 0, Screens.dp(this, 12));

        ImageView photo = new ImageView(this);
        photo.setTag(in.getStringExtra("photo"));
        GradientDrawable plate = Screens.round(this, 0x22FFFFFF, 0x40D4AF37);
        photo.setBackground(plate);
        photo.setClipToOutline(true);
        head.addView(photo, new LinearLayout.LayoutParams(Screens.dp(this, 132), Screens.dp(this, 132)));
        Photos.into(photo, in.getStringExtra("photo"), 200);

        LinearLayout facts = new LinearLayout(this);
        facts.setOrientation(LinearLayout.VERTICAL);
        facts.setPadding(Screens.dp(this, 20), 0, 0, 0);
        String jersey = in.getStringExtra("jersey");
        String position = in.getStringExtra("position");
        String rating = in.getStringExtra("rating");
        if (jersey != null && !jersey.isEmpty()) facts.addView(Screens.text(this, "الرقم  " + jersey, 19, 0xFFFFFFFF, false));
        if (position != null && !position.isEmpty()) facts.addView(Screens.text(this, "المركز  " + position, 19, 0xFFFFFFFF, false));
        if (rating != null && !rating.isEmpty()) facts.addView(Screens.text(this, "التقييم  " + rating, 19, 0xFFD4AF37, true));
        if (in.getBooleanExtra("motm", false)) facts.addView(Screens.text(this, "⭐ لاعب المباراة", 19, 0xFFD4AF37, true));
        head.addView(facts, new LinearLayout.LayoutParams(0, -2, 1f));
        body.addView(head);

        TextView statsHead = Screens.text(this, "أرقامه في المباراة", 19, 0xFFD4AF37, true);
        statsHead.setPadding(0, Screens.dp(this, 10), 0, Screens.dp(this, 4));
        body.addView(statsHead);
        int shown = 0;
        try {
            JSONArray stats = new JSONArray(in.getStringExtra("stats") == null ? "[]" : in.getStringExtra("stats"));
            for (int i = 0; i < stats.length(); i++) {
                JSONArray pair = stats.getJSONArray(i);
                LinearLayout row = Screens.row(this, new String[] {pair.optString(1), pair.optString(0)},
                        new float[] {1, 2}, 0xFFFFFFFF, false);
                Screens.focusable(row);
                body.addView(row, gap());
                shown++;
            }
        } catch (Exception ignored) {
        }
        if (shown == 0) body.addView(Screens.text(this, "لا توجد أرقام منشورة لهذا اللاعب في هذه المباراة.", 17, 0xCCFFFFFF, false));
        photo.setFocusable(true);
        photo.setClickable(true);
        (shown > 0 ? body.getChildAt(1) : photo).requestFocus();
    }

    private LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Screens.dp(this, 5);
        return lp;
    }
}
