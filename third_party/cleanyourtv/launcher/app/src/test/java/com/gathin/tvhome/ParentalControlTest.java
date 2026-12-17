package com.gathin.tvhome;

import static org.junit.Assert.*;
import android.content.Context;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** Parental control: window parsing and matching (incl. midnight), the gate decision, PIN checks
 *  through the shared kids-profile PIN, and importing a pushed config once per change. */
@RunWith(RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk = 34)
public class ParentalControlTest {
    private Context ctx() { return RuntimeEnvironment.getApplication(); }

    private void clear() {
        LauncherSwitches.prefs(ctx()).edit().clear().apply();
        ParentalControl.forgetSession();
        KidsProfile.forgetUnlock();
    }

    @Test public void windowsParseAndFormat() {
        ParentalControl.Window w = ParentalControl.parseWindow("12345:16:00-18:30");
        assertNotNull(w);
        assertEquals("12345:16:00-18:30", w.format());
        assertEquals("*:20:00-07:00", ParentalControl.parseWindow("*:20:00-07:00").format());
        // duplicates and order normalise
        assertEquals("15:09:00-10:00", ParentalControl.parseWindow("511:09:00-10:00").format());
        for (String bad : new String[]{null, "", "9:16:00-18:00", "0:16:00-18:00", "1:25:00-26:00",
                "1:16:00-16:00", "1:16:60-18:00", "1:6:00-18:00", "16:00-18:00", "1:16:00", "x:16:00-18:00"})
            assertNull(bad, ParentalControl.parseWindow(bad));
        // bad entries in a list are skipped, good ones kept
        assertEquals(1, ParentalControl.parseWindows("junk;1:16:00-18:00;2:99:00-10:00").size());
    }

    @Test public void inWindowDaysAndMidnight() {
        List<ParentalControl.Window> school = ParentalControl.parseWindows("12345:16:00-18:30");
        assertTrue(ParentalControl.inWindow(school, 1, 16 * 60));        // Monday, start inclusive
        assertTrue(ParentalControl.inWindow(school, 5, 18 * 60 + 29));   // Friday
        assertFalse(ParentalControl.inWindow(school, 5, 18 * 60 + 30));  // end exclusive
        assertFalse(ParentalControl.inWindow(school, 6, 17 * 60));       // Saturday
        assertFalse(ParentalControl.inWindow(school, 1, 15 * 60 + 59));
        // Friday 20:00-07:00 crosses midnight into Saturday
        List<ParentalControl.Window> night = ParentalControl.parseWindows("5:20:00-07:00");
        assertTrue(ParentalControl.inWindow(night, 5, 23 * 60));
        assertTrue(ParentalControl.inWindow(night, 6, 6 * 60 + 59));
        assertFalse(ParentalControl.inWindow(night, 6, 7 * 60));
        assertFalse(ParentalControl.inWindow(night, 6, 23 * 60));        // Saturday evening is not Friday's window
        assertFalse(ParentalControl.inWindow(night, 5, 6 * 60));         // Friday morning belongs to Thursday
        // Sunday night wraps the week into Monday
        List<ParentalControl.Window> sunday = ParentalControl.parseWindows("7:21:00-06:00");
        assertTrue(ParentalControl.inWindow(sunday, 1, 5 * 60));
        assertFalse(ParentalControl.inWindow(sunday, 2, 5 * 60));
        // every day
        List<ParentalControl.Window> daily = ParentalControl.parseWindows("*:20:00-07:00");
        assertTrue(ParentalControl.inWindow(daily, 3, 3 * 60));
        assertFalse(ParentalControl.inWindow(daily, 3, 12 * 60));
        assertFalse(ParentalControl.inWindow(Collections.emptyList(), 1, 12 * 60));
    }

    @Test public void gateDecision() {
        // off: never asks (the default for everyone who does not turn it on)
        assertFalse(ParentalControl.needsPin(false, true, true, false, false));
        // on + locked + outside window + no session: asks
        assertTrue(ParentalControl.needsPin(true, true, false, false, false));
        // inside an allowed window: free
        assertFalse(ParentalControl.needsPin(true, true, false, true, false));
        // session unlocked by an earlier correct PIN: free
        assertFalse(ParentalControl.needsPin(true, true, false, false, true));
        // not a locked app and not launcher-wide: free
        assertFalse(ParentalControl.needsPin(true, false, false, false, false));
        // launcher-wide: every app asks outside windows
        assertTrue(ParentalControl.needsPin(true, false, true, false, false));
    }

