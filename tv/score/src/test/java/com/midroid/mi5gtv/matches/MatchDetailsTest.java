package com.midroid.mi5gtv.matches;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** 2.7: the line-ups, man of the match, commentary, previous meetings and red cards parsers.
 *  Robolectric for org.json, like EspnTest. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class MatchDetailsTest {
    private static String fixture(String name) {
        try (InputStream in = MatchDetailsTest.class.getClassLoader().getResourceAsStream(name)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while (in != null && (r = in.read(buf)) > 0) out.write(buf, 0, r);
            return out.toString(StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            throw new AssertionError("fixture " + name, e);
        }
    }

    private static String details() { return fixture("summary-details.json"); }

    @Test public void bothLineUpsCarryPhotoPositionAndRating() {
        List<Details.Player> squad = Details.rosters(details());
        assertEquals(3, squad.size());
        Details.Player vini = squad.get(0);
        assertEquals("Vinícius Júnior", vini.name);
        assertEquals("7", vini.jersey);
        assertEquals("LW", vini.position);
        assertTrue(vini.photo.startsWith("https://"));
        assertEquals("8.4", vini.ratingText());
        assertEquals(2, vini.stats.size());                 // rating is a field, not a stat row
        assertEquals("الأهداف", vini.stats.get(0)[0]);
        assertTrue(squad.get(1).photo.isEmpty());           // no headshot in the fixture
        assertEquals("7.2", squad.get(1).ratingText());
    }

    @Test public void theManOfTheMatchIsTheBestRated() {
        Details.Player motm = Details.manOfTheMatch(details());
        assertNotNull(motm);
        assertEquals("Vinícius Júnior", motm.name);
        // Without ratings the screen shows no card rather than a random player.
        assertNull(Details.manOfTheMatch("{\"rosters\":[{\"team\":{\"id\":\"1\"},\"roster\":[{\"athlete\":{\"displayName\":\"A\"}}]}]}"));
    }

    @Test public void commentaryKeepsTheClockAndDropsEmptyLines() {
        List<String> lines = Details.commentary(details());
        assertEquals(2, lines.size());
        assertEquals("90'  صافرة النهاية.", lines.get(0));
        assertEquals("67'  هدف لريال مدريد.", lines.get(1));
    }

    @Test public void previousMeetingsUseTheTeamNamesFromTheHeader() {
        List<String> h2h = Details.headToHead(details());
        assertEquals(2, h2h.size());
        assertEquals("2025  برشلونة × ريال مدريد  1 - 3", h2h.get(0));
    }

    @Test public void redCardsAreCountedPerSideAndYellowIsNotRed() {
        int[] red = Details.redCards(details());
        assertEquals(0, red[0]);   // home: only a yellow
        assertEquals(1, red[1]);   // away: the 71' red
    }

    @Test public void aBrokenDocumentIsAnEmptyScreenNotACrash() {
        for (String bad : new String[] {"", "{}", "[]", "not json", "null"}) {
            assertTrue(Details.rosters(bad).isEmpty());
            assertTrue(Details.commentary(bad).isEmpty());
            assertTrue(Details.headToHead(bad).isEmpty());
            assertEquals(0, Details.redCards(bad)[0] + Details.redCards(bad)[1]);
            assertNull(Details.manOfTheMatch(bad));
        }
    }
}
