package com.gathin.tvhome;

import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.res.Configuration;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/**
 * Quick Panel and the button mapper rendered in Arabic (RTL) at TV size, and the panel again at
 * 200% font: written to build/mi5g-screens like the other screen tests, with the Arabic labels
 * asserted present so a missing translation fails instead of silently falling back.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "ar-rSA-ldrtl-w960dp-h540dp-land-television-xhdpi")
public class QuickPanelScreensTest {

    private static boolean hasText(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText())) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) if (hasText(g.getChildAt(i), text)) return true;
        }
        return false;
    }

    @Test public void quickPanelArabicRtl() throws Exception {
        Activity a = Robolectric.buildActivity(QuickPanelActivity.class).setup().get();
        View root = a.getWindow().getDecorView();
        assertTrue(hasText(root, "اللوحة السريعة"));
        assertTrue(hasText(root, "كتم الصوت / إلغاء الكتم"));
        assertTrue(hasText(root, "النوم الآن"));
        assertTrue(hasText(root, "شاشة التوقف"));
        assertTrue(hasText(root, "متجر التطبيقات"));
        Mi5gScreensTest.save(root, "quick-panel-ar");
    }

    @Test public void quickPanelArabicAtDoubleFont() throws Exception {
        ActivityController<QuickPanelActivity> c = Robolectric.buildActivity(QuickPanelActivity.class);
        Configuration config = new Configuration(c.get().getResources().getConfiguration());
        config.fontScale = 2.0f;
        c.get().getResources().updateConfiguration(config, c.get().getResources().getDisplayMetrics());
        Activity a = c.setup().get();
        View root = a.getWindow().getDecorView();
        assertTrue(hasText(root, "اللوحة السريعة"));
        Mi5gScreensTest.save(root, "quick-panel-ar-font200");
    }

    @Test public void buttonMapperArabicRtl() throws Exception {
        Activity a = Robolectric.buildActivity(ButtonMapperActivity.class).setup().get();
        View root = a.getWindow().getDecorView();
        assertTrue(hasText(root, "تخصيص أزرار الريموت"));
        assertTrue(hasText(root, "إضافة زر لتطبيق واحد فقط"));
        Mi5gScreensTest.save(root, "button-mapper-ar");
    }
}
