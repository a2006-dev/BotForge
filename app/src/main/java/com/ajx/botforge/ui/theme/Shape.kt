package com.ajx.botforge.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val BotForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(Radius.xs),
    small = RoundedCornerShape(Radius.sm),
    medium = RoundedCornerShape(Radius.md),
    large = RoundedCornerShape(Radius.lg),
    extraLarge = RoundedCornerShape(Radius.xl)
)

val CardShape = RoundedCornerShape(Radius.lg)

val ButtonShape = RoundedCornerShape(Radius.md)

val InputShape = RoundedCornerShape(Radius.md)

val PillShape = RoundedCornerShape(Radius.full)

val SheetShape = RoundedCornerShape(topStart = Radius.xl, topEnd = Radius.xl)

val DialogShape = RoundedCornerShape(Radius.lg)
