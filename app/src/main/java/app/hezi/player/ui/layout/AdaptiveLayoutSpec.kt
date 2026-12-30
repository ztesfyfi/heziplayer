package app.hezi.player.ui.layout

enum class AppWindowWidth { COMPACT, MEDIUM, EXPANDED }

data class AdaptiveLayoutSpec(
    val useNavigationRail: Boolean,
    val useTwoPaneDetail: Boolean,
    val horizontalPaddingDp: Int
)

/** Shared phone, tablet, and television layout policy. */
fun adaptiveLayoutSpec(width: AppWindowWidth, isTelevision: Boolean): AdaptiveLayoutSpec =
    AdaptiveLayoutSpec(
        useNavigationRail = isTelevision || width != AppWindowWidth.COMPACT,
        useTwoPaneDetail = isTelevision || width == AppWindowWidth.EXPANDED,
        horizontalPaddingDp = when {
            isTelevision -> 44
            width == AppWindowWidth.EXPANDED -> 40
            else -> 20
        }
    )
