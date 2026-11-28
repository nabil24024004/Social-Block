package com.neosparkx.socialblock

import com.neosparkx.socialblock.model.Platform
import org.junit.Assert.assertEquals
import org.junit.Test

class CleanSocialOrderTest {

    @Test
    fun normalizeOrder_preservesCustomOrderDeduplicatesAndAppendsMissing() {
        val partialWithDupes = listOf(
            Platform.FACEBOOK,
            Platform.REDDIT,
            Platform.FACEBOOK,
            Platform.YOUTUBE
        )

        val normalized = Platform.normalizeOrder(partialWithDupes)

        assertEquals(Platform.entries.size, normalized.size)
        assertEquals(Platform.entries.toSet(), normalized.toSet())
        assertEquals(Platform.FACEBOOK, normalized[0])
        assertEquals(Platform.REDDIT, normalized[1])
        assertEquals(Platform.YOUTUBE, normalized[2])
        assertEquals(Platform.INSTAGRAM, normalized[3])
    }

    @Test
    fun moveInOrder_reordersSafelyAndClampsInvalidIndices() {
        val start = Platform.entries.toList()

        // Move Reddit (last, index 7) to first (index 0)
        val redditFirst = Platform.moveInOrder(start, 7, 0)
        assertEquals(Platform.REDDIT, redditFirst[0])
        assertEquals(Platform.INSTAGRAM, redditFirst[1])
        assertEquals(Platform.entries.size, redditFirst.size)

        // Out-of-bounds indices leave list intact
        assertEquals(redditFirst, Platform.moveInOrder(redditFirst, -1, 2))
        assertEquals(redditFirst, Platform.moveInOrder(redditFirst, 2, 99))
    }

    @Test
    fun movePlatformBy_shiftsEarlierAndLaterWithBoundaryClamping() {
        val start = Platform.entries.toList()

        // Moving first element earlier is a no-op
        assertEquals(start, Platform.movePlatformBy(start, Platform.INSTAGRAM, -1))

        // Move YouTube (index 1) earlier -> index 0
        val ytFirst = Platform.movePlatformBy(start, Platform.YOUTUBE, -1)
        assertEquals(Platform.YOUTUBE, ytFirst[0])
        assertEquals(Platform.INSTAGRAM, ytFirst[1])

        // Move YouTube later -> back to index 1
        val restored = Platform.movePlatformBy(ytFirst, Platform.YOUTUBE, +1)
        assertEquals(start, restored)

        // Moving last element later is a no-op
        assertEquals(start, Platform.movePlatformBy(start, Platform.REDDIT, +1))
    }
}
