package dev.sisyphus.navify

import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Test

class NavifyIconsTest {
    private val icons get() = listOf(
        NavifyIcons.Play, NavifyIcons.Pause, NavifyIcons.Previous, NavifyIcons.Next,
        NavifyIcons.Shuffle, NavifyIcons.Queue, NavifyIcons.Heart, NavifyIcons.HeartFilled,
        NavifyIcons.Wave, NavifyIcons.Home, NavifyIcons.Search, NavifyIcons.Library,
        NavifyIcons.Settings, NavifyIcons.Back, NavifyIcons.ChevronRight, NavifyIcons.Refresh,
        NavifyIcons.Close, NavifyIcons.Logout, NavifyIcons.Cloud, NavifyIcons.Wifi,
        NavifyIcons.Eye, NavifyIcons.EyeOff, NavifyIcons.Repeat, NavifyIcons.RepeatOne,
        NavifyIcons.Download, NavifyIcons.Trash, NavifyIcons.Check,
    )

    @Test fun allApprovedTablerAssetsBuildAsNativeVectors() {
        assertEquals(27, icons.size)
        assertEquals(27, icons.map { it.name }.distinct().size)
        icons.forEach { icon ->
            assertTrue(icon.name, icon.name.startsWith("Tabler."))
            assertEquals(24.dp, icon.defaultWidth)
            assertEquals(24.dp, icon.defaultHeight)
            assertEquals(24f, icon.viewportWidth, 0f)
            assertEquals(24f, icon.viewportHeight, 0f)
            assertTrue(icon.name, icon.root.size > 0)
            for (index in 0 until icon.root.size) {
                assertTrue(icon.name, (icon.root[index] as VectorPath).pathData.isNotEmpty())
            }
        }
    }

    @Test fun filledTransportAndOutlineRepeatMatchTheApprovedStyles() {
        listOf(NavifyIcons.Play, NavifyIcons.Pause, NavifyIcons.HeartFilled).forEach {
            val path = it.root[0] as VectorPath
            assertNotNull(path.fill)
            assertNull(path.stroke)
        }
        listOf(NavifyIcons.Repeat, NavifyIcons.RepeatOne, NavifyIcons.Previous, NavifyIcons.Next).forEach {
            val path = it.root[0] as VectorPath
            assertNull(path.fill)
            assertNotNull(path.stroke)
            assertEquals(2f, path.strokeLineWidth, 0f)
        }
        assertEquals("Tabler.outline.repeat", NavifyIcons.Repeat.name)
        assertEquals("Tabler.outline.repeat-once", NavifyIcons.RepeatOne.name)
        assertNotEquals(NavifyIcons.Repeat, NavifyIcons.RepeatOne)
    }

    @Test fun navigationMirrorsWithoutReversingTransportOrRepeat() {
        listOf(NavifyIcons.Back, NavifyIcons.Logout, NavifyIcons.Queue).forEach { assertTrue(it.autoMirror) }
        listOf(NavifyIcons.Previous, NavifyIcons.Next, NavifyIcons.Repeat, NavifyIcons.RepeatOne).forEach { assertFalse(it.autoMirror) }
    }
}
