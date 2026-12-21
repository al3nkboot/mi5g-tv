package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Mi5G v3 customization: pure logic (settings round trip, icon resolution, categories, boot). */
public class CustomizeTest {

    @Test public void settingsRoundTrip() {
        List<Customize.Category> cats = Arrays.asList(
                new Customize.Category("أفلام", Arrays.asList("com.example.movies", "com.example.tv")),
                new Customize.Category("Kids", Collections.singletonList("com.example.kids")));
        String encoded = Customize.encodeSettings("com.example.pack", 20, 15,
                "input:com.example/.Hdmi1", cats);
        Map<String, String> back = Customize.decodeSettings(encoded);
        assertEquals("com.example.pack", back.get(Customize.KEY_ICON_PACK));
        assertEquals("20", back.get(Customize.KEY_BRIGHTNESS));
        assertEquals("15", back.get(Customize.KEY_BLUR));
        assertEquals("input:com.example/.Hdmi1", back.get(Customize.KEY_BOOT_TARGET));
        List<Customize.Category> restored = Customize.decodeCategories(back.get(Customize.KEY_CATEGORIES));
        assertEquals(2, restored.size());
        assertEquals("أفلام", restored.get(0).name);
        assertEquals(Arrays.asList("com.example.movies", "com.example.tv"), restored.get(0).apps);
        assertEquals("Kids", restored.get(1).name);
    }

    @Test public void settingsDecodeIsLenientAndClamps() {
        Map<String, String> back = Customize.decodeSettings(
                "mi5g_wallpaper_brightness=999\nmi5g_wallpaper_blur=-3\nmi5g_icon_pack=not a pkg\n"
                        + "mi5g_boot_target=app:bad\nunknown_key=x\ngarbage");
        assertEquals("50", back.get(Customize.KEY_BRIGHTNESS));
        assertEquals("0", back.get(Customize.KEY_BLUR));
        assertEquals("", back.get(Customize.KEY_ICON_PACK));
        assertEquals("", back.get(Customize.KEY_BOOT_TARGET));
        assertEquals("0", Customize.decodeSettings(null).get(Customize.KEY_BLUR));
    }

    @Test public void iconResolutionFallsBack() {
        Map<String, String> filter = Customize.parseAppfilter(
                "<resources><item component=\"ComponentInfo{com.example.movies/com.example.movies.Main}\" "
                        + "drawable=\"movies_icon\"/></resources>");
        assertEquals("movies_icon", filter.get("com.example.movies/com.example.movies.Main"));
        List<String> withPack = Customize.iconCandidates(
                "com.example.pack", "com.example.movies", "com.example.movies.Main", filter);
        assertEquals("movies_icon", withPack.get(0));
        assertEquals("icon_com_example_movies", withPack.get(1));
        // No pack, bad package, or a missing mapping: empty / name-only, never a crash.
        assertTrue(Customize.iconCandidates("", "com.example.movies", "x", filter).isEmpty());
        assertTrue(Customize.iconCandidates("com.example.pack", "bad", "x", filter).isEmpty());
        assertEquals("icon_com_example_other", Customize.iconCandidates(
                "com.example.pack", "com.example.other", "com.example.other.Main", filter).get(0));
        assertEquals(Arrays.asList("banner_com_example_movies", "com_example_movies_banner"),
                Customize.bannerCandidates("com.example.pack", "com.example.movies"));
        assertTrue(Customize.bannerCandidates("", "com.example.movies").isEmpty());
        assertTrue(Customize.parseAppfilter(null).isEmpty());
        assertTrue(Customize.parseAppfilter("<item component=\"junk\"/>").isEmpty());
    }

    @Test public void categoriesSanitizeOrderAndCaps() {
        List<Customize.Category> raw = Arrays.asList(
                new Customize.Category("  رياضة  ", Arrays.asList(
                        "com.example.b", "com.example.a", "com.example.b", "bad")),
                new Customize.Category("", Collections.singletonList("com.example.c")),
                new Customize.Category("فارغة", Collections.emptyList()));
        List<Customize.Category> out = Customize.sanitize(raw);
        assertEquals(1, out.size());
        assertEquals("رياضة", out.get(0).name);
        assertEquals(Arrays.asList("com.example.b", "com.example.a"), out.get(0).apps);
        assertEquals(out.get(0).apps,
                Customize.decodeCategories(Customize.encodeCategories(raw)).get(0).apps);
        assertTrue(Customize.decodeCategories("no-tab-here").isEmpty());
        assertTrue(Customize.decodeCategories(null).isEmpty());
    }

    @Test public void bootDecision() {
        assertEquals(Customize.BootAction.APP,
                Customize.bootDecision("app:com.example.movies", true, true, true, false));
        assertEquals(Customize.BootAction.INPUT,
                Customize.bootDecision("input:hdmi1", true, false, false, true));
        // Missing target or a non-boot event falls back to the old Home behaviour.
        assertEquals(Customize.BootAction.HOME,
                Customize.bootDecision("app:com.example.gone", true, true, false, false));
        assertEquals(Customize.BootAction.HOME,
                Customize.bootDecision("app:com.example.movies", false, true, true, false));
        assertEquals(Customize.BootAction.NONE,
                Customize.bootDecision("input:gone", true, false, false, false));
        assertEquals(Customize.BootAction.HOME,
                Customize.bootDecision("", true, true, false, false));
        assertEquals("", Customize.cleanBootTarget("app:bad"));
        assertEquals("app:com.example.movies", Customize.cleanBootTarget(" app:com.example.movies "));
    }

    @Test public void wallpaperFiltersAndLiteCap() {
        assertEquals(-50, Customize.clampBrightness(-99));
        assertEquals(25, Customize.clampBlur(99));
        assertEquals(6, Customize.effectiveBlur(25, true));
        assertEquals(25, Customize.effectiveBlur(25, false));
        assertEquals(1, Customize.blurDivisor(0));
        assertTrue(Customize.blurDivisor(25) > Customize.blurDivisor(6));
        assertEquals(1f, Customize.brightnessScale(0), 0.001f);
        assertEquals(1.5f, Customize.brightnessScale(50), 0.001f);
        assertEquals(0.5f, Customize.brightnessScale(-50), 0.001f);
    }
}