    @Test public void pinIsSharedSaltedAndLocksOut() {
        clear();
        Context c = ctx();
        // no PIN yet: cannot turn on, and a pushed "enabled" stays inert
        ParentalControl.setOn(c, true);
        assertFalse(ParentalControl.on(c));
        assertTrue(KidsProfile.setPin(c, "1234"));
        // stored salted hash, never the PIN itself
        String hash = LauncherSwitches.prefs(c).getString(KidsProfile.HASH, "");
        assertEquals(64, hash.length());
        assertFalse(hash.contains("1234"));
        assertFalse(LauncherSwitches.prefs(c).getString(KidsProfile.SALT, "").isEmpty());
        ParentalControl.setOn(c, true);
        assertTrue(ParentalControl.on(c));
        long now = System.currentTimeMillis();
        assertFalse(KidsProfile.check(c, "0000", now));
        assertTrue(KidsProfile.check(c, "1234", now));
        // five wrong tries lock even the right PIN out for a minute
        for (int i = 0; i < KidsProfile.MAX_FAILS; i++) assertFalse(KidsProfile.check(c, "9999", now));
        assertTrue(KidsProfile.lockedFor(c, now) > 0);
        assertFalse(KidsProfile.check(c, "1234", now));
        assertTrue(KidsProfile.check(c, "1234", now + KidsProfile.LOCKOUT_MS + 1));
        // kids profile untouched by parental switches
        assertFalse(KidsProfile.on(c));
        clear();
    }

    @Test public void lockedAppsAndWindowsRoundTrip() {
        clear();
        Context c = ctx();
        KidsProfile.setPin(c, "1234");
        ParentalControl.setLocked(c, new HashSet<>(Arrays.asList("a.b", "c.d")));
        ParentalControl.setWindows(c, ParentalControl.parseWindows("12345:16:00-18:30;*:20:00-07:00"));
        ParentalControl.setOn(c, true);
        assertEquals(new HashSet<>(Arrays.asList("a.b", "c.d")), ParentalControl.locked(c));
        assertEquals(2, ParentalControl.windows(c).size());
        assertTrue(ParentalControl.needsPinNow(c, "a.b") || ParentalControl.inWindow(
                ParentalControl.windows(c), java.time.LocalDateTime.now().getDayOfWeek().getValue(),
                java.time.LocalDateTime.now().getHour() * 60 + java.time.LocalDateTime.now().getMinute()));
        assertFalse(ParentalControl.needsPinNow(c, "other.app"));
        assertFalse(ParentalControl.needsPinNow(c, c.getPackageName()));
        clear();
    }

    @Test public void configImportOncePerChange() {
        clear();
        Context c = ctx();
        KidsProfile.setPin(c, "1234");
        ParentalControl.applyConfig(c, Boolean.TRUE, Arrays.asList("a.b"), Arrays.asList("1:16:00-18:00"), Boolean.FALSE);
        assertTrue(ParentalControl.on(c));
        assertEquals(Collections.singleton("a.b"), ParentalControl.locked(c));
        assertEquals(1, ParentalControl.windows(c).size());
        // a TV edit stands while the same config is read again
        ParentalControl.setOn(c, false);
        ParentalControl.applyConfig(c, Boolean.TRUE, Arrays.asList("a.b"), Arrays.asList("1:16:00-18:00"), Boolean.FALSE);
        assertFalse(ParentalControl.on(c));
        // a new push (different values) imports again
        ParentalControl.applyConfig(c, Boolean.TRUE, Arrays.asList("x.y"), null, Boolean.TRUE);
        assertTrue(ParentalControl.on(c));
        assertEquals(Collections.singleton("x.y"), ParentalControl.locked(c));
        assertTrue(ParentalControl.lockLauncher(c));
        assertEquals(1, ParentalControl.windows(c).size());   // absent key left alone
        // a theme without the keys changes nothing
        ParentalControl.applyConfig(c, null, null, null, null);
        assertTrue(ParentalControl.on(c));
        clear();
    }

}
