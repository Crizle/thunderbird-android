package net.thunderbird.components.ui.bolt.atom.icon.outlined

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import net.thunderbird.components.ui.bolt.atom.icon.Icon
import net.thunderbird.components.ui.bolt.atom.icon.icon
import net.thunderbird.components.ui.bolt.atom.icon.iconPath

@Suppress("MagicNumber")
internal val OutlinedCalendarIcon: ImageVector by lazy {
    icon(
        name = "OutlinedCalendarIcon",
        viewportWidth = 24.0f,
        viewportHeight = 24.0f,
    ) {
        iconPath {
            moveTo(x = 20.0f, y = 3.0f)
            horizontalLineToRelative(dx = -1.0f)
            lineTo(x = 19.0f, y = 1.0f)
            horizontalLineToRelative(dx = -2.0f)
            verticalLineToRelative(dy = 2.0f)
            lineTo(x = 7.0f, y = 3.0f)
            lineTo(x = 7.0f, y = 1.0f)
            lineTo(x = 5.0f, y = 1.0f)
            verticalLineToRelative(dy = 2.0f)
            lineTo(x = 4.0f, y = 3.0f)
            curveToRelative(
                dx1 = -1.1f,
                dy1 = 0.0f,
                dx2 = -2.0f,
                dy2 = 0.9f,
                dx3 = -2.0f,
                dy3 = 2.0f,
            )
            verticalLineToRelative(dy = 16.0f)
            curveToRelative(
                dx1 = 0.0f,
                dy1 = 1.1f,
                dx2 = 0.9f,
                dy2 = 2.0f,
                dx3 = 2.0f,
                dy3 = 2.0f,
            )
            horizontalLineToRelative(dx = 16.0f)
            curveToRelative(
                dx1 = 1.1f,
                dy1 = 0.0f,
                dx2 = 2.0f,
                dy2 = -0.9f,
                dx3 = 2.0f,
                dy3 = -2.0f,
            )
            lineTo(x = 22.0f, y = 5.0f)
            curveToRelative(
                dx1 = 0.0f,
                dy1 = -1.1f,
                dx2 = -0.9f,
                dy2 = -2.0f,
                dx3 = -2.0f,
                dy3 = -2.0f,
            )
            close()
            moveTo(x = 20.0f, y = 21.0f)
            lineTo(x = 4.0f, y = 21.0f)
            lineTo(x = 4.0f, y = 10.0f)
            horizontalLineToRelative(dx = 16.0f)
            verticalLineToRelative(dy = 11.0f)
            close()
            moveTo(x = 20.0f, y = 8.0f)
            lineTo(x = 4.0f, y = 8.0f)
            lineTo(x = 4.0f, y = 5.0f)
            horizontalLineToRelative(dx = 16.0f)
            verticalLineToRelative(dy = 3.0f)
            close()
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun Preview() {
    Icon(imageVector = OutlinedCalendarIcon, contentDescription = null)
}
