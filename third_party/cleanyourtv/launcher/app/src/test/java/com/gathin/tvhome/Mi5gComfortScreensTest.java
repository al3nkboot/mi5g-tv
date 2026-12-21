package com.gathin.tvhome;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.content.res.Configuration;
import android.view.View;
import android.view.ViewGroup;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/**
 * Mi5G 3.0 comfort panel in Arabic (RTL) at TV size, normal and 200% font: the three
 * sections render with their unsupported-state reasons (Robolectric reports no display
 * modes and no Bluetooth adapter, which is exactly the explicit-reason path).
 * Written like Mi5g30ScreensTest; not run where the Gradle daemon is unavailable.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "ar-rSA-ldrtl-w960dp-h540dp-land-television-xhdpi")
public class Mi5gComfortScreensTest {

    private static boolean hasTag(View v, String tag) {
        if (tag.equals(v.getTag())) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) if (hasTag(g.getChildAt(i), tag)) return true;
        }
        return false;
    }

    /** First tagged focusable row in the tree (headers carry tags but take no focus), or null. */
    private static View firstFocusable(View v) {
        if (v.isFocusable() && v.getTag() != null) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View f = firstFocusable(g.getChildAt(i));
                if (f != null) return f;
            }
        }
        return null;
    }

    private ComfortActivity comfort() {
        ComfortActivity a = Robolectric.buildActivity(ComfortActivity.class).setup().get();
        View root = a.getWindow().getDecorView();
        assertTrue(hasTag(root, "display-head"));
        assertTrue(hasTag(root, "night-head"));
        assertTrue(hasTag(root, "bt-head"));
        // Robolectric starts in touch mode, where no row takes focus by itself (a real TV is
        // D-pad driven). Direct focus the way the remote would, then check it landed.
        View row = firstFocusable(root);
        assertNotNull(row);
        row.setFocusableInTouchMode(true);
        assertTrue(row.requestFocus());
        assertNotNull(a.getCurrentFocus());
        return a;
    }

    @Test public void comfortArabicRtl() throws Exception {
        ComfortActivity a = comfort();
        Mi5gScreensTest.save(a.getWindow().getDecorView(), "comfort-ar");
    }

    @Test public void comfortArabicRtlFont200() throws Exception {
        Configuration c = new Configuration(
                RuntimeEnvironment.getApplication().getResources().getConfiguration());
        c.fontScale = 2.0f;
        //noinspection deprecation: test-only way to force 200% font before the activity reads it
        RuntimeEnvironment.getApplication().getResources().updateConfiguration(
                c, RuntimeEnvironment.getApplication().getResources().getDisplayMetrics());
        ComfortActivity a = comfort();
        Mi5gScreensTest.save(a.getWindow().getDecorView(), "comfort-ar-font200");
    }

    @Test public void comfortBluetoothSectionFocus() {
        Intent i = new Intent(RuntimeEnvironment.getApplication(), ComfortActivity.class)
                .putExtra(ComfortActivity.EXTRA_SECTION, ComfortActivity.SECTION_BLUETOOTH);
        ComfortActivity a = Robolectric.buildActivity(ComfortActivity.class, i).setup().get();
        assertTrue(hasTag(a.getWindow().getDecorView(), "bt-settings"));
    }
}
