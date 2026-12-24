package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

/** Issue #60: the Source-panel fallback when no handler opens a specific input. */
public class InputLauncherTest {
    @Test public void configuredPanelWins() {
        assertEquals("com.cvte.tv.setting/.TvSettingActivity",
                InputLauncher.fallbackPanel("com.cvte.tv.setting/.TvSettingActivity", "com.cultraview.livetv"));
    }

    @Test public void cultraviewLiveTvFallsBackToItsSourcePanel() {
        assertEquals(InputLauncher.CULTRAVIEW_PANEL,
                InputLauncher.fallbackPanel("", "com.cultraview.livetv"));
        assertEquals(InputLauncher.CULTRAVIEW_PANEL,
                InputLauncher.fallbackPanel(null, "com.cultraview.livetv"));
    }

    @Test public void otherLiveTvHasNoFallback() {
        assertEquals("", InputLauncher.fallbackPanel("", "com.android.tv"));
        assertEquals("", InputLauncher.fallbackPanel(null, ""));
    }
}
