package tv.cleanyour.app

import java.io.File
import java.io.InputStream
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import tv.cleanyour.core.model.BlobRef
import tv.cleanyour.core.model.Sha256
import tv.cleanyour.core.registry.DiskBlobStore
import tv.cleanyour.core.spec.BundledThemeSource
import tv.cleanyour.core.store.BlobStore
import tv.cleanyour.testing.fixtures.sha256Of
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// T7 required behaviour 2: BlobRef.path must be an absolute file (W2 opens File(blob.path)), and
// W4's wallpapers are bundled: refs. The graph's ThemeSource copies each wallpaper once into the
// BlobStore and hands out refs to those files.
class ThemeWallpaperTest {
    @get:Rule val tmp = TemporaryFolder()

    private class Counting(private val inner: BlobStore) : BlobStore by inner {
        val puts = AtomicInteger()
        override suspend fun put(sha256: Sha256, source: InputStream, expectedSize: Long): BlobRef { puts.incrementAndGet(); return inner.put(sha256, source, expectedSize) }
    }

    private fun store() = Counting(DiskBlobStore(File(tmp.root, "artifacts"), File(tmp.root, "bundled"), { null }))

    @Test fun everyWallpaperIsAnAbsoluteFileWithItsDigest() {
        val bundled = BundledThemeSource().bundled()
        assertTrue(bundled.any { it.wallpaper?.path?.startsWith(BundledThemeSource.PREFIX) == true }, "W4 still ships bundled: refs")
        val blobs = store()
        val themes = MaterializedThemeSource(BundledThemeSource(), blobs).bundled()
        assertEquals(bundled.map { it.id }, themes.map { it.id })
        for ((before, after) in bundled.zip(themes)) {
            assertEquals(before.doc, after.doc)
            val w = before.wallpaper ?: continue
            val ref = assertNotNull(after.wallpaper)
            val f = File(ref.path)
            assertTrue(f.isAbsolute && f.isFile, ref.path)
            assertEquals(w.sha256, ref.sha256)
            assertEquals(w.size, ref.size)
            assertEquals(w.sha256, sha256Of(f.readBytes()))
        }
    }

    @Test fun eachWallpaperIsCopiedOnceAndAgainOnlyWhenTheCacheLostIt() = runBlocking {
        val blobs = store()
        val source = MaterializedThemeSource(BundledThemeSource(), blobs)
        val wallpapers = BundledThemeSource().bundled().mapNotNull { it.wallpaper }
        val pictures = BundledThemeSource().bundled().sumOf { it.images.size }
        assertTrue(pictures > 0, "collections are bundled")
        val distinct = wallpapers.map { it.sha256 }.distinct().size
        assertTrue(distinct < wallpapers.size, "two themes share one picture, so it is stored once")
        source.prepare()
        assertEquals(distinct, blobs.puts.get(), "start copies the single wallpapers only")
        source.bundled(); source.bundled()
        assertEquals(distinct + pictures, blobs.puts.get(), "each picture copied once")
        blobs.delete(wallpapers.first().sha256)   // the system cleared the cache
        val again = source.bundled().firstNotNullOf { it.wallpaper?.takeIf { w -> w.sha256 == wallpapers.first().sha256 } }
        assertTrue(File(again.path).isFile)
        assertEquals(distinct + pictures + 1, blobs.puts.get())
    }

    // RFC-THEMES-1: a collection reaches the transport as files, every one of them, with its digest.
    @Test fun everyCollectionPictureIsAnAbsoluteFileWithItsDigest() {
        val blobs = store()
        val themes = MaterializedThemeSource(BundledThemeSource(), blobs).bundled()
        val aerial = assertNotNull(themes.firstOrNull { it.id == "aerial" })
        assertEquals(10, aerial.images.size)
        assertEquals(null, aerial.wallpaper)
        for (image in aerial.images) {
            val f = File(image.ref.path)
            assertTrue(f.isAbsolute && f.isFile, image.ref.path)
            assertEquals(image.ref.size, f.length())
            assertEquals(image.ref.sha256, sha256Of(f.readBytes()))
            assertNotNull(image.caption, "captions.txt gives every picture a name")
        }
    }

    @Test fun aWallpaperThatCannotBeStoredDropsItsTheme() {
        val failing = object : BlobStore by store() {
            override suspend fun put(sha256: Sha256, source: InputStream, expectedSize: Long): BlobRef = throw java.io.IOException("disk full")
        }
        val errors = mutableListOf<String>()
        val themes = MaterializedThemeSource(BundledThemeSource(), failing, onError = { m, _ -> errors += m }).bundled()
        val withWallpaper = BundledThemeSource().bundled().filter { it.wallpaper != null }.map { it.id }
        val pictures = BundledThemeSource().bundled().sumOf { it.images.size }
        assertTrue(withWallpaper.isNotEmpty())
        val withPictures = BundledThemeSource().bundled().filter { it.wallpaper != null || it.images.isNotEmpty() }.map { it.id }
        assertTrue(themes.none { it.id in withWallpaper })
        assertTrue(themes.none { it.id in withPictures }, "a collection theme whose pictures fail leaves the picker too")
        assertTrue(themes.all { it.wallpaper == null && it.images.isEmpty() })
        assertEquals(withWallpaper.size + pictures, errors.size)
    }
}
