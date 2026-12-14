package uk.hideapp.hide

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

/** The window width from which the screens have the two columns of the iPad, and the tabs a rail. */
val TwoColumnsWidth = 600.dp

/**
 * Whether the window is wide enough for two columns: the iPad's regular width. It is the window's
 * width, not the screen's, so half a tablet in split screen has one column.
 */
@Composable
fun hasTwoColumns(): Boolean {
    val width = LocalWindowInfo.current.containerSize.width
    return with(LocalDensity.current) { width.toDp() } >= TwoColumnsWidth
}

/**
 * One screen laid out for the width it has (Columns of HIDE para iPhone e iPad): two [Form]s side
 * by side where there is room, as on an iPad, and one with both, one under the other, where there
 * is not, as on a phone. [trailingFirstWhenNarrow] puts what would be on the right on top.
 */
@Composable
fun Columns(
    padding: PaddingValues,
    trailingFirstWhenNarrow: Boolean = false,
    leading: @Composable ColumnScope.() -> Unit,
    trailing: @Composable ColumnScope.() -> Unit,
) {
    if (hasTwoColumns()) {
        val direction = LocalLayoutDirection.current
        val top = padding.calculateTopPadding()
        val bottom = padding.calculateBottomPadding()
        Row(Modifier.fillMaxSize()) {
            Form(PaddingValues(start = padding.calculateStartPadding(direction), top = top, bottom = bottom), Modifier.weight(1f), leading)
            Form(PaddingValues(end = padding.calculateEndPadding(direction), top = top, bottom = bottom), Modifier.weight(1f), trailing)
        }
    } else {
        Form(padding) {
            if (trailingFirstWhenNarrow) {
                trailing()
                leading()
            } else {
                leading()
                trailing()
            }
        }
    }
}
