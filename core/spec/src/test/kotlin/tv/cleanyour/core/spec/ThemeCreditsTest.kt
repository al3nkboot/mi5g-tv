package tv.cleanyour.core.spec

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// 2.6.1: the pictures of the bundle are other people's work, and their licences are met by copying
// the credits the theme author wrote beside them. These tests keep that text in the build: a theme
// that ships pictures but loses its CREDITS.md fails here, not in a licence review months later.
class ThemeCreditsTest {

    private val themes = BundledThemeSource().bundled()

    @Test
    fun everyBorrowedPictureCarriesItsCredits() {
        val withPictures = themes.filter { it.images.isNotEmpty() }
        assertTrue(withPictures.size >= 20, "only ${withPictures.size} themes ship pictures")
        // Two collections are drawn from code by the launcher author himself (blocky and scenes), so
        // they credit no one. Every other collection holds someone else's photographs and must name
        // them: a theme that loses its CREDITS.md shows up here.
        val ownArt = setOf("blocky", "scenes")
        val missing = withPictures.filter { it.id !in ownArt && BundledThemeSource.credits(it.id) == null }.map { it.id }
        assertEquals(emptyList(), missing, "themes with borrowed pictures but no CREDITS.md")
        val credited = withPictures.count { BundledThemeSource.credits(it.id) != null }
        assertEquals(19, credited, "collections carrying an author's credits")
    }

    @Test
    fun theCreditsReadAsTheAuthorWroteThem() {
        // Aerial is NASA photography from Wikimedia Commons: the text must still name the source and
        // the licence, and must still carry the file links, not a summary of them.
        val text = assertNotNull(BundledThemeSource.credits("aerial"))
        assertTrue(text.contains("NASA"), "aerial credits no longer name NASA")
        assertTrue(text.contains("public domain"), "aerial credits no longer state the licence")
        assertTrue(text.contains("https://commons.wikimedia.org/"), "aerial credits lost the source links")
        assertTrue(text.contains(".jpg:"), "aerial credits lost the per-picture lines")
    }

    @Test
    fun aThemeWithNoPicturesHasNoCreditsToShow() {
        // The plain looks (default, minimal, onyx...) draw their own backgrounds: nothing to credit,
        // and the sheet must not list an empty section for them.
        assertNull(BundledThemeSource.credits("default"))
        assertNull(BundledThemeSource.credits("onyx"))
    }

    @Test
    fun anUnknownThemeIsNotAnError() {
        assertNull(BundledThemeSource.credits("no-such-theme"))
    }
}
