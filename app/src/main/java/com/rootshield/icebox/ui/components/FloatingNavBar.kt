package com.rootshield.icebox.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private data class NavItem(val title: String, val icon: ImageVector)

private val NAV_ITEMS = listOf(
    NavItem("Файрвол", Icons.Filled.Lock),
    NavItem("Сниффер", Icons.Filled.Search),
    NavItem("IceBox", Icons.Filled.Settings),
    NavItem("Wakelock", Icons.Filled.Warning),
)

/**
 * Парящая капсула навигации: полупрозрачная поверхность (surfaceContainer, alpha 0.78),
 * тонкая обводка и пружинный индикатор активной вкладки.
 */
@Composable
fun FloatingNavBar(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(32.dp)

    Surface(
        modifier = modifier.fillMaxWidth().height(72.dp),
        shape = shape,
        color = scheme.surfaceContainer.copy(alpha = 0.78f),
        tonalElevation = 6.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.25f)),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(6.dp)) {
            val slot: Dp = maxWidth / NAV_ITEMS.size

            val indicatorX by animateDpAsState(
                targetValue = slot * selected,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                label = "indicatorX",
            )

            // Индикатор лежит под иконками
            Box(
                Modifier
                    .offset(x = indicatorX)
                    .width(slot)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(26.dp))
                    .background(scheme.primaryContainer)
            )

            Row(Modifier.fillMaxSize()) {
                NAV_ITEMS.forEachIndexed { index, item ->
                    val isSelected = index == selected
                    val tint by animateColorAsState(
                        targetValue = if (isSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        label = "tint$index",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(26.dp))
                            .clickable { onSelect(index) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(item.icon, contentDescription = item.title, tint = tint)
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
