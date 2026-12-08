package com.midroid.mi5gtv.matches;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Mi5G 2.7: player headshots. One small cache, one background thread per image, the view is only
 * touched on the main thread, and a failed download leaves the view as it was (the caller sets a
 * placeholder before asking). No disk cache: a headshot is not worth a directory of files.
 */
final class Photos {
    private Photos() {}

    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(64);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static Bitmap cached(String url) { return url == null || url.isEmpty() ? null : CACHE.get(url); }

    static void into(ImageView view, String url, int px) {
        if (view == null) return;
        Bitmap hit = cached(url);
        if (hit != null) { view.setImageBitmap(hit); return; }
        if (url == null || url.isEmpty() || !url.startsWith("https://")) return;
        final int size = px <= 0 ? 220 : px;
        new Thread(() -> {
            Bitmap b = fetch(url, size);
            if (b == null) return;
            CACHE.put(url, b);
            MAIN.post(() -> {
                Object tag = view.getTag();
                if (tag == null || url.equals(tag)) view.setImageBitmap(b);   // the row was reused meanwhile
            });
        }, "Mi5gPhoto").start();
    }

    private static Bitmap fetch(String url, int px) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android TV; Mi5G TV)");
            if (c.getResponseCode() != 200) return null;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(c.getInputStream(), null, bounds);
            if (bounds.outWidth <= 0) return null;
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= px) sample *= 2;
            c.disconnect();
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android TV; Mi5G TV)");
            if (c.getResponseCode() != 200) return null;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            return BitmapFactory.decodeStream(c.getInputStream(), null, opts);
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
