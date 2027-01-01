package com.gathin.tvhome;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class CleanerTest {
    private static File write(File f, int bytes) throws IOException {
        f.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(new byte[bytes]);
        }
        return f;
    }

    @Test public void clearCacheDeletesContentsAndReturnsBytes() throws IOException {
        File root = File.createTempFile("cleaner", "");
        root.delete();
        root.mkdirs();
        write(new File(root, "a.bin"), 100);
        write(new File(root, "sub/b.bin"), 250);
        long total = Cleaner.clearCache(root);
        assertEquals(350, total);
        assertEquals(0, root.listFiles().length);
        assertEquals(true, root.exists());
        root.delete();
    }

    @Test public void mbConvertsBytes() {
        assertEquals(0, Cleaner.mb(1024 * 1024 - 1));
        assertEquals(1, Cleaner.mb(1024 * 1024));
        assertEquals(3, Cleaner.mb(3L * 1024 * 1024 + 500));
        assertEquals(0, Cleaner.mb(0));
    }

    @Test public void missingOrNullDirReturnsZero() throws IOException {
        File missing = new File(File.createTempFile("cleaner-missing", "").getParentFile(),
                "cleaner-does-not-exist-" + System.nanoTime());
        assertFalse(missing.exists());
        assertEquals(0, Cleaner.clearCache(missing));
        assertEquals(0, Cleaner.clearCache(null));
    }
}
