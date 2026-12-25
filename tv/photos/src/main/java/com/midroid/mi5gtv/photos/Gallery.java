package com.midroid.mi5gtv.photos;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.List;

/**
 * قراءة عناصر المعرض من MediaStore: الصور (JPEG/PNG/WebP) ومقاطع MP4، بالترتيب الزمني تنازلياً
 * (الأحدث أولاً) بلا استعلام ميتاداتا إضافي. بلا إنترنت؛ القراءة يحتاج أذونات الوسائط
 * التي يمنحها الهاتف عبر ADB (photosGrantLines).
 */
final class Gallery {
    private Gallery() {}

    /** عنصر واحد في العرض: uri للتشغيل، وtrue للصور وfalse لمقاطع الفيديو. */
    static final class Item {
        final Uri uri;
        final boolean image;

        Item(Uri uri, boolean image) {
            this.uri = uri;
            this.image = image;
        }
    }

    static List<Item> load(Context ctx) {
        List<Item> out = new ArrayList<>();
        out.addAll(query(ctx, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true));
        out.addAll(query(ctx, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, false));
        return out;
    }

    private static List<Item> query(Context ctx, Uri collection, boolean image) {
        List<Item> out = new ArrayList<>();
        String[] proj = {MediaStore.MediaColumns._ID};
        try (Cursor c = ctx.getContentResolver().query(collection, proj, null, null,
                MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            if (c == null) return out;
            while (c.moveToNext()) {
                long id = c.getLong(0);
                out.add(new Item(ContentUris.withAppendedId(collection, id), image));
                if (out.size() >= MAX_ITEMS) return out;
            }
        } catch (RuntimeException ignored) {
            // بلا إذن: قائمة فارغة والشاشة تُظهر جملة «لا توجد صور» بدل الانهيار.
        }
        return out;
    }

    /** سقف العناصر: مئة عنصر تكفي جولة عرض على تلفاز بذاكرة 1 جيجابايت. */
    static final int MAX_ITEMS = 100;
}
