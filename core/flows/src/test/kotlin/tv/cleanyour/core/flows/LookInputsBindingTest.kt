package tv.cleanyour.core.flows

import kotlinx.coroutines.runBlocking
import tv.cleanyour.core.spec.BundledProfileSource
import tv.cleanyour.testing.fixtures.MemoryBlobStore
import kotlin.test.Test
import kotlin.test.assertEquals

// Issue #60: the launcher config a profile push carries must bind the Inputs pill to the
// maker's own inputs. hidpt-smart-tv's Source/HDMI panel is a settings activity, so it goes
// out as source_panel_service with live_tv_package emptied; t950s_be30ak keeps its live-TV
// package and binds Cultraview's Source panel too, because its Live TV declares no VIEW
// filter for a specific passthrough input (diagnostics in issue #60, 2026-12-23).
class LookInputsBindingTest {
    private fun look(profileId: String) = runBlocking {
        val profile = BundledProfileSource.bundled.profiles.first { it.id == profileId }
        Look.encode(ConfigEncoder.Codec, MemoryBlobStore(), null, emptyList(), cards = false,
            liveTv = profile.liveTv, sourcePanel = profile.sourcePanel)
    }

    @Test fun hidptBindsItsCvteSourcePanel() {
        val doc = look("hidpt-smart-tv").doc
        assertEquals("com.cvte.tv.setting/.TvSettingActivity", doc.sourcePanelService)
        assertEquals("", doc.liveTvPackage)
    }

    @Test fun t950sKeepsItsLiveTvPackageAndBindsItsSourcePanel() {
        val doc = look("amlogic-t950s-be30ak").doc
        assertEquals("com.cultraview.livetv", doc.liveTvPackage)
        assertEquals("com.cultraview.setting/.SourceActivity", doc.sourcePanelService)
    }
}
