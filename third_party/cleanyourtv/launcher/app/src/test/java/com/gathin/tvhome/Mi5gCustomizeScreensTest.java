package com.gathin.tvhome;

import android.content.res.Configuration;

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
