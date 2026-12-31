package app.hezi.player.ui.library

import app.hezi.player.domain.local.FavoriteSourceState
import app.hezi.player.domain.local.SavedTvBoxSite
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoriteSourceStateTest {
    @Test
    fun missingSiteIsMarkedRemovedWithoutDeletingFavorite() {
        assertEquals(FavoriteSourceState.REMOVED, favoriteSourceState("gone", emptyList()))
    }

    @Test
    fun disabledSiteIsMarkedDisabled() {
        assertEquals(
            FavoriteSourceState.DISABLED,
            favoriteSourceState("site", listOf(site(enabled = false)))
        )
    }

    @Test
    fun enabledSupportedSiteIsAvailable() {
        assertEquals(
            FavoriteSourceState.AVAILABLE,
            favoriteSourceState("site", listOf(site()))
        )
    }

    @Test
    fun enabledUnsupportedSiteIsMarkedUnsupported() {
        assertEquals(
            FavoriteSourceState.UNSUPPORTED,
            favoriteSourceState("site", listOf(site(apiType = "TVBOX_JS")))
        )
    }

    private fun site(
        enabled: Boolean = true,
        apiType: String = "MACCMS_JSON"
    ) = SavedTvBoxSite(
        id = "site",
        name = "Site",
        baseUrl = "http://192.168.1.10:8767/api.php",
        apiType = apiType,
        enabled = enabled,
        updatedAtEpochMs = 1L
    )
}
