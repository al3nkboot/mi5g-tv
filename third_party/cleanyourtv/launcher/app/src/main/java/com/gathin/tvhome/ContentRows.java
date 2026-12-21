package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.tvprovider.media.tv.TvContractCompat;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Home content rows beside Continue Watching: preview-channel rows (TvContract PreviewPrograms,
 * one row per channel, pinnable/hideable) and an optional local-media row (MediaStore video and
 * photos, including removable/USB volumes MediaStore has indexed). Both are opt-in, read only
 * local provider data, and stay off with a stated reason when a provider refuses — never a crash
 * and never a silent empty row. Pure mapping lives in ContentRowLogic.
 */
final class ContentRows {
    static final String PREVIEW_KEY = "mi5g_preview_rows";
    static final String MEDIA_KEY = "mi5g_local_media_row";
    static final String PINNED_KEY = "mi5g_preview_pinned";
    static final String HIDDEN_KEY = "mi5g_preview_hidden";
    private static final long CACHE_MS = 5 * 60 * 1000L; // no repeated media/provider scans

    private ContentRows() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
    }
    static boolean previewEnabled(Context c) { return prefs(c).getBoolean(PREVIEW_KEY, false); }
    static boolean mediaEnabled(Context c) { return prefs(c).getBoolean(MEDIA_KEY, false); }
    static Set<String> pinned(Context c) { return new HashSet<>(prefs(c).getStringSet(PINNED_KEY, Collections.emptySet())); }
    static Set<String> hidden(Context c) { return new HashSet<>(prefs(c).getStringSet(HIDDEN_KEY, Collections.emptySet())); }

    /** Cycle one channel: shown -> pinned -> hidden -> shown. */
    static void cycleChannel(Context c, String key) {
        Set<String> pin = pinned(c), hide = hidden(c);
        if (pin.remove(key)) hide.add(key);
        else if (!hide.remove(key)) pin.add(key);
        prefs(c).edit().putStringSet(PINNED_KEY, pin).putStringSet(HIDDEN_KEY, hide).apply();
        invalidate();
    }

    static String[] mediaPermissions() {
        return Build.VERSION.SDK_INT >= 33
                ? new String[]{"android.permission.READ_MEDIA_VIDEO", "android.permission.READ_MEDIA_IMAGES"}
                : new String[]{"android.permission.READ_EXTERNAL_STORAGE"};
    }
    private static boolean granted(Context c, String permission) {
        return c.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }
    static boolean mediaPermission(Context c) {
        for (String p : mediaPermissions()) if (granted(c, p)) return true; // one kind is enough to fill the row
        return false;
    }

    // ---- cached reads ----------------------------------------------------------------------------

    private static volatile List<ContentRowLogic.Channel> previewCache;
    private static volatile List<ContentRowLogic.MediaRaw> mediaCache;
    private static volatile int previewStatus = ContentRowLogic.EMPTY, mediaStatus = ContentRowLogic.EMPTY;
    private static volatile long previewAt, mediaAt;

    static void invalidate() { previewAt = 0; mediaAt = 0; }
    static int previewStatus(Context c) { return previewEnabled(c) ? previewStatus : ContentRowLogic.EMPTY; }
    static int mediaStatus(Context c) { return mediaEnabled(c) ? mediaStatus : ContentRowLogic.EMPTY; }

    static List<ContentRowLogic.Channel> readPreview(Context c) {
        List<ContentRowLogic.PreviewRaw> raw = readPreviewRaw(c);
        List<ContentRowLogic.Channel> out = ContentRowLogic.previewChannels(
                raw, pinned(c), hidden(c), EffectsMode.lite(c));
        if (previewStatus == ContentRowLogic.OK || previewStatus == ContentRowLogic.EMPTY)
            previewStatus = ContentRowLogic.status(true, true, false, out.size());
        return out;
    }

    private static List<ContentRowLogic.PreviewRaw> readPreviewRaw(Context c) {
        if (!granted(c, "android.permission.READ_TV_LISTINGS")) {
            previewStatus = ContentRowLogic.NO_PERMISSION;
            return Collections.emptyList();
        }
        boolean refused = false, provider = false;
        Map<Long, String[]> channels = new LinkedHashMap<>(); // id -> {name, pkg}
        try (Cursor cur = c.getContentResolver().query(TvContractCompat.Channels.CONTENT_URI, null, null, null, null)) {
            if (cur != null) {
                provider = true;
                int n = 0;
                while (n++ < 200 && cur.moveToNext()) {
                    if (!"TYPE_PREVIEW".equals(str(cur, "type"))) continue;
                    channels.put(num(cur, "_id"), new String[]{str(cur, "display_name"), str(cur, "package_name")});
                }
            }
        } catch (SecurityException denied) { refused = true; }
          catch (RuntimeException ignored) { /* provider may not exist on vendor firmware */ }
        List<ContentRowLogic.PreviewRaw> raw = new ArrayList<>();
        if (provider && !channels.isEmpty()) {
            try (Cursor cur = c.getContentResolver().query(TvContractCompat.PreviewPrograms.CONTENT_URI, null, null, null, null)) {
                int n = 0;
                while (cur != null && n++ < 300 && cur.moveToNext()) {
                    long channelId = num(cur, "channel_id");
                    String[] ch = channels.get(channelId);
                    if (ch == null) continue; // a program whose channel is not a preview channel
                    String pkg = str(cur, "package_name");
                    if (pkg.isEmpty()) pkg = ch[1];
                    String poster = str(cur, "poster_art_uri");
                    if (poster.isEmpty()) poster = str(cur, "thumbnail_uri");
                    raw.add(new ContentRowLogic.PreviewRaw(channelId, ch[0], pkg,
                            str(cur, "title"), str(cur, "intent_uri"), poster));
                }
            } catch (SecurityException denied) { refused = true; }
              catch (RuntimeException ignored) { provider = false; }
        }
        previewStatus = ContentRowLogic.status(true, provider, refused, raw.size());
        return raw;
    }

    /** Every channel the provider offers (for the pin/hide picker), hidden ones included. */
    static List<ContentRowLogic.Channel> allChannels(Context c) {
        return ContentRowLogic.previewChannels(readPreviewRaw(c), pinned(c),
                Collections.emptySet(), false, 32);
    }

    static List<ContentRowLogic.MediaRaw> readMedia(Context c) {
        if (!mediaPermission(c)) {
            mediaStatus = ContentRowLogic.NO_PERMISSION;
            return Collections.emptyList();
        }
        boolean refused = false, provider = false;
        List<ContentRowLogic.MediaRaw> raw = new ArrayList<>();
        // {collection, hasDuration}: Images has no duration column, asking for it fails the query.
        List<Object[]> sources = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 29) {
            for (String volume : MediaStore.getExternalVolumeNames(c)) {
                sources.add(new Object[]{MediaStore.Video.Media.getContentUri(volume), true});
                sources.add(new Object[]{MediaStore.Images.Media.getContentUri(volume), false});
            }
        } else {
            sources.add(new Object[]{MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true});
            sources.add(new Object[]{MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false});
        }
        for (Object[] source : sources) {
            Uri collection = (Uri) source[0];
            String[] projection = (Boolean) source[1]
                    ? new String[]{"_id", "display_name", "mime_type", "date_modified", "duration"}
                    : new String[]{"_id", "display_name", "mime_type", "date_modified"};
            try (Cursor cur = c.getContentResolver().query(collection, projection, null, null,
                    "date_modified DESC")) {
                if (cur == null) continue;
                provider = true;
                int n = 0;
                while (n++ < 100 && cur.moveToNext()) {
                    long id = num(cur, "_id");
                    if (id <= 0) continue;
                    raw.add(new ContentRowLogic.MediaRaw(
                            Uri.withAppendedPath(collection, String.valueOf(id)).toString(),
                            str(cur, "display_name"), str(cur, "mime_type"),
                            num(cur, "date_modified"), num(cur, "duration")));
                }
            } catch (SecurityException denied) { refused = true; }
              catch (RuntimeException ignored) { /* a volume without a provider (unmounted USB) */ }
        }
        List<ContentRowLogic.MediaRaw> out = ContentRowLogic.mediaCards(raw, EffectsMode.lite(c));
        mediaStatus = ContentRowLogic.status(true, provider, refused && out.isEmpty(), out.size());
        return out;
    }

    private static String str(Cursor c, String key) {
        int i = c.getColumnIndex(key);
        return i < 0 || c.isNull(i) ? "" : c.getString(i);
    }
    private static long num(Cursor c, String key) {
        int i = c.getColumnIndex(key);
        return i < 0 || c.isNull(i) ? 0 : c.getLong(i);
    }

    // ---- Home binding ----------------------------------------------------------------------------

    static void refresh(Activity a, LinearLayout previewBox, LinearLayout mediaBox) {
        boolean kids = KidsProfile.on(a);
        previewBox.removeAllViews(); previewBox.setVisibility(View.GONE);
        mediaBox.removeAllViews(); mediaBox.setVisibility(View.GONE);
        if (kids) return;
        long now = System.currentTimeMillis();
        if (previewEnabled(a)) {
            if (previewCache != null && now - previewAt < CACHE_MS) bindPreview(a, previewBox, previewCache);
            else new Thread(() -> {
                List<ContentRowLogic.Channel> channels = readPreview(a);
                previewCache = channels; previewAt = System.currentTimeMillis();
                a.runOnUiThread(() -> { if (alive(a) && previewEnabled(a)) bindPreview(a, previewBox, channels); });
            }, "Mi5gPreviewRows").start();
        }
        if (mediaEnabled(a)) {
            if (mediaCache != null && now - mediaAt < CACHE_MS) bindMedia(a, mediaBox, mediaCache);
            else new Thread(() -> {
                List<ContentRowLogic.MediaRaw> items = readMedia(a);
                mediaCache = items; mediaAt = System.currentTimeMillis();
                a.runOnUiThread(() -> { if (alive(a) && mediaEnabled(a)) bindMedia(a, mediaBox, items); });
            }, "Mi5gLocalMedia").start();
        }
    }

    private static boolean alive(Activity a) { return !a.isFinishing() && !a.isDestroyed(); }

    static void bindPreview(Activity a, LinearLayout box, List<ContentRowLogic.Channel> channels) {
        box.removeAllViews();
        if (channels.isEmpty()) { bindReason(a, box, R.string.mi5g_preview_rows, previewStatus); return; }
        box.setVisibility(View.VISIBLE);
        for (ContentRowLogic.Channel channel : channels) {
            box.addView(label(a, channel.name));
            LinearLayout row = cardRow(a, box);
            for (ContentRowLogic.PreviewRaw card : channel.cards) {
                row.addView(card(a, card.title, channel.name, card.poster, channel.pkg,
                        () -> ContinueWatching.open(a, new ContinueWatching.Item(
                                card.title, card.pkg, card.intentUri, 0, 0, card.poster))));
            }
        }
    }

    static void bindMedia(Activity a, LinearLayout box, List<ContentRowLogic.MediaRaw> items) {
        box.removeAllViews();
        if (items.isEmpty()) { bindReason(a, box, R.string.mi5g_local_media, mediaStatus); return; }
        box.setVisibility(View.VISIBLE);
        box.addView(label(a, a.getString(R.string.mi5g_local_media)));
        LinearLayout row = cardRow(a, box);
        for (ContentRowLogic.MediaRaw item : items) {
            String sub = item.video() ? ContentRowLogic.duration(item.durationMillis) : "";
            row.addView(card(a, item.title(), sub, item.uri, null, () -> openMedia(a, item)));
        }
    }

    /** Enabled but unavailable: one muted line naming the reason, not a silent empty row. */
    private static void bindReason(Activity a, LinearLayout box, int titleRes, int status) {
        int reason = status == ContentRowLogic.NO_PERMISSION ? R.string.mi5g_row_no_permission
                : status == ContentRowLogic.REFUSED ? R.string.mi5g_row_refused
                : status == ContentRowLogic.NO_PROVIDER ? R.string.mi5g_row_no_provider
                : R.string.mi5g_row_empty;
        TextView line = new TextView(a);
        line.setText(a.getString(titleRes) + " — " + a.getString(reason));
        line.setTypeface(a.getResources().getFont(R.font.cairo));
        line.setTextColor(0xFF9DB8B4);
        line.setTextSize(14);
        line.setFocusable(false);
        box.addView(line);
        box.setVisibility(View.VISIBLE);
    }

    private static TextView label(Activity a, CharSequence text) {
        TextView label = new TextView(a);
        label.setText(text);
        label.setTypeface(a.getResources().getFont(R.font.cairo));
        label.setTextColor(0xFFD4AF37);
        label.setTextSize(17);
        label.setMaxLines(1);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return label;
    }

    private static LinearLayout cardRow(Activity a, LinearLayout box) {
        HorizontalScrollView scroll = new HorizontalScrollView(a);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(a);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);
        scroll.addView(row);
        box.addView(scroll);
        return row;
    }

    private static View card(Activity a, String title, String subtitle, String artUri, String pkg, Runnable open) {
        float d = a.getResources().getDisplayMetrics().density;
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding((int) (8 * d), (int) (8 * d), (int) (8 * d), (int) (8 * d));
        card.setBackgroundResource(R.drawable.glass_panel);
        card.setFocusable(true);
        card.setClickable(true);
        card.setContentDescription(title);
        ImageView art = new ImageView(a);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setContentDescription(title);
        card.addView(art, new LinearLayout.LayoutParams((int) (204 * d), (int) (115 * d)));
        loadArt(a, art, artUri, pkg);
        TextView t = new TextView(a);
        t.setText(title);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setTextSize(16);
        t.setTypeface(a.getResources().getFont(R.font.cairo));
        t.setTextColor(0xFFFFFFFF);
        t.setPadding(0, (int) (6 * d), 0, 0);
        card.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(a);
            sub.setText(subtitle);
            sub.setMaxLines(1);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sub.setTextSize(13);
            sub.setTypeface(a.getResources().getFont(R.font.cairo));
            sub.setTextColor(0xFFCCCCCC);
            card.addView(sub);
        }
        card.setOnFocusChangeListener((v, f) -> v.setBackgroundColor(f ? 0xFF0E6F66 : 0xFF12302E));
        card.setOnClickListener(v -> open.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                (int) (220 * d), LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins((int) (4 * d), 0, (int) (4 * d), 0);
        card.setLayoutParams(lp);
        return card;
    }

    /** Artwork off the UI thread at card size; Lite mode skips decoding entirely. */
    private static void loadArt(Activity a, ImageView art, String uri, String pkg) {
        art.setTag(uri);
        if (pkg != null) {
            android.graphics.drawable.Drawable fallback = null;
            try { fallback = a.getPackageManager().getApplicationBanner(pkg); } catch (Exception ignored) {}
            if (fallback == null) try { fallback = a.getPackageManager().getApplicationIcon(pkg); } catch (Exception ignored) {}
            if (fallback != null) art.setImageDrawable(fallback);
        } else {
            art.setImageResource(R.drawable.ic_image);
        }
        if (uri == null || uri.isEmpty() || EffectsMode.lite(a)) return;
        new Thread(() -> {
            Bitmap bmp = null;
            try {
                if (pkg == null && Build.VERSION.SDK_INT >= 29) {
                    bmp = a.getContentResolver().loadThumbnail(Uri.parse(uri),
                            new android.util.Size(408, 230), null);
                } else {
                    try (InputStream in = a.getContentResolver().openInputStream(Uri.parse(uri))) {
                        if (in != null) {
                            BitmapFactory.Options o = new BitmapFactory.Options();
                            o.inSampleSize = 2;
                            bmp = BitmapFactory.decodeStream(in, null, o);
                        }
                    }
                }
            } catch (Exception ignored) { /* artwork that will not load leaves the fallback */ }
            if (bmp == null) return;
            Bitmap shown = bmp;
            a.runOnUiThread(() -> { if (uri.equals(art.getTag())) art.setImageBitmap(shown); });
        }, "Mi5gContentArt").start();
    }

    static void openMedia(Context c, ContentRowLogic.MediaRaw item) {
        Intent view = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(Uri.parse(item.uri), item.mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(view);
        } catch (RuntimeException noPlayer) {
            Toast.makeText(c, R.string.mi5g_no_player, Toast.LENGTH_LONG).show();
        }
    }
}
