package tv.cleanyour.core.flows

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherUpdateBannerTest {
    @Test fun olderShows() {
        assertTrue(shouldShowLauncherUpdateBanner(5L, 12L))
    }

    @Test fun equalHides() {
        assertFalse(shouldShowLauncherUpdateBanner(12L, 12L))
    }

    @Test fun newerHides() {
        assertFalse(shouldShowLauncherUpdateBanner(13L, 12L))
    }

    @Test fun unknownHides() {
        assertFalse(shouldShowLauncherUpdateBanner(null, 12L))
    }
}