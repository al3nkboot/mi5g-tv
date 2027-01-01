package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;

import android.app.Activity;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** The stats pills keep their 13dp text size when the system font is at 200%. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "ar-rSA-ldrtl-w960dp-h540dp-land-television-xhdpi")
public class StatsPillsFontScaleTest {
    @Test public void pillsKeep13dpAt200Percent() {
        RuntimeEnvironment.setFontScale(2.0f);
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        float px = 13 * a.getResources().getDisplayMetrics().density;
        for (int id : new int[]{R.id.pillCpu, R.id.pillRam, R.id.pillDisk, R.id.pillWifi, R.id.pillBt}) {
            TextView p = a.findViewById(id);
            assertEquals(px, p.getTextSize(), 0.5f);
        }
    }
}
