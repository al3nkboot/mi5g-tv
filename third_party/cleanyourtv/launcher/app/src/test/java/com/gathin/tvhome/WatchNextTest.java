package com.gathin.tvhome;

import static org.junit.Assert.*;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;
import android.database.MatrixCursor;
import android.net.Uri;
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

  // #48 prototype: newest first, and a duplicate title keeps its most recently engaged row.
  @Test public void newestFirstAndDedupeKeepsNewest() {
    String[] cols = {"title", "package_name", "intent_uri",
        "last_playback_position_millis", "duration_millis", "last_engagement_time_millis"};
    MatrixCursor c = new MatrixCursor(cols);
    c.addRow(new Object[] {"Older Show", "com.example.tv", "https://example.com/old", 10L, 100L, 1000L});
    c.addRow(new Object[] {"Newest Show", "com.example.tv", "https://example.com/new", 10L, 100L, 3000L});
    // Same title as the first row but engaged later, from another app: this row wins the card.
    c.addRow(new Object[] {"older show", "com.other.tv", "https://example.com/old2", 50L, 100L, 2000L});
    // No engagement time (preview/vendor row): sorts last, never displaces a Watch Next row.
    c.addRow(new Object[] {"Unknown Time", "com.example.tv", "https://example.com/u", 10L, 100L, 0L});
    List<ContinueWatching.Item> items = ContinueWatching.dedupe(ContinueWatching.rows(c, false));
    assertEquals(3, items.size());
    assertEquals("Newest Show", items.get(0).title);
    assertEquals("com.other.tv", items.get(1).pkg);
    assertEquals(50, items.get(1).progress());
    assertEquals("Unknown Time", items.get(2).title);
  }

  @Test public void episodeSubtitleFromWhicheverPartsExist() {
    assertEquals("S1 E2 \u00b7 Pilot", ContinueWatching.subtitle(1, 2, " Pilot "));
    assertEquals("E3", ContinueWatching.subtitle(0, 3, ""));
    assertEquals("Finale", ContinueWatching.subtitle(0, 0, "Finale"));
    assertEquals("", ContinueWatching.subtitle(0, 0, "  "));
    String[] cols = {"title", "package_name", "intent_uri",
        "last_playback_position_millis", "duration_millis",
        "season_number", "episode_number", "episode_title"};
    MatrixCursor c = new MatrixCursor(cols);
    c.addRow(new Object[] {"Show", "com.example.tv", "https://example.com/s", 10L, 100L, 2L, 5L, "The Turn"});
    assertEquals("S2 E5 \u00b7 The Turn", ContinueWatching.rows(c, false).get(0).subtitle);
    // A provider without the episode/engagement columns still yields a card, with neither.
    List<ContinueWatching.Item> bare = ContinueWatching.rows(programs(), false);
    assertEquals("", bare.get(0).subtitle);
    assertEquals(0, bare.get(0).engaged);
  }

  @Test public void epgPermissionIsTheOneNamedInTheCatalogue() {
    // The name is the contract with the TV provider, not a local choice.
    assertEquals("com.android.providers.tv.permission.READ_EPG_DATA", ContinueWatching.EPG);
  }

  // 2.7.2: open() keeps the provider's intent (component/extras/action/...), confined to the
  // row's package. Test URIs round-trip a real intent, as the publishing app writes them.
  private static String uri(Intent i) { return i.toUri(Intent.URI_INTENT_SCHEME); }
  private static ContinueWatching.Item item(String uri) {
    return new ContinueWatching.Item("Show", "com.example.tv", uri, 0, 0);
  }
  private static Intent player() {
    return new Intent("com.example.PLAY")
        .setComponent(new ComponentName("com.example.tv", "com.example.tv.PlayerActivity"))
        .setDataAndType(Uri.parse("https://example.com/1"), "video/mp4")
        .addCategory(Intent.CATEGORY_DEFAULT)
        .putExtra("contentId", "42").putExtra("position", 123L);
  }

  @Test public void openIntentKeepsComponentAndExtras() {
    Intent out = ContinueWatching.intentFor(item(uri(player())));
    assertNotNull(out);
    assertEquals(new ComponentName("com.example.tv", "com.example.tv.PlayerActivity"), out.getComponent());
    assertEquals("com.example.PLAY", out.getAction());
    assertEquals(Uri.parse("https://example.com/1"), out.getData());
    assertEquals("video/mp4", out.getType());
    assertTrue(out.hasCategory(Intent.CATEGORY_DEFAULT));
    assertEquals("42", out.getStringExtra("contentId"));
    assertEquals(123L, out.getLongExtra("position", -1L));
    assertEquals("com.example.tv", out.getPackage());
    assertTrue((out.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);
  }

  @Test public void componentOnlyIntentIsLaunchable() {
    // No data at all: the pre-2.7.2 open() dropped these, so the card was always dead.
    Intent in = new Intent().setComponent(
        new ComponentName("com.example.tv", "com.example.tv.PlayerActivity"))
        .putExtra("contentId", "42");
    Intent out = ContinueWatching.intentFor(item(uri(in)));
    assertNotNull(out);
    assertEquals("com.example.tv.PlayerActivity", out.getComponent().getClassName());
    assertEquals("42", out.getStringExtra("contentId"));
    assertNull(out.getData());
  }

  @Test public void dataOnlyIntentStillViews() {
    Intent out = ContinueWatching.intentFor(item("https://example.com/1"));
    assertNotNull(out);
    assertNull(out.getComponent());
    assertEquals(Intent.ACTION_VIEW, out.getAction());
    assertEquals(Uri.parse("https://example.com/1"), out.getData());
    assertEquals("com.example.tv", out.getPackage());
  }

  @Test public void foreignComponentIsStrippedToViewFallback() {
    Intent in = new Intent().setComponent(new ComponentName("com.other.tv", "com.other.tv.Player"))
        .setData(Uri.parse("https://example.com/1")).putExtra("contentId", "42");
    Intent out = ContinueWatching.intentFor(item(uri(in)));
    assertNotNull(out);
    assertNull(out.getComponent());
    assertEquals("com.example.tv", out.getPackage());
    assertEquals(Intent.ACTION_VIEW, out.getAction());
    // A foreign component with no data leaves nothing to aim at.
    Intent bare = new Intent().setComponent(new ComponentName("com.other.tv", "com.other.tv.Player"));
    assertNull(ContinueWatching.intentFor(item(uri(bare))));
  }

  @Test public void blockedSchemesStayBlocked() {
    Intent bare = new Intent(Intent.ACTION_VIEW, Uri.parse("file:///etc/passwd"));
    assertNull(ContinueWatching.intentFor(item(uri(bare))));
    // Even aimed at the row's own exported activity, the blocklist does not weaken.
    Intent aimed = new Intent(Intent.ACTION_VIEW, Uri.parse("file:///etc/passwd"))
        .setComponent(new ComponentName("com.example.tv", "com.example.tv.PlayerActivity"));
    assertNull(ContinueWatching.intentFor(item(uri(aimed))));
  }

  @Test public void grantFlagsAndSelectorAreStripped() {
    Intent in = player().addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    in.setSelector(new Intent(Intent.ACTION_VIEW, Uri.parse("https://other.example/")));
    Intent out = ContinueWatching.intentFor(item(uri(in)));
    assertNotNull(out);
    assertEquals(0, out.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION
        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION));
    assertTrue((out.getFlags() & Intent.FLAG_ACTIVITY_CLEAR_TOP) != 0);
    assertNull(out.getSelector());
    assertNull(out.getClipData());
  }

  @Test public void garbageUriIsNull() {
    assertNull(ContinueWatching.intentFor(item("not an intent")));
    assertNull(ContinueWatching.intentFor(item("")));
  }

  private void installPlayer(boolean exported) {
    PackageInfo pi = new PackageInfo();
    pi.packageName = "com.example.tv";
    pi.applicationInfo = new ApplicationInfo();
    pi.applicationInfo.packageName = pi.packageName;
    pi.applicationInfo.nonLocalizedLabel = "Example TV";
    pi.applicationInfo.enabled = true;
    ActivityInfo ai = new ActivityInfo();
    ai.packageName = pi.packageName;
    ai.name = "com.example.tv.PlayerActivity";
    ai.exported = exported;
    ai.applicationInfo = pi.applicationInfo;
    pi.activities = new ActivityInfo[] {ai};
    Shadows.shadowOf(ctx().getPackageManager()).installPackage(pi);
    ResolveInfo ri = new ResolveInfo();
    ri.activityInfo = ai;
    Shadows.shadowOf(ctx().getPackageManager())
        .addResolveInfoForIntent(ContinueWatching.intentFor(item(uri(player()))), ri);
  }

  @Test public void openStartsTheProviderIntent() {
    installPlayer(true);
    ContinueWatching.open(ctx(), item(uri(player())));
    Intent started = Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity();
    assertNotNull(started);
    assertEquals(new ComponentName("com.example.tv", "com.example.tv.PlayerActivity"),
        started.getComponent());
    assertEquals("42", started.getStringExtra("contentId"));
  }

  @Test public void openFallsBackWhenTargetNotExported() {
    installPlayer(false);
    // The package's plain VIEW handler, which the pre-2.7.2 behaviour would have used.
    ResolveInfo ri = new ResolveInfo();
    ri.activityInfo = new ActivityInfo();
    ri.activityInfo.packageName = "com.example.tv";
    ri.activityInfo.name = "com.example.tv.MainActivity";
    ri.activityInfo.exported = true;
    Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/1"))
        .setPackage("com.example.tv");
    Shadows.shadowOf(ctx().getPackageManager()).addResolveInfoForIntent(view, ri);
    ContinueWatching.open(ctx(), item(uri(player())));
    Intent started = Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity();
    assertNotNull(started);
    assertEquals(Intent.ACTION_VIEW, started.getAction());
    assertEquals(Uri.parse("https://example.com/1"), started.getData());
    assertNull(started.getStringExtra("contentId"));   // the fallback carries no extras
  }
}
