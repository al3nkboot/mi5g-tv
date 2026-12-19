package tv.cleanyour.core.flows

import tv.cleanyour.core.model.BlobRef
import tv.cleanyour.core.model.Component
import tv.cleanyour.core.model.LauncherState
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.model.Sha256
import tv.cleanyour.core.model.ThemePictures
import tv.cleanyour.core.model.TvId
import tv.cleanyour.core.spec.DecodeResult
import tv.cleanyour.core.spec.DockLayers
import tv.cleanyour.core.spec.LauncherConfigCodec
import tv.cleanyour.core.spec.LauncherConfigDoc
import tv.cleanyour.core.spec.Theme
import tv.cleanyour.core.spec.withoutSecretKeys
import tv.cleanyour.core.store.BlobStore

// The dock and the look as the one config.json the launcher reads: the theme's doc (or the
// launcher's defaults) with dock_apps the dock and its rows in order and rows_below_dock the rows
// under the dock that hold an app (DockLayers), encoded and stored in the BlobStore. Setup's plan
// (RFC-DOCK-1), Manage's ApplyTheme and the Modules add (RFC-CARDS-1) all push what this makes, so
// one choice is the same bytes wherever it is sent from. The pictures are the theme's own, when it
// has them: one wallpaper.jpg or a collection the launcher rotates (RFC-THEMES-1). module_cards is
// always written: `cards` is this TV's cards choice (Cards). The parental keys are written only
// when this phone keeps a parental choice for the TV (`parental`, RFC-PARENTAL-1): then every
// push carries the same set, which the TV imports once per distinct set, so edits made on the TV
// afterwards stand until the phone sends new values. Without a phone choice the theme's own keys
// (if any) go as they are and the TV's settings are untouched. A secret-named unknown key
// (parental_pin and the like) is never pushed: the PIN lives only on the TV.
internal class Look(val doc: LauncherConfigDoc, val digest: Sha256, val config: BlobRef, val wallpaper: BlobRef?, val pictures: ThemePictures = ThemePictures()) {
    companion object {
        suspend fun encode(
            encoder: ConfigEncoder, blobs: BlobStore, theme: Theme?, dock: List<PackageName>, cards: Boolean,
            parental: ParentalChoice? = null, liveTv: PackageName? = null, sourcePanel: Component? = null,
        ): Look {
            // The profile's inputs app (issue #60: com.cultraview.livetv) is what the launcher's
            // inputs shortcut opens; without it the launcher falls back to its built-in default,
            // which does nothing on boards whose inputs live in the maker's own app. A profile
            // source panel (issue #60: hidpt-smart-tv's com.cvte.tv.setting/.TvSettingActivity)
            // is the same binding for a settings activity with no leanback entry point: it goes
            // out as source_panel_service, and with no live-TV app beside it the launcher's
            // Inputs pill opens the panel directly, so live_tv_package is emptied rather than
            // left at a default this board does not carry.
            val base = DockLayers.applyTo(theme?.doc ?: LauncherConfigDoc(), dock)
                .copy(
                    moduleCards = cards,
                    liveTvPackage = liveTv?.value ?: if (sourcePanel != null) "" else theme?.doc?.liveTvPackage,
                    sourcePanelService = sourcePanel?.flat ?: theme?.doc?.sourcePanelService,
                )
            val doc = (parental?.applyTo(base) ?: base).withoutSecretKeys()
            val bytes = encoder.encode(doc)
            return Look(doc, sha256Of(bytes), blobs.putBytes(bytes), theme?.wallpaper, pictures(theme, blobs))
        }

        // The theme's collection as the transport takes it, with its captions.txt built from the
        // theme's own lines: the photographer and licence the launcher shows under the buttons.
        private suspend fun pictures(theme: Theme?, blobs: BlobStore): ThemePictures {
            val images = theme?.images.orEmpty()
            if (images.isEmpty()) return ThemePictures()
            val captions = images.mapNotNull { image -> image.caption?.let { "${image.name}\t$it" } }
            val captionsBlob = if (captions.isEmpty()) null else blobs.putBytes((captions.joinToString("\n") + "\n").toByteArray())
            return ThemePictures(images.map { it.name to it.ref }, captionsBlob)
        }
    }
}

// The launcher's module cards (module_cards). With them on, the launcher asks on the TV about every
// installed app that declares a card ("New card from ... Keep hidden / Show card"), so they stay
// off until the person asks for a card in Cards and modules; a first Setup never turns them on.
// The choice is per TV and kept in HomePrefs, and a kept choice wins. Without one, the TV's own
// overlay decides when it says module_cards outright, whoever wrote it (this phone, an older
// version, another phone). Otherwise (no overlay, unreadable, or the key left out) the caller's
// default: Setup off (cards are something to add later), Manage on (what the launcher does on
// that TV right now, its built-in default), so a dock or theme change never takes a card away.
internal object Cards {
    const val SETUP_DEFAULT = false
    const val MANAGE_DEFAULT = true

    fun of(saved: Boolean?, overlay: ByteArray?, default: Boolean): Boolean {
        if (saved != null) return saved
        val doc = overlay?.let { (LauncherConfigCodec.decode(it) as? DecodeResult.Ok)?.doc }
        return doc?.moduleCards ?: default
    }

    // The cards choice for a TV in Manage, from what is kept and the TV's overlay (the last stored
    // snapshot's, unless a fresher one is given).
    suspend fun current(d: ManageDeps, tvId: TvId, choice: HomeChoice?, overlay: ByteArray? = null): Boolean =
        of(choice?.cards, overlay ?: d.snapshots.latest(tvId)?.launcherOverlay, MANAGE_DEFAULT)
}

// D15: the digest of the config.json Manage just pushed, so the next connect can warn on drift.
internal suspend fun rememberPushedLook(d: ManageDeps, tvId: TvId, digest: Sha256) {
    val tv = d.tv(tvId) ?: return
    val pin = d.launcherPin.bundled()
    val l = tv.launcher ?: LauncherState(pin.versionCode, pin.signer, null, null)
    d.tvs.upsert(tv.copy(launcher = l.copy(overlayDigest = digest, ourOverlayDigest = digest)))
}
