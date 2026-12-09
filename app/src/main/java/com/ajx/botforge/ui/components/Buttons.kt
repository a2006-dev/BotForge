package com.ajx.botforge.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ajx.botforge.ui.theme.ButtonShape
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.Sizes
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors

@Composable
fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val c = botColors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val bg = when {
        !enabled -> c.brandDisabled
        pressed -> c.brandPressed
        else -> c.brand
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.buttonHeight)
            .background(bg, ButtonShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled && !loading,
                onClick = onClick
            )
            .padding(horizontal = Spacing.lg),
        contentAlignment = Alignment.Center
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(Sizes.icon),
                color = c.textHigh,
                strokeWidth = 2.dp
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(Sizes.icon),
                        tint = if (enabled) c.textHigh else c.textLow
                    )
                }
                Text(
                    text = text,
                    color = if (enabled) c.textHigh else c.textLow,
                    fontSize = FontSize.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun SecondaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val c = botColors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    Box(
        modifier = modifier
            .heightIn(min = Sizes.buttonHeight)
            .background(if (pressed) c.bg4 else c.bg3, ButtonShape)
            .botBorder(if (pressed) c.lineStrong else c.line)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = Spacing.lg),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(Sizes.icon),
                    tint = c.textHigh
                )
            }
            Text(
                text = text,
                color = if (enabled) c.textHigh else c.textLow,
                fontSize = FontSize.body,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun DangerButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val c = botColors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    Box(
        modifier = modifier
            .heightIn(min = Sizes.buttonHeight)
            .background(if (pressed) c.danger.copy(alpha = 0.24f) else c.dangerGhost, ButtonShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = Spacing.lg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = c.danger,
            fontSize = FontSize.body,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun SmallButton(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val c = botColors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val bg = when {
        primary && !enabled -> c.brandDisabled
        primary && pressed -> c.brandPressed
        primary -> c.brand
        pressed -> c.bg4
        else -> c.bg3
    }

    Box(
        modifier = modifier
            .heightIn(min = Sizes.buttonSmall)
            .background(bg, ButtonShape)
            .then(if (primary) Modifier else Modifier.botBorder(if (pressed) c.lineStrong else c.line))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = Spacing.md),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (primary) c.textHigh else if (enabled) c.textHigh else c.textLow,
            fontSize = FontSize.small,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun TextButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val c = botColors
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = Sizes.touchTarget)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = Spacing.sm, vertical = Spacing.md),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) (color ?: c.brand) else c.textLow,
            fontSize = FontSize.body,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun IconTextButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val c = botColors
    Box(
        modifier = modifier
            .size(Sizes.touchTarget)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(Sizes.iconLarge),
            tint = if (enabled) (tint ?: c.textHigh) else c.textLow
        )
    }
}

private fun Modifier.botBorder(color: Color): Modifier =
    this.border(width = Sizes.hairline, color = color, shape = ButtonShape)
