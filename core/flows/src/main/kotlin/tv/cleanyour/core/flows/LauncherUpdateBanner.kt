package tv.cleanyour.core.flows

import tv.cleanyour.core.trust.PinnedLauncher

// M5: the bundled launcher on the TV is older than the one this phone carries, so the person is
// offered a one-tap in-place reinstall. Unknown (no version read) hides the banner; equal or newer
// hides it too.
fun shouldShowLauncherUpdateBanner(
    installedVersionCode: Long?,
    pinnedVersionCode: Long = PinnedLauncher.VERSION_CODE,
): Boolean = installedVersionCode != null && installedVersionCode < pinnedVersionCode