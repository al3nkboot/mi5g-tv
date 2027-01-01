package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class StatsPillFormatTest {
    @Test public void ramUsesMbBelowTwoGb() {
        assertEquals("512/1024 MB", StatsPillFormat.ram(512, 1024));
        assertEquals("2047/2047 MB", StatsPillFormat.ram(2047, 2047));
        assertEquals("0/1024 MB", StatsPillFormat.ram(-5, 1024));
    }

    @Test public void ramUsesGbFromTwoGb() {
        assertEquals("2.0/2.0 GB", StatsPillFormat.ram(2048, 2048));
        assertEquals("1.5/4.0 GB", StatsPillFormat.ram(1536, 4096));
        assertEquals("4.0/4.0 GB", StatsPillFormat.ram(9999, 4096));
    }

    @Test public void sizeSwitchesAtTwoGb() {
        assertEquals("512 MB", StatsPillFormat.size(512L * 1024 * 1024));
        assertEquals("1 MB", StatsPillFormat.size(1024));
        assertEquals("1024 MB", StatsPillFormat.size(1024L * 1024 * 1024));
        assertEquals("2.0 GB", StatsPillFormat.size(2L * 1024 * 1024 * 1024));
        assertEquals("", StatsPillFormat.size(0));
    }

    @Test public void pairFormatsDiskByTotalSize() {
        assertEquals("256/1024 MB", StatsPillFormat.pair(256L * 1024 * 1024, 1024L * 1024 * 1024));
        assertEquals("1.5/8.0 GB", StatsPillFormat.pair(1536L * 1024 * 1024, 8L * 1024 * 1024 * 1024));
    }
}
