package com.midroid.mi5gtv.photos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.ActivityController;

/** شاشة توقف الصور: تُنشأ البطاقة بلا انهيار وتُغلق نظيفاً، وسطر «لا صور» موجود بالعربية. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "ar-rSA-ldrtl-w960dp-h540dp-land-television-xhdpi")
public class PhotosDreamTest {
    @Test
    public void slideshowActivityStartsAndStopsCleanly() {
        SlideshowActivity a = Robolectric.buildActivity(SlideshowActivity.class).setup().get();
        assertNotNull(a);
        a.finish();
    }

    @Test
    public void emptyGalleryShowsThePlaceholderString() {
        assertEquals("لا توجد صور أو مقاطع في معرض التلفاز بعد",
                org.robolectric.RuntimeEnvironment.getApplication().getString(R.string.photos_empty));
    }
}
