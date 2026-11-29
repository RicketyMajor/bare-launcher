package dev.ricketymajor.bare.home

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicLineTest {
    @Test fun playing() = assertEquals("▶ radiohead — nude  2:31/4:15", musicLine("Radiohead", "Nude", 151_000, 255_000, true))

    @Test fun pausedWithoutArtistOrDuration() = assertEquals("‖ nude", musicLine(null, "Nude", 0, 0, false))

    @Test fun positionClampedToDuration() = assertEquals("▶ a — b  4:15/4:15", musicLine("a", "b", 999_000, 255_000, true))
}
