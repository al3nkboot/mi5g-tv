package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import android.content.res.Configuration;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONObject;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** Mi5G v3 customization settings in Arabic RTL at TV size, normal and 200% font. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "ar-rSA-ldrtl-w960dp-h540dp-land-television-xhdpi")
public class Mi5gCustomizeScreensTest {

    @Test public void launcherSettingsArabic() throws Exception {
        LauncherSettingsActivity a = Robolectric.buildActivity(LauncherSettingsActivity.class).setup().get();
        Mi5gScreensTest.save(a.getWindow().getDecorView(), "v3-customize-settings-ar");
    }

    /** Edited choices merge into config.json (export carrier); untouched theme keys stay. */
    @Test public void customizeMergeIntoConfigJson() throws Exception {
        JSONObject json = new JSONObject(
                "{\"icon_pack\":\"com.theme.pack\",\"dock_apps\":[\"com.example.tv\"]}");
        Map<String, Object> choices = new HashMap<>();
        choices.put(Customize.KEY_BRIGHTNESS, 20);
        choices.put(Customize.KEY_CATEGORIES, Customize.encodeCategories(Collections.singletonList(
                new Customize.Category("أفلام", Arrays.asList("com.example.movies", "com.example.tv")))));
        com.gathin.tvhome.Config.mergeCustomize(json, choices, Customize.KEY_BRIGHTNESS, Customize.KEY_CATEGORIES);
        assertEquals("com.theme.pack", json.getString("icon_pack"));   // untouched theme value
        assertEquals("com.example.tv", json.getJSONArray("dock_apps").getString(0));
        assertEquals(20, json.getInt("wallpaper_brightness"));
        assertEquals("أفلام", json.getJSONArray("categories").getJSONObject(0).getString("name"));
        assertEquals("com.example.movies",
                json.getJSONArray("categories").getJSONObject(0).getJSONArray("apps").getString(0));
        // "Follow theme" clears prefs, so the mirrored keys leave config.json too.
        com.gathin.tvhome.Config.mergeCustomize(json, Collections.emptyMap(),
                Customize.KEY_ICON_PACK, Customize.KEY_BRIGHTNESS, Customize.KEY_CATEGORIES);
        assertFalse(json.has("icon_pack"));
        assertFalse(json.has("wallpaper_brightness"));
        assertFalse(json.has("categories"));
        assertEquals("com.example.tv", json.getJSONArray("dock_apps").getString(0));
    }

    @Test public void launcherSettingsArabicFont200() throws Exception {
        Configuration config = new Configuration(
                RuntimeEnvironment.getApplication().getResources().getConfiguration());
        config.fontScale = 2.0f;
        RuntimeEnvironment.getApplication().getResources()
                .updateConfiguration(config, null);
        LauncherSettingsActivity a = Robolectric.buildActivity(LauncherSettingsActivity.class).setup().get();
        Mi5gScreensTest.save(a.getWindow().getDecorView(), "v3-customize-settings-ar-font200");
    }
}
