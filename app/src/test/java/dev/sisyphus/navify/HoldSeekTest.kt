package dev.sisyphus.navify

import org.junit.Assert.assertEquals
import org.junit.Test

class HoldSeekTest {
    @Test fun `hold seeking works for short and multi hour audio and clamps to track bounds`() {
        assertEquals(12_000L, seekPosition(10_000, 2_000, 180_000))
        assertEquals(8_000L, seekPosition(10_000, -2_000, 180_000))
        assertEquals(3_602_000L, seekPosition(3_600_000, 2_000, 7_200_000))
        assertEquals(0L, seekPosition(500, -2_000, 180_000))
        assertEquals(180_000L, seekPosition(179_000, 2_000, 180_000))
    }

    @Test fun `unknown duration and extreme seek arithmetic never wrap around`() {
        assertEquals(12_000L, seekPosition(10_000, 2_000, 0))
        assertEquals(0L, seekPosition(10_000, Long.MIN_VALUE, 0))
        assertEquals(Long.MAX_VALUE, seekPosition(Long.MAX_VALUE - 1, 2_000, -1))
        assertEquals(0L, seekPosition(-1, -2_000, 10_000))
    }
}
