package com.gathin.tvhome;

import static org.junit.Assert.*;

import android.content.Context;
import android.database.MatrixCursor;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/** 2.7 (issue #48): Continue Watching reads Watch Next, and says why when it cannot. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class WatchNextTest {
  private Context ctx() { return RuntimeEnvironment.getApplication(); }

  private static MatrixCursor programs() {
    String[] cols = {
        "title", "package_name", "intent_uri",
        "last_playback_position_millis", "duration_millis",
    };
    MatrixCursor c = new MatrixCursor(cols);
    // A half-watched episode: kept, with a progress bar.
    c.addRow(new Object[] {"  Example   Show ", "com.example.tv", "https://example.com/1", 100L, 1000L});
    // The same title in different spacing: one card, not two.
    c.addRow(new Object[] {"example show", "com.other.tv", "https://example.com/2", 0L, 0L});
    // No intent to open: dropped.
    c.addRow(new Object[] {"No intent", "com.example.tv", "", 0L, 0L});
    return c;
  }

  @Test public void watchNextRowsBecomeCardsWithProgress() {
    List<ContinueWatching.Item> items = ContinueWatching.dedupe(ContinueWatching.rows(programs(), false));
    assertEquals(1, items.size());
    assertEquals(10, items.get(0).progress());
    assertEquals("com.example.tv", items.get(0).pkg);
  }

  @Test public void aPreviewRowOnlyCountsWhileItIsPartWatched() {
    String[] cols = {"title", "package_name", "intent_uri",
        "last_playback_position_millis", "duration_millis"};
    MatrixCursor c = new MatrixCursor(cols);
    c.addRow(new Object[] {"Not started", "com.example.tv", "https://example.com/a", 0L, 1000L});
    c.addRow(new Object[] {"Finished", "com.example.tv", "https://example.com/b", 1000L, 1000L});
    c.addRow(new Object[] {"Half way", "com.example.tv", "https://example.com/c", 500L, 1000L});
    List<ContinueWatching.Item> items = ContinueWatching.rows(c, true);
    assertEquals(1, items.size());
    assertEquals("Half way", items.get(0).title);
    // Watch Next keeps a row that has no progress: it is the provider's own list, not a preview.
    assertEquals(2, ContinueWatching.rows(programs(), false).size());
  }

  @Test public void aMissingListLeavesTheRowOffInsteadOfCrashing() {
    assertTrue(ContinueWatching.rows(null, false).isEmpty());
    assertEquals("empty", ContinueWatching.reason(ctx()));
  }

  @Test public void posterArtIsReadForTheCard() {
    // 2.7.1 (issue #52): cards show the provider poster, thumbnail as the fallback column.
    String[] cols = {"title", "package_name", "intent_uri",
        "last_playback_position_millis", "duration_millis", "poster_art_uri", "thumbnail_uri"};
    MatrixCursor c = new MatrixCursor(cols);
    c.addRow(new Object[] {"Poster Show", "com.example.tv", "https://example.com/p", 10L, 100L,
        "content://posters/1", "content://thumbs/1"});
    c.addRow(new Object[] {"Thumb Show", "com.example.tv", "https://example.com/t", 10L, 100L,
        "", "content://thumbs/2"});
    c.addRow(new Object[] {"Bare Show", "com.example.tv", "https://example.com/b", 10L, 100L, "", ""});
    List<ContinueWatching.Item> items = ContinueWatching.rows(c, false);
    assertEquals(3, items.size());
    assertEquals("content://posters/1", items.get(0).poster);
    assertEquals("content://thumbs/2", items.get(1).poster);
    assertEquals("", items.get(2).poster);
  }

  @Test public void epgPermissionIsTheOneNamedInTheCatalogue() {
    // The name is the contract with the TV provider, not a local choice.
    assertEquals("com.android.providers.tv.permission.READ_EPG_DATA", ContinueWatching.EPG);
  }
}
