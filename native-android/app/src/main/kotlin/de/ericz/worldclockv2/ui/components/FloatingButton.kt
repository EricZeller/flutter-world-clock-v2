package de.ericz.worldclockv2.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * Flutter's `FloatingActionButton`, or its [small][isSmall] variant, which
 * takes 48 dp although it looks 40 dp wide. [label] tells what it does, to
 * screen readers and on a long press.
 */
@Composable
fun FloatingButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    isSmall: Boolean = false,
) {
    val shape = RoundedCornerShape(if (isSmall) 12.dp else 16.dp)
    Tooltip(label, modifier) {
        Box(
            Modifier
                .minimumInteractiveComponentSize()
                .size(if (isSmall) 40.dp else 56.dp)
                .flutterShadow(6.dp, shape)
                .clip(shape)
                .background(containerColor)
                .clickable(
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onPrimaryContainer),
                    role = Role.Button,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(icon), contentDescription = label, tint = contentColor) }
    }
}
