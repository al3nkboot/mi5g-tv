package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** Mi5G 3.0 display & comfort pure logic (Grok task 3): AFR/mode choice, night layer, Bluetooth states. */
public class ComfortLogicTest {
    private static ComfortLogic.Mode m(int id, int w, int h, float hz) {
        return new ComfortLogic.Mode(id, w, h, hz);
    }

    private static final List<ComfortLogic.Mode> TV = Arrays.asList(
            m(1, 3840, 2160, 60f), m(2, 3840, 2160, 50f), m(3, 3840, 2160, 120f),
            m(4, 1920, 1080, 120f), m(5, 1920, 1080, 60f), m(6, 3840, 2160, 60f));

    @Test public void tidyDropsDuplicatesAndSortsBestFirst() {
        List<ComfortLogic.Mode> out = ComfortLogic.tidy(TV);
        assertEquals(5, out.size());
        assertEquals(3, out.get(0).id);            // 4K 120 first
        assertEquals(1, out.get(1).id);            // duplicate 4K60 (id 6) dropped, first kept
        assertEquals(4, out.get(3).id);            // then 1080p
        assertTrue(ComfortLogic.tidy(null).isEmpty());
        assertTrue(ComfortLogic.tidy(Arrays.asList(m(9, 0, 0, 0f), null)).isEmpty());
    }

    @Test public void supportStates() {
        assertEquals(ComfortLogic.Support.NO_MODES, ComfortLogic.displaySupport(0));
        assertEquals(ComfortLogic.Support.SINGLE_MODE, ComfortLogic.displaySupport(1));
        assertEquals(ComfortLogic.Support.OK, ComfortLogic.displaySupport(5));
    }

    @Test public void afrPickMatchesMostContentRates() {
        // 120 Hz is a multiple of 24, 25 and 30; 60 of 24/30; 50 of 25 only.
        assertEquals(3, ComfortLogic.afrPick(TV, 3840, 2160).id);
        assertEquals(1, ComfortLogic.afrPick(
                Arrays.asList(m(1, 3840, 2160, 60f), m(2, 3840, 2160, 50f)), 3840, 2160).id);
        // No mode at the current resolution, or none at all: unsupported, never a crash.
        assertNull(ComfortLogic.afrPick(TV, 1280, 720));
        assertNull(ComfortLogic.afrPick(null, 3840, 2160));
        assertNull(ComfortLogic.afrPick(Collections.emptyList(), 3840, 2160));
    }

    @Test public void modeForRatePicksSmallestMultiple() {
        List<ComfortLogic.Mode> modes = Arrays.asList(
                m(1, 3840, 2160, 144f), m(2, 3840, 2160, 120f), m(3, 3840, 2160, 60f));
        assertEquals(3, ComfortLogic.modeForRate(modes, 3840, 2160, 30f).id);   // 60, not 120/144
        assertEquals(2, ComfortLogic.modeForRate(modes, 3840, 2160, 24f).id);   // 120 (144 is 6x24 too, larger)
        assertEquals(1, ComfortLogic.modeForRate(modes, 3840, 2160, 48f).id);   // only 144 is a multiple
        // 59.94 panel counts as a 30 fps multiple within tolerance.
        assertEquals(7, ComfortLogic.modeForRate(
                Arrays.asList(m(7, 1920, 1080, 59.94f)), 1920, 1080, 29.97f).id);
        // No multiple: closest at or above, else fastest; wrong resolution: null.
        assertEquals(8, ComfortLogic.modeForRate(
                Arrays.asList(m(8, 1920, 1080, 50f), m(9, 1920, 1080, 90f)), 1920, 1080, 24f).id);
        assertNull(ComfortLogic.modeForRate(modes, 1280, 720, 24f));
        assertNull(ComfortLogic.modeForRate(modes, 3840, 2160, 0f));
    }

    @Test public void nightLayerColour() {
        assertEquals(0, ComfortLogic.nightArgb(0, 0));                       // off = transparent
        int dimOnly = ComfortLogic.nightArgb(50, 0);
        assertEquals(102, dimOnly >>> 24);                                   // 50% of the 80% cap
        assertEquals(0, dimOnly & 0xFFFFFF);                                 // plain black
        int warm = ComfortLogic.nightArgb(0, 100);
        assertEquals(120, warm >>> 24);
        assertTrue(((warm >> 16) & 0xFF) > ((warm >> 8) & 0xFF));            // amber: red over green
        assertEquals(0, warm & 0xFF);                                        // blue fully cut
        int both = ComfortLogic.nightArgb(100, 100);
        assertEquals(204, both >>> 24);                                      // never opaque
        assertEquals(204, ComfortLogic.nightArgb(500, -5) >>> 24);           // clamped
    }

    @Test public void stepCyclesWrap() {
        int[] dim = {0, 20, 40, 60, 80};
        assertEquals(20, ComfortLogic.nextStep(0, dim));
        assertEquals(40, ComfortLogic.nextStep(25, dim));                    // off-step value rounds up
        assertEquals(0, ComfortLogic.nextStep(80, dim));
    }

    @Test public void bluetoothStatesAndRanks() {
        assertEquals(ComfortLogic.BtState.CONNECTED,
                ComfortLogic.btState(ComfortLogic.BOND_BONDED, ComfortLogic.PROFILE_CONNECTED));
        assertEquals(ComfortLogic.BtState.CONNECTING,
                ComfortLogic.btState(ComfortLogic.BOND_BONDED, ComfortLogic.PROFILE_CONNECTING));
        assertEquals(ComfortLogic.BtState.BONDED,
                ComfortLogic.btState(ComfortLogic.BOND_BONDED, ComfortLogic.PROFILE_DISCONNECTED));
        assertEquals(ComfortLogic.BtState.PAIRING,
                ComfortLogic.btState(ComfortLogic.BOND_BONDING, -1));
        assertEquals(ComfortLogic.BtState.FOUND,
                ComfortLogic.btState(ComfortLogic.BOND_NONE, -1));
        assertEquals(ComfortLogic.BtState.UNKNOWN, ComfortLogic.btState(-1, -1));
        assertTrue(ComfortLogic.btRank(ComfortLogic.BtState.CONNECTED)
                < ComfortLogic.btRank(ComfortLogic.BtState.BONDED));
        assertTrue(ComfortLogic.btRank(ComfortLogic.BtState.BONDED)
                < ComfortLogic.btRank(ComfortLogic.BtState.FOUND));
        assertTrue(ComfortLogic.btCanToggle(ComfortLogic.BtState.CONNECTED));
        assertTrue(ComfortLogic.btCanToggle(ComfortLogic.BtState.BONDED));
        assertFalse(ComfortLogic.btCanToggle(ComfortLogic.BtState.FOUND));
        assertFalse(ComfortLogic.btCanToggle(ComfortLogic.BtState.UNKNOWN));
    }
}
