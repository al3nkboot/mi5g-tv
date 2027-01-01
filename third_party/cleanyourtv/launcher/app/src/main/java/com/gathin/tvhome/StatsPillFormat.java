package com.gathin.tvhome;

import java.util.Locale;

/** Pure text formatting for the optional Home stats pills. */
final class StatsPillFormat {
    private static final long MB = 1024L * 1024L;
    private static final long GB = 1024L * MB;
    private static final long TWO_GB = 2L * GB;

    private StatsPillFormat() {
    }

    /** Used/total RAM, both in the unit chosen by the total (MB below 2 GB, GB from 2 GB). */
    static String ram(long usedMb, long totalMb) {
        if (totalMb <= 0) return "";
        long used = Math.max(0, Math.min(usedMb, totalMb));
        if (totalMb * MB < TWO_GB) return used + "/" + totalMb + " MB";
        return String.format(Locale.US, "%.1f/%.1f GB", used / 1024.0, totalMb / 1024.0);
    }

    /** One size, in whole MB below 2 GB and with one decimal in GB from 2 GB. */
    static String size(long bytes) {
        if (bytes <= 0) return "";
        if (bytes < TWO_GB) {
            long mb = Math.round(bytes / (double) MB);
            return Math.max(1, mb) + " MB";
        }
        return String.format(Locale.US, "%.1f GB", bytes / (double) GB);
    }

    /** Used/total bytes, formatted by the same total-size rule as RAM. */
    static String pair(long usedBytes, long totalBytes) {
        if (totalBytes <= 0) return "";
        long used = Math.max(0, Math.min(usedBytes, totalBytes));
        if (totalBytes < TWO_GB) {
            long usedMb = Math.round(used / (double) MB);
            long totalMb = Math.max(1, Math.round(totalBytes / (double) MB));
            return usedMb + "/" + totalMb + " MB";
        }
        return String.format(Locale.US, "%.1f/%.1f GB", used / (double) GB, totalBytes / (double) GB);
    }
}
