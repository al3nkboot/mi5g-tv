package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Plain JVM tests for the WCAG contrast helpers behind the stats pills' underlay. */
public class LegibilityTest {

    private static int blend(int fgArgb, int bgArgb) {
        int a = (fgArgb >>> 24) & 0xFF;
        if (a == 255) return fgArgb & 0xFFFFFF;
        if (a == 0) return bgArgb & 0xFFFFFF;
        int r = ((((fgArgb >> 16) & 0xFF) * a + ((bgArgb >> 16) & 0xFF) * (255 - a) + 127) / 255);
        int g = ((((fgArgb >> 8) & 0xFF) * a + ((bgArgb >> 8) & 0xFF) * (255 - a) + 127) / 255);
        int b = (((fgArgb & 0xFF) * a + (bgArgb & 0xFF) * (255 - a) + 127) / 255);
        return (r << 16) | (g << 8) | b;
    }

    @Test public void whiteOnBlackContrastIsAbout21() {
        assertEquals(21.0, Legibility.contrast(0xFFFFFF, 0x000000), 0.01);
    }

    @Test public void blackBackdropNeedsNoUnderlay() {
        assertEquals(0, Legibility.underlayAlpha(0xFF000000, 0x2EFFFFFF, 0xE6FFFFFF));
    }

    @Test public void underlayKeepsTextAtAaOnEveryBackdrop() {
        int[] backdrops = {
                0xFFFFFFFF, 0xFF808080, 0xFFE2704A, 0xFF1B1030, 0xFF6C2E52,
        };
        for (int backdrop : backdrops) {
            int alpha = Legibility.underlayAlpha(backdrop, 0x2EFFFFFF, 0xE6FFFFFF);
            assertTrue(alpha >= 0 && alpha <= 255);
            int shaded = blend(alpha << 24, backdrop);
            int withSheen = blend(0x2EFFFFFF, shaded);
            int text = blend(0xE6FFFFFF, withSheen);
            assertTrue("backdrop 0x" + Integer.toHexString(backdrop)
                    + " contrast " + Legibility.contrast(text, withSheen),
                    Legibility.contrast(text, withSheen) >= 4.5);
        }
    }

    @Test public void brighterBackdropNeverNeedsLessUnderlay() {
        int black = Legibility.underlayAlpha(0xFF000000, 0x2EFFFFFF, 0xE6FFFFFF);
        int dark = Legibility.underlayAlpha(0xFF404040, 0x2EFFFFFF, 0xE6FFFFFF);
        int gray = Legibility.underlayAlpha(0xFF808080, 0x2EFFFFFF, 0xE6FFFFFF);
        int white = Legibility.underlayAlpha(0xFFFFFFFF, 0x2EFFFFFF, 0xE6FFFFFF);
        assertTrue(dark >= black);
        assertTrue(gray >= dark);
        assertTrue(white >= gray);
    }
}
