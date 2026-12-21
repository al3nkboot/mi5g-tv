package tv.cleanyour.feature.manage

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tv.cleanyour.core.flows.TvAppActionStatus
import tv.cleanyour.core.flows.TvAppFilter
import tv.cleanyour.core.flows.TvAppManagerState
import tv.cleanyour.core.flows.TvBatchAction
import tv.cleanyour.core.flows.TvBatchPlan
import tv.cleanyour.core.flows.TvInstalledApp
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.spec.SafetyTier
import tv.cleanyour.ui.design.component.SheetSurface
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Safety tiers (v3) in the app manager: the tier shows on the row and the app page,
// and an unsafe app is locked (no batch tick, no freeze/remove) until unlocked there.
class SafetyTierManageTest {
    private val unsafe = PackageName("com.tcl.settings")   // unsafe, rule U5-settings
    private val safe = PackageName("com.glance.tv")        // recommended, rule R1-ads

    @Test fun tierLookupAndLock() {
        assertEquals(SafetyTier.UNSAFE, safetyTierOf(unsafe))
        assertEquals(SafetyTier.RECOMMENDED, safetyTierOf(safe))
        assertTrue(unsafeLocked(unsafe, emptySet()))
        assertFalse(unsafeLocked(unsafe, setOf(unsafe)), "explicit unlock opens the lock")
        assertFalse(unsafeLocked(safe, emptySet()))
    }
}

// The locked unsafe app page and the batch sheet that refuses it, in dark, light,
// 200% font and RTL (the module harness, Shots.kt). Goldens record with
// recordRoborazziDebug like the other manage shots.
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h2400dp-xhdpi")
class SafetyTierScreenshotTest(private val shot: Shot, private val variant: Variant) {
    @get:Rule val compose = createComposeRule()

    @Test fun shot() = compose.shoot(shot, variant)

    companion object {
        private val unsafeApp = TvInstalledApp(PackageName("com.tcl.settings"), "TCL settings", system = true, enabled = true)
        private val safeApp = TvInstalledApp(PackageName("com.glance.tv"), "Glance", system = true, enabled = true)

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} {1}")
        fun params(): List<Array<Any>> = listOf(
            Shot("safety_tier_app_manager") {
                TvAppManagerScreen(
                    TvAppManagerState(
                        loading = false, filter = TvAppFilter.SYSTEM,
                        apps = listOf(unsafeApp, safeApp), selectionMode = true,
                    ), {}, {},
                )
            },
            Shot("safety_tier_locked_app", 1400.dp) {
                SheetSurface {
                    TvAppActionsContent(
                        app = unsafeApp, confirmingUninstall = false,
                        actionStatus = TvAppActionStatus.Idle, onIntent = {},
                    )
                }
            },
            Shot("safety_tier_batch_locked") {
                SheetSurface {
                    BatchConfirmContent(
                        plan = TvBatchPlan(TvBatchAction.DISABLE, targets = listOf(safeApp, unsafeApp)),
                        uninstallWord = "", hasRestorePoint = true, onIntent = {},
                    )
                }
            },
        ).flatMap { s -> Variant.entries.map { v -> arrayOf<Any>(s, v) } }
    }
}
