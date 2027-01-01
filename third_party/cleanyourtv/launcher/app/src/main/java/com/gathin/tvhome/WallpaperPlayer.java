package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Displays and rotates a theme's local wallpaper images while Home is visible. */
final class WallpaperPlayer {
    private final FrameLayout root;
    private final ImageView image;
    private final List<File> files;
    private final long interval;
    private final SharedPreferences preferences;
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    private final Random random = new Random();
    private final int width;
    private final int height;
    private android.widget.VideoView video;
    /** Mi5G v3 filters: brightness -50..50, blur radius (Lite-capped), applied once per decode. */
    private final int brightness;
    private final int blur;
    /** Alpha of the wallpaper_dim shade over the image, 0 when the theme does not dim. */
    private final int shadeAlpha;
    /** Average colour of the displayed image's top-left region after brightness and dim. */
    private volatile int backdropColor;
    private boolean active;
    private boolean closed;
    private boolean loading;
    private String displayed = "";

    WallpaperPlayer(Context context, FrameLayout root, Config config) {
        this.root = root;
        files = new ArrayList<>(config.wallpapers);
        interval = config.wallpaperRotationMinutes * 60_000L;
        preferences = context.getSharedPreferences("wallpaper_rotation", Context.MODE_PRIVATE);
        brightness = config.wallpaperBrightness;
        shadeAlpha = config.wallpaperDim > 0 ? config.wallpaperDim * 255 / 100 : 0;
        blur = Customize.effectiveBlur(config.wallpaperBlur, EffectsMode.lite(context));
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        width = metrics.widthPixels;
        height = metrics.heightPixels;
        image = new ImageView(context);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (brightness != 0) {
            // One colour filter on the view: the GPU applies it, no per-frame CPU work.
            float scale = Customize.brightnessScale(brightness);
            ColorMatrix matrix = new ColorMatrix();
            matrix.setScale(scale, scale, scale, 1f);
            image.setColorFilter(new ColorMatrixColorFilter(matrix));
        }
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        // Mi5G 2.0.1: a video sent from the phone plays muted and looped behind Home instead of a picture.
        File clip = Mi5gWallpapers.video(context);
        if (clip != null) {
            video = new android.widget.VideoView(context);
            video.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            video.setFocusable(false);
            video.setVideoPath(clip.getAbsolutePath());
            video.setOnPreparedListener(mp -> { mp.setLooping(true); mp.setVolume(0f, 0f); if (active) video.start(); });
            video.setOnErrorListener((mp, what, extra) -> true);   // a clip the TV can't play leaves the plain colour
            root.addView(video, 0, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, android.view.Gravity.CENTER));
            files.clear();
        } else if (config.wallpaperEnabled && !files.isEmpty()) {
            root.addView(image, 0, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            // No shade layer at all when the theme doesn't dim: a full-screen view is overdraw on 1 GB TVs.
            if (config.wallpaperDim > 0) {
                View shade = new View(context);
                shade.setBackgroundColor((config.wallpaperDim * 255 / 100) << 24);
                shade.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                root.addView(shade, 1, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
            showFirst();
        }
    }

    /**
     * The picture Home opens with is decoded right here, on the main thread, as the single wallpaper always was:
     * Home's first frame already has it instead of drawing the plain colour and the picture popping in later.
     * Only the later changes of a rotation decode in the background.
     */
    private void showFirst() {
        String previous = preferences.getString("image", "");
        File first = WallpaperRotation.find(files, previous);
        if (first == null) first = WallpaperRotation.pick(files, previous, random);
        while (first != null) {
            Bitmap bitmap = decode(first);
            if (bitmap != null) {
                image.setImageBitmap(bitmap);
                backdropColor = topLeftColor(bitmap);
                displayed = first.getName();
                if (!displayed.equals(previous)) {
                    preferences.edit().putString("image", displayed)
                            .putLong("changed", System.currentTimeMillis()).apply();
                }
                return;
            }
            files.remove(first);   // unreadable or over 4K: try another, or keep the plain colour
            first = WallpaperRotation.pick(files, previous, random);
        }
    }

    void start() {
        active = true;
        if (video != null) video.start();
        update();
    }

    void stop() {
        active = false;
        if (video != null) video.pause();
    }

    void close() {
        active = false;
        if (video != null) video.stopPlayback();
        closed = true;
        decoder.shutdownNow();
    }

    void update() {
        if (!active || closed || loading || files.isEmpty()) return;
        String previous = preferences.getString("image", "");
        File selected = WallpaperRotation.find(files, previous);
        long changed = preferences.getLong("changed", 0);
        if (selected == null || WallpaperRotation.due(changed, System.currentTimeMillis(), interval)) {
            selected = WallpaperRotation.pick(files, previous, random);
        }
        if (selected == null || selected.getName().equals(displayed)) return;
        File next = selected;
        loading = true;
        decoder.execute(() -> {
            Bitmap bitmap = decode(next);
            root.post(() -> {
                loading = false;
                if (closed || !active) {
                    if (bitmap != null) bitmap.recycle();
                    return;
                }
                if (bitmap == null) {
                    files.remove(next);
                    Log.w("TvHome.Wallpaper", "Skipping unreadable image: " + next.getName());
                    update();
                    return;
                }
                image.setImageBitmap(bitmap);
                backdropColor = topLeftColor(bitmap);
                displayed = next.getName();
                if (!displayed.equals(previous) || changed == 0) {
                    preferences.edit().putString("image", displayed)
                            .putLong("changed", System.currentTimeMillis()).apply();
                }
            });
        });
    }

    /** Average colour of the displayed wallpaper's top-left 40% x 35%, black when no image is shown. */
    int backdropColor() {
        return backdropColor;
    }

    private int topLeftColor(Bitmap bitmap) {
        if (bitmap == null) return 0;
        int w = bitmap.getWidth(), h = bitmap.getHeight();
        if (w <= 0 || h <= 0) return 0;
        int maxX = Math.max(1, (int) (w * 0.40f));
        int maxY = Math.max(1, (int) (h * 0.35f));
        long r = 0, g = 0, b = 0;
        int n = 0;
        for (int y = 0; y < maxY; y += 16) {
            for (int x = 0; x < maxX; x += 16) {
                int p = bitmap.getPixel(x, y);
                r += (p >> 16) & 0xFF;
                g += (p >> 8) & 0xFF;
                b += p & 0xFF;
                n++;
            }
        }
        if (n == 0) return 0;
        float scale = Customize.brightnessScale(brightness);
        float dim = (255 - shadeAlpha) / 255f;
        int rr = channel((r / (float) n) * scale * dim);
        int gg = channel((g / (float) n) * scale * dim);
        int bb = channel((b / (float) n) * scale * dim);
        return 0xFF000000 | (rr << 16) | (gg << 8) | bb;
    }

    private static int channel(float value) {
        return Math.max(0, Math.min(255, Math.round(value)));
    }

    private Bitmap decode(File file) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), options);
            int width = options.outWidth, height = options.outHeight;
            if (width <= 0 || height <= 0) return null;
            int sample = WallpaperSize.sampleSize(width, height, this.width, this.height);
            if (!WallpaperSize.accepted(width / sample, height / sample)) return null;
            options.inJustDecodeBounds = false;
            options.inSampleSize = sample;
            int[] scale = WallpaperSize.coverScale(width / sample, height / sample, this.width, this.height);
            if (scale != null) {
                options.inScaled = true;
                options.inDensity = scale[0];
                options.inTargetDensity = scale[1];
            }
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap bitmap = BitmapFactory.decodeFile(file.getPath(), options);
            // Blur once, here at decode: shrink the bitmap and let CENTER_CROP upscale it.
            // Nothing runs per frame, and Lite already capped the radius (Customize.effectiveBlur).
            int divisor = Customize.blurDivisor(blur);
            if (bitmap != null && divisor > 1) {
                int w = Math.max(16, bitmap.getWidth() / divisor);
                int h = Math.max(16, bitmap.getHeight() / divisor);
                Bitmap small = Bitmap.createScaledBitmap(bitmap, w, h, true);
                if (small != bitmap) bitmap.recycle();
                bitmap = small;
            }
            return bitmap;
        } catch (Exception | OutOfMemoryError failure) {
            return null;
        }
    }
}
