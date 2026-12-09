@file:OptIn(ExperimentalMaterial3Api::class)

package app.tus

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val MenuShape = RoundedCornerShape(12.dp)
private val MenuElevation = 2.dp
private val SnackbarShape = RoundedCornerShape(4.dp)
private val MenuIconSize = 18.dp

/** Brand bar: brand ink with onBrand title (serif Title Large) and icons, the same in light and dark. */
@Composable
fun TusTopBar(
    title: String,
    navigation: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = LocalTusColors.current
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = navigation,
        actions = actions,
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = colors.brand,
                scrolledContainerColor = colors.brand,
                navigationIconContentColor = colors.onBrand,
                titleContentColor = colors.onBrand,
                actionIconContentColor = colors.onBrand,
            ),
    )
}

/** Icon button for the brand bar: onBrand glyph and ring, since primary and error fail on brand ink. */
@Composable
fun TusBarIconButton(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
) {
    TusIconButton(icon, description, onClick, tint = LocalTusColors.current.onBrand)
}

/** Section 14 menu: surfaceContainer, 12 dp radius, elevation 2. */
@Composable
fun TusMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = MenuShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shadowElevation = MenuElevation,
        content = content,
    )
}

/** 48 dp row with an 18 dp leading icon. */
@Composable
fun TusMenuItem(
    text: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = {
            Icon(painter = painterResource(icon), contentDescription = null, modifier = Modifier.size(MenuIconSize))
        },
        onClick = onClick,
        enabled = enabled,
        colors = MenuDefaults.itemColors(textColor = onSurface, leadingIconColor = onSurface),
    )
}

/** Snackbar: inverse surface, 4 dp radius, polite live region. Replaces system toasts. */
@Composable
fun TusSnackbarHost(state: SnackbarHostState) {
    SnackbarHost(state) { data -> Snackbar(snackbarData = data, shape = SnackbarShape) }
}
