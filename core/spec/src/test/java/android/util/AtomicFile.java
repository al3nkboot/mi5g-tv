package android.util;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

// Test stub for HomeLayout.java: plain file read/write standing in for Android's AtomicFile.
public final class AtomicFile {
    private final File file;

    public AtomicFile(File file) { this.file = file; }

    public byte[] readFully() throws IOException {
        try (FileInputStream in = new FileInputStream(file)) { return in.readAllBytes(); }
    }

    public FileOutputStream startWrite() throws IOException { return new FileOutputStream(file); }

    public void finishWrite(OutputStream out) throws IOException { out.close(); }

    public void failWrite(OutputStream out) {
        try { out.close(); } catch (IOException ignored) { }
    }
}
