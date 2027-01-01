package com.gathin.tvhome;

/**
 * WCAG 2 contrast helpers for picking a dark underlay behind translucent pill backgrounds.
 * The idea is inspired by Legibility.java in the talkies project (MIT); this plain-Java
 * implementation is written here, with no Android dependencies so it can run on the JVM.
 */
final class Legibility {

    /** Minimum contrast ratio for normal-size text (WCAG AA). */
    static final double AA_CONTRAST = 4.5;

    private Legibility() {
    }

    /** Relative luminance of an sRGB colour, 0 for black and 1 for white. */
    static double luminance(int rgb) {
        double r = linear((rgb >> 16) & 0xFF);
        double g = linear((rgb >> 8) & 0xFF);
        double b = linear(rgb & 0xFF);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double linear(int channel) {
        double s = channel / 255.0;
        return s <= 0.04045 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }

    /** WCAG contrast ratio between two colours, from 1 to 21. */
    static double contrast(int rgbA, int rgbB) {
        double a = luminance(rgbA);
        double b = luminance(rgbB);
        double lighter = Math.max(a, b);
        double darker = Math.min(a, b);
        return (lighter + 0.05) / (darker + 0.05);
    }

    /**
     * Smallest alpha (0 to 255) of a black (#000000) layer composited over the backdrop and
     * under the sheen, so the text (with its own alpha, composited over the final result)
     * keeps a contrast ratio of at least 4.5 against that result. Returns 255 when even full
     * black is not enough.
     */
    static int underlayAlpha(int backdropArgb, int sheenArgb, int textArgb) {
        for (int alpha = 0; alpha <= 255; alpha++) {
            int shaded = blend(alpha << 24, backdropArgb);
            int withSheen = blend(sheenArgb, shaded);
            int text = blend(textArgb, withSheen);
            if (contrast(withSheen, text) >= AA_CONTRAST) return alpha;
        }
        return 255;
    }

    /** Source-over composite of an ARGB colour onto an opaque RGB background, rounded to nearest. */
    private static int blend(int fgArgb, int bgArgb) {
        int a = (fgArgb >>> 24) & 0xFF;
        if (a == 255) return fgArgb & 0xFFFFFF;
        if (a == 0) return bgArgb & 0xFFFFFF;
        int r = ((((fgArgb >> 16) & 0xFF) * a + ((bgArgb >> 16) & 0xFF) * (255 - a) + 127) / 255);
        int g = ((((fgArgb >> 8) & 0xFF) * a + ((bgArgb >> 8) & 0xFF) * (255 - a) + 127) / 255);
        int b = (((fgArgb & 0xFF) * a + (bgArgb & 0xFF) * (255 - a) + 127) / 255);
        return (r << 16) | (g << 8) | b;
    }
}
