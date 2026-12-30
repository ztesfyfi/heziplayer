package app.hezi.player.ui.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutSpecTest {
    @Test
    fun compactPhoneUsesBottomNavigationAndSinglePane() {
        val spec = adaptiveLayoutSpec(AppWindowWidth.COMPACT, isTelevision = false)
        assertFalse(spec.useNavigationRail)
        assertFalse(spec.useTwoPaneDetail)
        assertEquals(20, spec.horizontalPaddingDp)
    }

    @Test
    fun mediumTabletUsesRailAndSinglePane() {
        val spec = adaptiveLayoutSpec(AppWindowWidth.MEDIUM, isTelevision = false)
        assertTrue(spec.useNavigationRail)
        assertFalse(spec.useTwoPaneDetail)
        assertEquals(20, spec.horizontalPaddingDp)
    }

    @Test
    fun expandedTabletUsesRailAndTwoPaneDetail() {
        val spec = adaptiveLayoutSpec(AppWindowWidth.EXPANDED, isTelevision = false)
        assertTrue(spec.useNavigationRail)
        assertTrue(spec.useTwoPaneDetail)
        assertEquals(40, spec.horizontalPaddingDp)
    }

    @Test
    fun televisionAlwaysUsesRailAndTwoPaneDetail() {
        val spec = adaptiveLayoutSpec(AppWindowWidth.COMPACT, isTelevision = true)
        assertTrue(spec.useNavigationRail)
        assertTrue(spec.useTwoPaneDetail)
        assertEquals(44, spec.horizontalPaddingDp)
    }
}
