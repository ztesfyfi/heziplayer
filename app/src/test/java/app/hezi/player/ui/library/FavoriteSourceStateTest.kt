package app.hezi.player.ui.library

import app.hezi.player.domain.local.SavedTvBoxSite
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoriteSourceStateTest {
    private val enabledSite = SavedTvBoxSite(
        id = "provider-a",
        name = "Provider A",
        baseUrl = "https://example.test",
        apiType = "MACCMS_JSON",
        enabled = true,
        updatedAtEpochMs = 1L
    )

    @Test
    fun matchingEnabledSiteIsAvailable() {
        assertEquals(
            FavoriteSourceState.AVAILABLE,
            classifyFavoriteSource("provider-a", listOf(enabledSite))
        )
    }

    @Test
    fun matchingDisabledSiteIsRetainedAndMarkedDisabled() {
        assertEquals(
            FavoriteSourceState.DISABLED,
            classifyFavoriteSource("provider-a", listOf(enabledSite.copy(enabled = false)))
        )
    }

    @Test
    fun missingSiteIsMarkedRemoved() {
        assertEquals(
            FavoriteSourceState.REMOVED,
            classifyFavoriteSource("provider-a", emptyList())
        )
    }

    @Test
    fun localMediaDoesNotRequireTvBoxSite() {
        assertEquals(
            FavoriteSourceState.NOT_APPLICABLE,
            classifyFavoriteSource("local", emptyList())
        )
    }
}
