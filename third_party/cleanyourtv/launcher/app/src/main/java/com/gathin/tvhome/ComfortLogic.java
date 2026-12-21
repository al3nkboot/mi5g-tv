package com.gathin.tvhome;

import java.util.ArrayList;
import java.util.List;

/**
 * Mi5G 3.0 display &amp; comfort (Grok task 3): the pure decisions behind ComfortActivity —
 * display-mode/AFR choice, the night layer's colour, and Bluetooth device states.
 * No Android imports, so ComfortLogicTest runs on a plain JVM.
 */
final class ComfortLogic {
    private ComfortLogic() {}

    /** One Display.Mode, flattened. hz keeps the panel's real rate (59.94 stays 59.94). */
    static final class Mode {
        final int id, width, height;
        final float hz;
        Mode(int id, int width, int height, float hz) {
            this.id = id; this.width = width; this.height = height; this.hz = hz;
        }
        boolean sameShape(Mode o) {
            return width == o.width && height == o.height && Math.abs(hz - o.hz) < 0.01f;
        }
        @Override public String toString() { return width + "x" + height + "@" + hz + "#" + id; }
    }

    enum Support { OK, SINGLE_MODE, NO_MODES }

    /** What the display section can offer: many modes, one fixed mode, or none readable. */
    static Support displaySupport(int modeCount) {
        if (modeCount <= 0) return Support.NO_MODES;
        return modeCount == 1 ? Support.SINGLE_MODE : Support.OK;
    }

    /** Drops duplicate shapes (some firmware repeats a mode per HDR variant), best first. */
    static List<Mode> tidy(List<Mode> modes) {
        List<Mode> out = new ArrayList<>();
        if (modes != null) for (Mode m : modes) {
            if (m == null || m.width <= 0 || m.height <= 0 || m.hz <= 0) continue;
            boolean dup = false;
            for (Mode kept : out) if (kept.sameShape(m)) { dup = true; break; }
            if (!dup) out.add(m);
        }
        out.sort((a, b) -> {
            if (a.width != b.width) return b.width - a.width;
            if (a.height != b.height) return b.height - a.height;
            return Float.compare(b.hz, a.hz);
        });
        return out;
    }

    /**
     * AFR for one content rate: at the current resolution, the refresh that is the smallest
     * whole multiple of the content rate (24 fps film on 120 Hz, not 144); failing that the
     * closest rate at or above it, else the fastest. Null when no mode shares the resolution.
     */
    static Mode modeForRate(List<Mode> modes, int width, int height, float fps) {
        if (modes == null || fps <= 0) return null;
        Mode multiple = null, above = null, fastest = null;
        for (Mode m : modes) {
            if (m.width != width || m.height != height) continue;
            if (fastest == null || m.hz > fastest.hz) fastest = m;
            float k = m.hz / fps;
            if (Math.abs(k - Math.round(k)) < 0.02f && Math.round(k) >= 1
                    && (multiple == null || m.hz < multiple.hz)) multiple = m;
            if (m.hz >= fps && (above == null || m.hz < above.hz)) above = m;
        }
        return multiple != null ? multiple : above != null ? above : fastest;
    }

    /**
     * AFR "auto" for the launcher window: at the current resolution, the refresh that is a
     * whole multiple of the most common content rates (24/25/30 — 120 Hz matches all three,
     * 60 matches 24/30, 50 matches 25); ties go to the faster rate. Null when unsupported.
     */
    static Mode afrPick(List<Mode> modes, int width, int height) {
        if (modes == null) return null;
        Mode best = null;
        int bestScore = -1;
        for (Mode m : modes) {
            if (m.width != width || m.height != height) continue;
            int score = 0;
            for (float fps : new float[]{24f, 25f, 30f}) {
                float k = m.hz / fps;
                if (Math.abs(k - Math.round(k)) < 0.02f && Math.round(k) >= 1) score++;
            }
            if (score > bestScore || (score == bestScore && best != null && m.hz > best.hz)) {
                best = m; bestScore = score;
            }
        }
        return best;
    }

    static int clampPercent(int v) { return Math.max(0, Math.min(100, v)); }

    /** Next step in a cycle of choices (dim/warmth presses), wrapping to the first. */
    static int nextStep(int current, int[] steps) {
        for (int s : steps) if (s > current) return s;
        return steps[0];
    }

    /**
     * The night layer's colour: dim is black at up to 80% opacity; warmth tints that black
     * towards amber (blue cut hardest) and on its own still lays a faint warm veil.
     * 0/0 is fully transparent. Alpha never reaches opaque, so the picture always shows.
     */
    static int nightArgb(int dimPercent, int warmthPercent) {
        int dim = clampPercent(dimPercent), warmth = clampPercent(warmthPercent);
        int alpha = Math.max(dim * 204 / 100, warmth * 120 / 100);
        int r = warmth * 160 / 100, g = warmth * 70 / 100, b = 0;
        return (alpha << 24) | (r << 16) | (g << 8) | b;
    }

    // BluetoothDevice bond states and BluetoothProfile connection states, as plain ints.
    static final int BOND_NONE = 10, BOND_BONDING = 11, BOND_BONDED = 12;
    static final int PROFILE_DISCONNECTED = 0, PROFILE_CONNECTING = 1,
            PROFILE_CONNECTED = 2, PROFILE_DISCONNECTING = 3;

    enum BtState { CONNECTED, CONNECTING, BONDED, PAIRING, FOUND, UNKNOWN }

    /** One device's shown state from its bond and profile states (either may be unknown). */
    static BtState btState(int bondState, int profileState) {
        if (profileState == PROFILE_CONNECTED) return BtState.CONNECTED;
        if (profileState == PROFILE_CONNECTING || profileState == PROFILE_DISCONNECTING)
            return BtState.CONNECTING;
        if (bondState == BOND_BONDED) return BtState.BONDED;
        if (bondState == BOND_BONDING) return BtState.PAIRING;
        if (bondState == BOND_NONE) return BtState.FOUND;
        return BtState.UNKNOWN;
    }

    /** List order: connected first, then bonded, then merely found. */
    static int btRank(BtState s) {
        switch (s) {
            case CONNECTED: return 0;
            case CONNECTING: return 1;
            case BONDED: return 2;
            case PAIRING: return 3;
            case FOUND: return 4;
            default: return 5;
        }
    }

    /** A press can connect a bonded device or disconnect a connected one; nothing else. */
    static boolean btCanToggle(BtState s) {
        return s == BtState.CONNECTED || s == BtState.BONDED;
    }
}
