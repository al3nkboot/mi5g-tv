package tv.cleanyour.core.engine

import tv.cleanyour.core.model.BlobRef
import tv.cleanyour.core.model.Component
import tv.cleanyour.core.model.Op
import tv.cleanyour.core.model.PackageName
import tv.cleanyour.core.model.RemoteDir
import tv.cleanyour.core.model.RemotePath
import tv.cleanyour.core.model.Sha256
import tv.cleanyour.core.model.ThemePictures
import tv.cleanyour.core.ops.ConfigTransport
import tv.cleanyour.core.ops.ConfigTransportKind
import tv.cleanyour.core.probe.Prober
import tv.cleanyour.core.session.TvSession

// D15, ARCHITECTURE 3.11: what upstream's tools/theme.sh does. Start the launcher once so its
// external files directory exists, push config.json (and wallpaper.jpg, or remove a stale one),
// each push verified by the renderer's sha256 read, then force-stop and start Home. Reset removes
// both files and restarts Home. The digest read on every connect is what the drift banner compares.
// RFC-THEMES-1: a theme with a collection pushes wallpapers/<name> for every picture, its
// captions.txt, and clears the single wallpaper.jpg, so the launcher rotates the folder instead.
// The collection is cleared first (rm -rf) because a theme with fewer pictures than the last one
// would otherwise keep the older ones. Picture sizes are per picture: upstream's collections carry
// 1920x1080 JPEGs up to about 300 KB each, and the single-image cap is not their cap.
class FileOverlayTransport(
    private val prober: Prober,
    private val launcher: Component = Component(PackageName("com.gathin.tvhome"), ".MainActivity"),
) : ConfigTransport {
    override val kind: ConfigTransportKind = ConfigTransportKind.FILE_OVERLAY

    override suspend fun readDigest(session: TvSession): Sha256? = prober.fileSha256(session, CONFIG)

    override fun writePlanSteps(config: BlobRef, wallpaper: BlobRef?, pictures: ThemePictures): List<Op> {
        require(config.size in 1..MAX_CONFIG_BYTES) { "config.json must be 1 to $MAX_CONFIG_BYTES bytes" }
        require(wallpaper == null || wallpaper.size in 1..MAX_WALLPAPER_BYTES) { "wallpaper.jpg must be 1 to $MAX_WALLPAPER_BYTES bytes" }
        val captionsSize = pictures.captions?.size ?: 0L
        require(pictures.captions == null || captionsSize in 1..MAX_CAPTIONS_BYTES) { "captions.txt must be 1 to $MAX_CAPTIONS_BYTES bytes" }
        for ((name, ref) in pictures.collection) {
            require(IMAGE_NAME.matches(name)) { "a collection picture must be a plain file name: $name" }
            require(ref.size in 1..MAX_COLLECTION_IMAGE_BYTES) { "$name must be 1 to $MAX_COLLECTION_IMAGE_BYTES bytes" }
        }
        val steps = mutableListOf(
            Op.StartActivity(launcher, wait = true),
            Op.Mkdir(RemoteDir.OVERLAY),
            Op.PushAsset(config, CONFIG, config.sha256),
        )
        if (pictures.isCollection) {
            steps += Op.RemoveTree(COLLECTION)
            steps += Op.MkdirPath(COLLECTION)
            for ((name, ref) in pictures.collection) steps += Op.PushAsset(ref, picture(name), ref.sha256)
            val captions = pictures.captions
            if (captions != null) steps += Op.PushAsset(captions, CAPTIONS, captions.sha256)
            steps += Op.RemoveFile(WALLPAPER)
        } else {
            steps += if (wallpaper != null) Op.PushAsset(wallpaper, WALLPAPER, wallpaper.sha256) else Op.RemoveFile(WALLPAPER)
            steps += Op.RemoveTree(COLLECTION)
        }
        steps += Op.RestartHome(launcher)
        return steps
    }

    override fun resetPlanSteps(): List<Op> = listOf(Op.RemoveFile(CONFIG), Op.RemoveFile(WALLPAPER), Op.RemoveTree(COLLECTION), Op.RestartHome(launcher))

    companion object {
        val CONFIG = RemotePath(RemoteDir.OVERLAY, listOf("config.json"))
        val WALLPAPER = RemotePath(RemoteDir.OVERLAY, listOf("wallpaper.jpg"))
        val COLLECTION = RemotePath(RemoteDir.OVERLAY, listOf("wallpapers"))
        val CAPTIONS = RemotePath(RemoteDir.OVERLAY, listOf("wallpapers", "captions.txt"))
        fun picture(name: String): RemotePath = RemotePath(RemoteDir.OVERLAY, listOf("wallpapers", name))
        const val MAX_CONFIG_BYTES = 64L * 1024
        const val MAX_WALLPAPER_BYTES = 300L * 1024
        const val MAX_COLLECTION_IMAGE_BYTES = 2L * 1024 * 1024
        const val MAX_CAPTIONS_BYTES = 256L * 1024
        // The names upstream's ThemeFiles accepts: letters, digits, dash, dot, one image extension.
        private val IMAGE_NAME = Regex("^[A-Za-z0-9_.-]+\\.(jpg|jpeg|png|webp)$", RegexOption.IGNORE_CASE)
    }
}
