package android.os;

import java.io.File;

// Test stub for upstream Config.java: external storage is a path under the JVM temp directory that
// the tests never create, so the launcher's fixed primary folder is not a directory and Config.dir
// falls back to the Context's external files dir (the test's TemporaryFolder).
public final class Environment {
    private Environment() {}

    private static final File EXTERNAL_STORAGE =
            new File(System.getProperty("java.io.tmpdir"), "android-external-storage");

    public static File getExternalStorageDirectory() { return EXTERNAL_STORAGE; }
}
