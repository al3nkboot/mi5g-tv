package com.gathin.tvhome;

import android.view.KeyEvent;

/**
 * Restores held volume keys on firmware that drops key auto-repeat while an accessibility
 * service filters key events (issue #60, t950s_be30ak on Android 14: every volume event
 * arrives with repeatCount 0, and disabling the helper restores continuous volume).
 *
 * The first step stays native: the key event is never consumed. A synthetic step is only
 * scheduled well after Android's own repeat would have started, and any real repeat event
 * cancels it, so TVs whose firmware repeats normally never get double steps.
 */
final class VolumeRepeat {
    interface Stepper { void step(int direction); }
    interface Scheduler {
        void postDelayed(Runnable runnable, long delayMs);
        void remove(Runnable runnable);
    }

    static final long INITIAL_DELAY_MS = 650;
    static final long REPEAT_MS = 140;

    private final Stepper stepper;
    private final Scheduler scheduler;
    private int heldDirection;
    private boolean nativeRepeatSeen;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (heldDirection == 0 || nativeRepeatSeen) return;
            stepper.step(heldDirection);
            scheduler.postDelayed(this, REPEAT_MS);
        }
    };

    VolumeRepeat(Stepper stepper, Scheduler scheduler) {
        this.stepper = stepper;
        this.scheduler = scheduler;
    }

    /** +1 for volume up, -1 for volume down, 0 for any other key. */
    static int directionFor(int keyCode) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) return 1;
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) return -1;
        return 0;
    }

    /** Observes an unhandled key event; the caller still passes it through untouched. */
    void onKeyEvent(KeyEvent event) {
        onKeyEvent(event.getKeyCode(), event.getAction(), event.getRepeatCount(), event.isCanceled());
    }

    void onKeyEvent(int keyCode, int action, int repeatCount, boolean canceled) {
        int direction = directionFor(keyCode);
        if (direction == 0) return;
        if (action == KeyEvent.ACTION_DOWN && !canceled) {
            if (repeatCount > 0) {
                // The firmware repeats on its own; synthetic steps would double them.
                if (heldDirection == direction) {
                    nativeRepeatSeen = true;
                    scheduler.remove(tick);
                }
                return;
            }
            stop();
            heldDirection = direction;
            nativeRepeatSeen = false;
            scheduler.postDelayed(tick, INITIAL_DELAY_MS);
        } else if (action == KeyEvent.ACTION_UP || canceled) {
            if (heldDirection == direction) stop();
        }
    }

    void stop() {
        heldDirection = 0;
        nativeRepeatSeen = false;
        scheduler.remove(tick);
    }
}
