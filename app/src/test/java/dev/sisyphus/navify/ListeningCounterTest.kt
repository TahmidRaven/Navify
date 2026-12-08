package dev.sisyphus.navify

import org.junit.Assert.*
import org.junit.Test

class ListeningCounterTest {
    private val owner = "a".repeat(64)
    private val wall = 1_700_000_000_000L
    private fun counter() = ListeningCounter { "visit-1" }.apply { start(owner, "track-1", 0) }

    @Test fun halfTrackCountsExactlyOnceWithOriginalStartTimestamp() {
        val c = counter()
        assertNull(c.sample(0, wall, true, 60_000))
        assertNull(c.sample(29_999, wall + 29_999, true, 60_000))
        assertEquals(ListeningEvent("visit-1", owner, "track-1", wall), c.sample(30_000, wall + 30_000, true, 60_000))
        assertNull(c.sample(90_000, wall + 90_000, true, 60_000))
    }

    @Test fun longTrackCountsAtFourMinutes() {
        val c = counter(); c.sample(0, wall, true, 900_000)
        assertNull(c.sample(239_999, wall + 239_999, true, 900_000))
        assertNotNull(c.sample(240_000, wall + 240_000, true, 900_000))
    }

    @Test fun pauseAndBufferingTimeDoNotCount() {
        val c = counter(); c.sample(0, wall, true, 30_000)
        c.sample(5_000, wall + 5_000, false, 30_000)
        assertNull(c.sample(100_000, wall + 100_000, false, 30_000))
        c.sample(100_000, wall + 100_000, true, 30_000)
        assertNotNull(c.sample(110_000, wall + 110_000, true, 30_000))
    }

    @Test fun shortClipsAndUnownedMediaNeverCount() {
        val c = counter(); c.sample(0, wall, true, 29_999)
        assertNull(c.sample(120_000, wall + 120_000, true, 29_999))
        c.start(null, "local-file", 120_000); c.sample(120_000, wall, true, 60_000)
        assertNull(c.sample(240_000, wall + 120_000, true, 60_000))
    }

    @Test fun seekPositionCannotInflateElapsedListeningTime() {
        // The counter intentionally has no playback-position input.
        val c = counter(); c.sample(0, wall, true, 60_000)
        assertNull(c.sample(1_000, wall + 1_000, true, 60_000))
        assertNull(c.sample(2_000, wall + 2_000, true, 60_000))
    }

    @Test fun repeatStartsANewVisitWithoutDuplicatingThePreviousOne() {
        var id = 0
        val c = ListeningCounter { "visit-${++id}" }
        c.start(owner, "same-track", 0); c.sample(0, wall, true, 30_000)
        val first = c.sample(15_000, wall + 15_000, true, 30_000)!!
        c.start(owner, "same-track", 15_000); c.sample(15_000, wall + 15_000, true, 30_000)
        val second = c.sample(30_000, wall + 30_000, true, 30_000)!!
        assertNotEquals(first.id, second.id)
        assertEquals(wall + 15_000, second.startedAtMs)
    }

    @Test fun disabledTimeIsNotCountedOrBackdated() {
        val c = counter(); c.sample(0, wall, true, 30_000, enabled = false)
        c.sample(60_000, wall + 60_000, true, 30_000, enabled = false)
        assertNull(c.sample(60_000, wall + 60_000, true, 30_000, enabled = true))
        assertEquals(wall + 60_000, c.sample(75_000, wall + 75_000, true, 30_000)!!.startedAtMs)
    }

    @Test fun unknownDurationWaitsForMetadata() {
        val c = counter(); c.sample(0, wall, true, 0)
        assertNull(c.sample(20_000, wall + 20_000, true, 0))
        assertNotNull(c.sample(20_000, wall + 20_000, true, 32_000))
    }
}
