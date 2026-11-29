package com.gathin.tvhome;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk = 34)
public class LastOpenedTest {
    @Test
    public void recentsDedupeMaxAndOrder() {
        Context ctx = RuntimeEnvironment.getApplication();
        SharedPreferences p = ctx.getSharedPreferences("last_opened", Context.MODE_PRIVATE);
        p.edit().clear().apply();
        p.edit().putLong("a", 10).putLong("b", 20).putLong("c", 30).apply();
        // dedupe: re-recording "a" moves it to the front instead of duplicating it
        p.edit().putLong("a", 40).apply();
        List<String> r = LastOpened.recent(ctx, 2);
        assertEquals(Arrays.asList("a", "c"), r);
        // max 8
        p.edit().clear().apply();
        for (int i = 0; i < 10; i++) p.edit().putLong("pkg" + i, i + 1).apply();
        assertEquals(8, LastOpened.recent(ctx, 8).size());
        // excluded: launcher and settings
        p.edit().clear().apply();
        p.edit().putLong(ctx.getPackageName(), 999).putLong("com.android.settings", 998).putLong("keep", 1).apply();
        assertEquals(Arrays.asList("keep"), LastOpened.recent(ctx, 8));
    }
}