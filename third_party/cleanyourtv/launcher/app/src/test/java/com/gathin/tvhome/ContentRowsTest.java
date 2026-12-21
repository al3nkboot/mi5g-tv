package com.gathin.tvhome;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import org.junit.Test;

/** Home content rows: pure mapping of preview channels and local media to cards. */
public class ContentRowsTest {
    private static ContentRowLogic.PreviewRaw preview(long channel, String name, String pkg, String title) {
        return new ContentRowLogic.PreviewRaw(channel, name, pkg, title,
                "https://example.com/" + channel + "/" + title, "");
    }

    @Test public void previewGroupsByChannelAndDropsUnusableRows() {
        List<ContentRowLogic.PreviewRaw> raw = Arrays.asList(
                preview(1, "Movies", "com.example.tv", "Film A"),
                preview(1, "Movies", "com.example.tv", "Film B"),
                preview(2, "Kids", "com.kids.tv", "Cartoon"),
                preview(2, "Kids", "com.kids.tv", "Cartoon"),      // same intent: one card
                preview(3, "Broken", "not a package", "Nope"),     // invalid package
                new ContentRowLogic.PreviewRaw(4, "Empty", "com.example.tv", "  ", "https://x", ""),
                new ContentRowLogic.PreviewRaw(5, "NoIntent", "com.example.tv", "Title", "", ""));
        List<ContentRowLogic.Channel> channels = ContentRowLogic.previewChannels(
                raw, Collections.emptySet(), Collections.emptySet(), false);
        assertEquals(2, channels.size());
        assertEquals("Movies", channels.get(0).name);
        assertEquals(2, channels.get(0).cards.size());
        assertEquals(1, channels.get(1).cards.size());
    }

    @Test public void pinnedChannelsComeFirstAndHiddenOnesVanish() {
        List<ContentRowLogic.PreviewRaw> raw = Arrays.asList(
                preview(1, "First", "com.a.tv", "A"),
                preview(2, "Second", "com.b.tv", "B"),
                preview(3, "Third", "com.c.tv", "C"));
        List<ContentRowLogic.Channel> channels = ContentRowLogic.previewChannels(raw,
                new HashSet<>(Collections.singletonList("com.c.tv/3")),
                new HashSet<>(Collections.singletonList("com.b.tv/2")), false);
        assertEquals(2, channels.size());
        assertEquals("Third", channels.get(0).name);
        assertTrue(channels.get(0).pinned);
        assertEquals("First", channels.get(1).name);
    }

    @Test public void liteCapsChannelsAndCards() {
        List<ContentRowLogic.PreviewRaw> raw = new ArrayList<>();
        for (int ch = 1; ch <= 8; ch++)
            for (int i = 0; i < 20; i++) raw.add(preview(ch, "Ch" + ch, "com.example.tv", "T" + i));
        assertEquals(6, ContentRowLogic.previewChannels(raw,
                Collections.emptySet(), Collections.emptySet(), false).size());
        List<ContentRowLogic.Channel> lite = ContentRowLogic.previewChannels(raw,
                Collections.emptySet(), Collections.emptySet(), true);
        assertEquals(3, lite.size());
        assertEquals(6, lite.get(0).cards.size());
        assertEquals(12, ContentRowLogic.previewChannels(raw,
                Collections.emptySet(), Collections.emptySet(), false).get(0).cards.size());
    }

    @Test public void mediaIsNewestFirstDedupedAndCapped() {
        List<ContentRowLogic.MediaRaw> raw = new ArrayList<>();
        for (int i = 0; i < 30; i++)
            raw.add(new ContentRowLogic.MediaRaw("content://media/" + i, "clip" + i + ".mp4",
                    "video/mp4", 1000 + i, 60000));
        raw.add(new ContentRowLogic.MediaRaw("content://media/29", "clip29.mp4", "video/mp4", 9999, 1));
        raw.add(new ContentRowLogic.MediaRaw("content://media/doc", "notes.pdf", "application/pdf", 9999, 0));
        raw.add(new ContentRowLogic.MediaRaw("", "ghost.mp4", "video/mp4", 9999, 0));
        List<ContentRowLogic.MediaRaw> full = ContentRowLogic.mediaCards(raw, false);
        assertEquals(16, full.size());
        assertEquals("content://media/29", full.get(0).uri);
        assertEquals("clip29", full.get(0).title());
        assertEquals(8, ContentRowLogic.mediaCards(raw, true).size());
        // Photos belong in the row too; a name without extension stays as it is.
        List<ContentRowLogic.MediaRaw> photo = ContentRowLogic.mediaCards(Collections.singletonList(
                new ContentRowLogic.MediaRaw("content://media/p", "Holiday", "image/jpeg", 5, 0)), false);
        assertEquals("Holiday", photo.get(0).title());
        assertFalse(photo.get(0).video());
    }

    @Test public void refusalStatesAreNamedNotSilent() {
        assertEquals(ContentRowLogic.NO_PERMISSION, ContentRowLogic.status(false, true, false, 5));
        assertEquals(ContentRowLogic.REFUSED, ContentRowLogic.status(true, true, true, 0));
        assertEquals(ContentRowLogic.NO_PROVIDER, ContentRowLogic.status(true, false, false, 0));
        assertEquals(ContentRowLogic.EMPTY, ContentRowLogic.status(true, true, false, 0));
        assertEquals(ContentRowLogic.OK, ContentRowLogic.status(true, true, false, 1));
        assertEquals("no_permission", ContentRowLogic.reason(ContentRowLogic.NO_PERMISSION));
        assertEquals("no_provider", ContentRowLogic.reason(ContentRowLogic.NO_PROVIDER));
        assertEquals("refused", ContentRowLogic.reason(ContentRowLogic.REFUSED));
        assertEquals("empty", ContentRowLogic.reason(ContentRowLogic.EMPTY));
    }

    @Test public void durationLabels() {
        assertEquals("", ContentRowLogic.duration(0));
        assertEquals("1:05", ContentRowLogic.duration(65000));
        assertEquals("1:02:03", ContentRowLogic.duration(3723000));
    }

    @Test public void nullAndEmptyInputsStayEmpty() {
        assertTrue(ContentRowLogic.previewChannels(null, null, null, false).isEmpty());
        assertTrue(ContentRowLogic.mediaCards(null, true).isEmpty());
    }
}
