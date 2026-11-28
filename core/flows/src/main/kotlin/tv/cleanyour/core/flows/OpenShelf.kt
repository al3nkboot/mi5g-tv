package tv.cleanyour.core.flows

/**
 * M7: Open Shelf (https://github.com/wingedpanther/openshelf), an open-source Android TV app
 * store. It is an external optional app: Mi5G TV never bundles it and never copies its code or
 * APK. When the person taps Install in TV tools, the phone downloads the APK from Open Shelf's
 * own GitHub release over HTTPS and feeds it to the existing ADB sideload path.
 */
object OpenShelf {
    const val FILE_NAME = "OpenShelf.apk"

    /** The project's "latest release" asset; GitHub redirects it to the release asset host. */
    const val RELEASE_URL = "https://github.com/wingedpanther/openshelf/releases/latest/download/OpenShelf.apk"

    /** The credit line's link, opened on the phone; never used to download. */
    const val PROJECT_URL = "https://github.com/wingedpanther/openshelf"

    /** ~60 MB: a body larger than this is refused before anything is stored on the phone. */
    const val MAX_BYTES = 60L * 1024L * 1024L

    /** An APK is a ZIP, so it starts with the ZIP local-file magic "PK" (0x50 0x4B). */
    fun hasZipMagic(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()

    /** 1 byte to [MAX_BYTES]; an empty body or one over the cap is refused. */
    fun withinSizeCap(size: Long): Boolean = size in 1..MAX_BYTES
}
