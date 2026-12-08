package com.midroid.mi5gtv.prayer;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/**
 * Mi5G 2.7: the adhkar from «حصن المسلم», chapter by chapter, each one with the reference the book
 * prints. Nothing is paraphrased: the text and the reference are shown exactly as the asset holds them.
 */
public class AdhkarActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        float dp = getResources().getDisplayMetrics().density;
        Typeface cairo = getResources().getFont(R.font.cairo);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_mosque);
        root.setPadding((int) (44 * dp), (int) (24 * dp), (int) (44 * dp), (int) (20 * dp));
        root.addView(Ui.text(this, getString(R.string.adhkar), 28, 0xFFD4B26A, cairo, true));
        root.addView(Ui.text(this, getString(R.string.adhkar_source), 13, 0xFFB5AA95, cairo, false));
        ScrollView sv = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        List<Adhkar.Item> items = Adhkar.load(this);
        String chapter = null;
        int first = -1;
        for (Adhkar.Item it : items) {
            if (!it.chapter.equals(chapter)) {
                chapter = it.chapter;
                TextView h = Ui.text(this, chapter, 20, 0xFFD4B26A, cairo, true);
                h.setPadding(0, (int) (16 * dp), 0, (int) (4 * dp));
                body.addView(h);
            }
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding((int) (16 * dp), (int) (10 * dp), (int) (16 * dp), (int) (10 * dp));
            GradientDrawable idle = round(0x14D4B26A, 0, dp);
            GradientDrawable focus = round(0x40D4B26A, 0xFFD4B26A, dp);
            card.setBackground(idle);
            card.setFocusable(true);
            card.setClickable(true);
            card.setOnFocusChangeListener((v, f) -> v.setBackground(f ? focus : idle));
            card.addView(Ui.text(this, it.text, 17, 0xFFEDE6D8, cairo, false));
            TextView ref = Ui.text(this, it.citation(), 12, 0xFFB5AA95, cairo, false);
            ref.setPadding(0, (int) (6 * dp), 0, 0);
            card.addView(ref);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = (int) (6 * dp);
            body.addView(card, lp);
            if (first < 0) first = body.getChildCount() - 1;
        }
        if (items.isEmpty()) {
            body.addView(Ui.text(this, getString(R.string.adhkar_empty), 17, 0xFFEDE6D8, cairo, false));
        } else if (first >= 0 && first < body.getChildCount()) {
            body.getChildAt(first).requestFocus();
        }
    }

    private GradientDrawable round(int color, int stroke, float dp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(14 * dp);
        if (stroke != 0) g.setStroke((int) (2 * dp), stroke);
        return g;
    }
}
