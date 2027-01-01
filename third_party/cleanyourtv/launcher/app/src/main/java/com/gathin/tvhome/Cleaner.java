package com.gathin.tvhome;

import java.io.File;

/** Cache cleanup helper; plain Java so it can be unit tested without Android. */
final class Cleaner {
    private Cleaner() {
    }

    /** Deletes everything inside dir (not dir itself) and returns the total bytes of deleted files. */
    static long clearCache(File dir) {
        if (dir == null || !dir.isDirectory()) return 0;
        File[] children = dir.listFiles();
        if (children == null) return 0;
        long total = 0;
        for (File child : children) {
            if (child.isDirectory()) {
                total += clearCache(child);
                child.delete();
            } else {
                long size = child.length();
                if (child.delete()) total += size;
            }
        }
        return total;
    }

    static int mb(long bytes) {
        return (int) (bytes / (1024 * 1024));
    }
}
