package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Home content rows (preview channels + local media): the pure mapping from provider rows to
 * cards, kept free of Android types so it is unit-tested on the JVM. ContentRows does the
 * querying and binding; Continue Watching (Watch Next) stays its own row beside these.
 */
final class ContentRowLogic {
    private ContentRowLogic() {}

    // Why a row shows nothing. The row stays off and Settings (and a muted line on Home) name
    // the reason instead of an empty row appearing or silently vanishing.
    static final int OK = 0, NO_PERMISSION = 1, NO_PROVIDER = 2, EMPTY = 3, REFUSED = 4;

    /** Lite mode shows fewer cards and decodes no artwork; full mode is still capped. */
    static int maxChannels(boolean lite) { return lite ? 3 : 6; }
    static int maxCardsPerChannel(boolean lite) { return lite ? 6 : 12; }
    static int maxMedia(boolean lite) { return lite ? 8 : 16; }

    static int status(boolean permission, boolean providerPresent, boolean refused, int count) {
        if (!permission) return NO_PERMISSION;
        if (refused) return REFUSED;
        if (!providerPresent) return NO_PROVIDER;
        return count > 0 ? OK : EMPTY;
    }

    static String reason(int status) {
        switch (status) {
            case OK: return "ok";
            case NO_PERMISSION: return "no_permission";
            case NO_PROVIDER: return "no_provider";
            case REFUSED: return "refused";
            default: return "empty";
        }
    }

    /** One preview program as the TV provider published it. */
    static final class PreviewRaw {
        final long channelId;
        final String channelName, pkg, title, intentUri, poster;
        PreviewRaw(long channelId, String channelName, String pkg, String title, String intentUri, String poster) {
            this.channelId = channelId;
            this.channelName = clean(channelName, 80);
            this.pkg = pkg == null ? "" : pkg;
            this.title = clean(title, 512);
            this.intentUri = intentUri == null ? "" : intentUri.trim();
            this.poster = poster == null ? "" : poster.trim();
        }
        /** The stable key pin/hide is stored under: channel id alone is per-device, so add the app. */
        String channelKey() { return pkg + "/" + channelId; }
    }

    static final class Channel {
        final String key, name, pkg;
        final boolean pinned;
        final List<PreviewRaw> cards;
        Channel(String key, String name, String pkg, boolean pinned, List<PreviewRaw> cards) {
            this.key = key; this.name = name; this.pkg = pkg; this.pinned = pinned;
            this.cards = Collections.unmodifiableList(cards);
        }
    }

    /**
     * Preview programs grouped into one row per channel. Hidden channels are dropped, pinned
     * channels come first (provider order kept inside each group), rows without a title, a valid
     * package or an intent to open never become cards, and both caps hold.
     */
    static List<Channel> previewChannels(List<PreviewRaw> raw, Set<String> pinned, Set<String> hidden, boolean lite) {
        return previewChannels(raw, pinned, hidden, lite, maxChannels(lite));
    }

    static List<Channel> previewChannels(List<PreviewRaw> raw, Set<String> pinned, Set<String> hidden,
                                         boolean lite, int channelCap) {
        LinkedHashMap<String, List<PreviewRaw>> byChannel = new LinkedHashMap<>();
        LinkedHashMap<String, PreviewRaw> first = new LinkedHashMap<>();
        if (raw != null) {
            for (PreviewRaw r : raw) {
                if (r == null || r.title.isEmpty() || r.intentUri.isEmpty() || !HomeLayout.validPackage(r.pkg)) continue;
                String key = r.channelKey();
                if (hidden != null && hidden.contains(key)) continue;
                List<PreviewRaw> cards = byChannel.get(key);
                if (cards == null) { cards = new ArrayList<>(); byChannel.put(key, cards); first.put(key, r); }
                boolean dup = false;
                for (PreviewRaw c : cards) dup |= c.intentUri.equals(r.intentUri);
                if (!dup && cards.size() < maxCardsPerChannel(lite)) cards.add(r);
            }
        }
        List<Channel> out = new ArrayList<>();
        for (int pass = 0; pass < 2 && out.size() < channelCap; pass++) {
            for (String key : byChannel.keySet()) {
                boolean pin = pinned != null && pinned.contains(key);
                if ((pass == 0) != pin) continue;
                if (out.size() >= channelCap) break;
                PreviewRaw f = first.get(key);
                String name = f.channelName.isEmpty() ? f.pkg : f.channelName;
                out.add(new Channel(key, name, f.pkg, pin, byChannel.get(key)));
            }
        }
        return out;
    }

    /** One local media item (device storage or a removable/USB volume, as MediaStore indexes it). */
    static final class MediaRaw {
        final String uri, name, mime;
        final long modifiedSeconds, durationMillis;
        MediaRaw(String uri, String name, String mime, long modifiedSeconds, long durationMillis) {
            this.uri = uri == null ? "" : uri.trim();
            this.name = clean(name, 200);
            this.mime = mime == null ? "" : mime.trim().toLowerCase(Locale.ROOT);
            this.modifiedSeconds = Math.max(0, modifiedSeconds);
            this.durationMillis = Math.max(0, durationMillis);
        }
        boolean video() { return mime.startsWith("video/"); }
        /** Display title: the file name without its extension, never empty. */
        String title() {
            String n = name;
            int dot = n.lastIndexOf('.');
            if (dot > 0) n = n.substring(0, dot);
            return n.trim().isEmpty() ? uri : n.trim();
        }
    }

    /** Newest first, one card per item (the same file indexed on two volumes shows once), capped. */
    static List<MediaRaw> mediaCards(List<MediaRaw> raw, boolean lite) {
        List<MediaRaw> sorted = new ArrayList<>();
        if (raw != null) {
            for (MediaRaw m : raw) {
                if (m == null || m.uri.isEmpty() || !(m.video() || m.mime.startsWith("image/"))) continue;
                boolean dup = false;
                for (MediaRaw s : sorted) dup |= s.uri.equals(m.uri);
                if (!dup) sorted.add(m);
            }
        }
        sorted.sort((a, b) -> Long.compare(b.modifiedSeconds, a.modifiedSeconds)); // stable
        return sorted.subList(0, Math.min(maxMedia(lite), sorted.size()));
    }

    /** "12:34" / "1:02:03" for a video card; "" when the provider gave no duration. */
    static String duration(long millis) {
        if (millis <= 0) return "";
        long s = millis / 1000, h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec)
                     : String.format(Locale.ROOT, "%d:%02d", m, sec);
    }

    private static String clean(String s, int max) {
        if (s == null) return "";
        String t = s.trim().replaceAll("\\s+", " ");
        return t.length() > max ? t.substring(0, max) : t;
    }
}
