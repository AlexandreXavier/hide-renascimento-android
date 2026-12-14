package uk.hideapp.hide

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The iPhone's grouped `Form`: sections one under the other, scrolling together, inside the
 * [padding] of the screen.
 */
@Composable
fun Form(padding: PaddingValues, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                // Above the keyboard, so that the field being written scrolls into view.
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        content = content,
    )
}

/**
 * A `Section` of the [Form]: an optional header over its rows, grouped on one surface, and an
 * optional [footer] under them.
 */
@Composable
fun FormSection(
    header: String? = null,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (header != null) {
            Text(
                text = header,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() },
            )
        }
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(content = content)
        }
        if (footer != null) {
            Box(Modifier.padding(horizontal = 16.dp)) {
                ProvideTextStyle(MaterialTheme.typography.bodySmall) { footer() }
            }
        }
    }
}

/** The text under a [FormSection], in the error colour when it says what went wrong. */
@Composable
fun FormFooter(text: String, error: Boolean = false) {
    Text(text, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A line of text after its icon, in a row of a [FormSection]: the iPhone's `Label`. */
@Composable
fun FormNote(
    text: String,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(icon), contentDescription = null, tint = color)
        Text(text, color = color, modifier = Modifier.weight(1f))
    }
}

/**
 * A row of a [FormSection] that acts: a title after its icon, if it has one, dimmed while it is not
 * [enabled], in the error colour when it is [destructive].
 */
@Composable
fun FormButton(
    title: String,
    @DrawableRes icon: Int?,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val color = tint.copy(alpha = if (enabled) 1f else 0.38f)
    ListItem(
        headlineContent = { Text(title, color = color) },
        leadingContent = icon?.let { { Icon(painterResource(it), contentDescription = null, tint = color) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    )
}

/**
 * A row of a [FormSection] that opens another screen: the iPhone's `NavigationLink`, with its icon.
 * [selected] when what it opens is in the column beside it.
 */
@Composable
fun FormLink(title: String, @DrawableRes icon: Int, selected: Boolean = false, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        leadingContent = { Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        colors = ListItemDefaults.colors(containerColor = selectedRowColor(selected)),
        modifier = Modifier.clickable(onClick = onClick).selectedRow(selected),
    )
}

/** The background of a row of a list, marked while what it opens is in the column beside it. */
@Composable
fun selectedRowColor(selected: Boolean): Color =
    if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent

/** Says that a row is [selected], only when it is: a row in one column is never selected. */
fun Modifier.selectedRow(selected: Boolean): Modifier = if (selected) semantics { this.selected = true } else this

/** The colours of a text field that is a row of a [FormSection]: no box and no line of its own. */
@Composable
fun formTextFieldColors(): TextFieldColors =
    TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
    )

/**
 * The line between two rows of a [FormSection], from where their text starts: after the icon of a
 * row that has one, by default.
 */
@Composable
fun FormDivider(start: Dp = 56.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = start),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}
