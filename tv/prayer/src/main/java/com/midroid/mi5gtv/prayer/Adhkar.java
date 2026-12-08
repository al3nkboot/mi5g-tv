package com.midroid.mi5gtv.prayer;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Mi5G 2.7: the adhkar shown on the board and in the adhkar screen, read from assets/hisn.json.
 *
 * The text is asset-based and copied verbatim from «حصن المسلم» (Hisn al-Muslim); the app never rewrites
 * a dhikr. Each entry carries its own reference as the book prints it. The asset is the same file the
 * phone app ships: asellam/HisnElMuslim@872764ca (MIT).
 */
final class Adhkar {
    private Adhkar() {}

    /** The chapters the board rotates: morning, evening, sleep, waking, travel and the mosque. */
    static final String[] CHAPTERS = {"h12", "h13", "h14", "h0", "h24", "h26", "h27", "h107", "h130"};

    static final class Item {
        final String id, text, chapter, ref;

        Item(String id, String text, String chapter, String ref) {
            this.id = id; this.text = text; this.chapter = chapter; this.ref = ref;
        }

        /** The line under the text: «حصن المسلم — الباب — المرجع». */
        String citation() { return "حصن المسلم — " + chapter + " — " + ref; }
    }

    static List<Item> load(Context c) {
        try (InputStream in = c.getAssets().open("hisn.json")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
            return parse(out.toString("UTF-8"));
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    static List<Item> parse(String json) {
        List<Item> items = new ArrayList<>();
        try {
            JSONArray cats = new JSONObject(json).optJSONArray("categories");
            for (int i = 0; cats != null && i < cats.length(); i++) {
                JSONObject cat = cats.optJSONObject(i);
                if (cat == null) continue;
                String id = cat.optString("id", "");
                if (!wanted(id)) continue;
                String title = cat.optString("title", "");
                JSONArray rows = cat.optJSONArray("items");
                for (int k = 0; rows != null && k < rows.length(); k++) {
                    JSONObject row = rows.optJSONObject(k);
                    if (row == null) continue;
                    String text = row.optString("text", "").trim();
                    String ref = row.optString("ref", "").trim();
                    String rowId = row.optString("id", "");
                    if (text.isEmpty() || ref.isEmpty() || title.isEmpty() || rowId.isEmpty()) continue;
                    items.add(new Item(rowId, text, title, ref));
                }
            }
        } catch (Exception ignored) {
        }
        return items;
    }

    private static boolean wanted(String id) {
        for (String w : CHAPTERS) if (w.equals(id)) return true;
        return false;
    }

    /**
     * The dhikr of the moment: one per day, taken from the list in order, so the board shows a
     * different one tomorrow without pretending to know which dhikr the day calls for.
     */
    static Item today(List<Item> items, long dayNumber) {
        if (items.isEmpty()) return null;
        int i = (int) Math.floorMod(dayNumber, items.size());
        return items.get(i);
    }
}
