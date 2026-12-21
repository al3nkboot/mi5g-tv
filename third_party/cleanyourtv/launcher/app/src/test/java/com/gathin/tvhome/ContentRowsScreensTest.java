package com.gathin.tvhome;

import android.content.res.Configuration;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** Home content rows in Arabic RTL at 200% font: preview channel, local media, refused reason. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "ar-rSA-ldrtl-w960dp-h540dp-land-television-xhdpi")
public class ContentRowsScreensTest {
    private MainActivity homeAt200PercentFont() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).create().get();
        Configuration cfg = new Configuration(a.getResources().getConfiguration());
        cfg.fontScale = 2.0f;
        a.getResources().updateConfiguration(cfg, a.getResources().getDisplayMetrics());
        a.setContentView(R.layout.activity_main);
        return a;
    }

    @Test public void previewAndMediaRows() throws Exception {
        MainActivity a = homeAt200PercentFont();
        ContentRowLogic.Channel channel = ContentRowLogic.previewChannels(Arrays.asList(
                new ContentRowLogic.PreviewRaw(1, "أفلام مختارة", "com.example.tv",
                        "رحلة إلى الطبيعة", "https://example.com/1", ""),
                new ContentRowLogic.PreviewRaw(1, "أفلام مختارة", "com.example.tv",
                        "استكشاف المدن", "https://example.com/2", "")),
                Collections.emptySet(), Collections.emptySet(), false).get(0);
        ContentRows.bindPreview(a, a.findViewById(R.id.previewRows), Collections.singletonList(channel));
        ContentRows.bindMedia(a, a.findViewById(R.id.localMediaRow), ContentRowLogic.mediaCards(Arrays.asList(
                new ContentRowLogic.MediaRaw("content://media/1", "تسجيل العائلة.mp4", "video/mp4", 200, 3723000),
                new ContentRowLogic.MediaRaw("content://media/2", "صورة الرحلة.jpg", "image/jpeg", 100, 0)), false));
        Mi5gScreensTest.save(a.getWindow().getDecorView(), "content_rows_ar_font200");
        a.finish();
    }

    @Test public void refusedRowStatesItsReason() throws Exception {
        MainActivity a = homeAt200PercentFont();
        ContentRows.bindPreview(a, a.findViewById(R.id.previewRows), Collections.emptyList());
        ContentRows.bindMedia(a, a.findViewById(R.id.localMediaRow), Collections.emptyList());
        Mi5gScreensTest.save(a.getWindow().getDecorView(), "content_rows_reason_ar_font200");
        a.finish();
    }
}
