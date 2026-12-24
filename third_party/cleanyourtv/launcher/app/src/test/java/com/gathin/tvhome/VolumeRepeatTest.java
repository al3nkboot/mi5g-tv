package com.gathin.tvhome;

import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Issue #60: held volume keys where the firmware drops auto-repeat under key filtering. */
public class VolumeRepeatTest {
    private static final class FakeScheduler implements VolumeRepeat.Scheduler {
        Runnable pending;
        long delayMs = -1;
        @Override public void postDelayed(Runnable runnable, long delayMs) {
            pending = runnable;
            this.delayMs = delayMs;
        }
        @Override public void remove(Runnable runnable) {
            if (pending == runnable) pending = null;
        }
        void fire() {
            Runnable runnable = pending;
            pending = null;
            if (runnable != null) runnable.run();
        }
    }

    private final List<Integer> steps = new ArrayList<>();
    private final FakeScheduler scheduler = new FakeScheduler();
    private final VolumeRepeat repeat = new VolumeRepeat(steps::add, scheduler);

    @Test public void heldKeyStepsAfterTheInitialDelayAndRepeats() {
        repeat.onKeyEvent(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.ACTION_DOWN, 0, false);
        assertTrue(steps.isEmpty());
        assertEquals(VolumeRepeat.INITIAL_DELAY_MS, scheduler.delayMs);
        scheduler.fire();
        assertEquals(List.of(-1), steps);
        assertEquals(VolumeRepeat.REPEAT_MS, scheduler.delayMs);
        scheduler.fire();
        assertEquals(List.of(-1, -1), steps);
    }

    @Test public void releaseStopsTheSteps() {
        repeat.onKeyEvent(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.ACTION_DOWN, 0, false);
        scheduler.fire();
        repeat.onKeyEvent(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.ACTION_UP, 0, false);
        scheduler.fire();
        assertEquals(List.of(1), steps);
    }

    @Test public void nativeRepeatCancelsSyntheticSteps() {
        repeat.onKeyEvent(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.ACTION_DOWN, 0, false);
        repeat.onKeyEvent(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.ACTION_DOWN, 1, false);
        scheduler.fire();
        assertTrue(steps.isEmpty());
    }

    @Test public void otherKeysAndMuteNeverStep() {
        repeat.onKeyEvent(KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.ACTION_DOWN, 0, false);
        repeat.onKeyEvent(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_DOWN, 0, false);
        scheduler.fire();
        assertTrue(steps.isEmpty());
    }
}
