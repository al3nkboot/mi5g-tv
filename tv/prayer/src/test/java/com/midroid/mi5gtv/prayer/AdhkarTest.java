package com.midroid.mi5gtv.prayer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** 2.7: the adhkar are the book's own words, with the book's own references. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34)
public class AdhkarTest {
    private List<Adhkar.Item> items() {
        Context c = RuntimeEnvironment.getApplication();
        return Adhkar.load(c);
    }

    @Test public void theAssetLoadsWithItsChapters() {
        List<Adhkar.Item> items = items();
        assertFalse("hisn.json must ship with the app", items.isEmpty());
        for (Adhkar.Item it : items) {
            assertFalse(it.text.isEmpty());
            assertFalse(it.ref.isEmpty());
            assertFalse(it.chapter.isEmpty());
            assertTrue(it.citation().startsWith("حصن المسلم — "));
        }
    }

    @Test public void theTextIsTheBooksTextNotARewrite() {
        // The first dhikr of waking, as «حصن المسلم» prints it, and its reference.
        Adhkar.Item waking = null;
        for (Adhkar.Item it : items()) {
            if ("h0_0".equals(it.id)) waking = it;
        }
        assertNotNull(waking);
        assertEquals("\u0627\u0644\u062d\u064e\u0645\u0652\u062f\u064f \u0644\u0650\u0644\u0651\u064e\u0647\u0650 \u0627\u0644\u0630\u0650\u064a \u0623\u064e\u062d\u0652\u064a\u064e\u0627\u0646\u064e\u0627 \u0628\u064e\u0639\u0652\u062f\u064e\u0645\u064e\u0627 \u0623\u064e\u0645\u064e\u0627\u062a\u064e\u0646\u064e\u0627\u060c \u0648\u064e\u0625\u0650\u0644\u064e\u064a\u0652\u0647\u0650 \u0627\u0644\u0646\u0651\u064f\u0634\u0651\u064f\u0648\u0631\u064f", waking.text);
        assertEquals("البخاري مع الفتح 11/ 113 ومسلم 4/ 2083", waking.ref);
    }

    @Test public void onlyTheChosenChaptersAreKept() {
        for (Adhkar.Item it : items()) {
            assertTrue(it.id, it.id.startsWith("h"));
        }
        // A chapter outside the list is filtered out by parse().
        String json = "{\"categories\":[{\"id\":\"h999\",\"title\":\"باب\",\"items\":[{\"id\":\"x\",\"text\":\"نص\",\"ref\":\"مرجع\"}]}]}";
        assertTrue(Adhkar.parse(json).isEmpty());
    }

    @Test public void theBoardShowsOneDhikrADayAndChangesTomorrow() {
        List<Adhkar.Item> items = items();
        assertNotNull(Adhkar.today(items, 20_000));
        assertEquals(Adhkar.today(items, 20_000), Adhkar.today(items, 20_000));
        assertFalse(Adhkar.today(items, 20_000) == Adhkar.today(items, 20_001));
        assertNull(Adhkar.today(new java.util.ArrayList<>(), 3));
    }

    @Test public void aBrokenAssetIsAnEmptyListNotACrash() {
        assertTrue(Adhkar.parse("").isEmpty());
        assertTrue(Adhkar.parse("not json").isEmpty());
        assertTrue(Adhkar.parse("{\"categories\":[]}").isEmpty());
    }
}
