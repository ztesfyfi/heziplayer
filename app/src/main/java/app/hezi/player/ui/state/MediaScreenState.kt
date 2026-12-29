package app.hezi.player.ui.state

/** Shared state contract for Home, Browse, Search, Library, and Settings screens. */
sealed interface MediaScreenState<out T> {
    data object Loading : MediaScreenState<Nothing>
    data class Content<T>(val value: T) : MediaScreenState<T>
    data object Empty : MediaScreenState<Nothing>
    data class Error(val message: String, val cause: Throwable? = null) : MediaScreenState<Nothing>
}
