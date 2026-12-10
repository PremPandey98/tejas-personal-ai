package com.prem.tejas.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object TejasRadius {
    val extraSmall = 4.dp
    val small = 8.dp
    val medium = 12.dp
    val large = 16.dp
    val spatial = 20.dp
    val extraLarge = 24.dp
}

object TejasShapeTokens {
    val ButtonShape = RoundedCornerShape(TejasRadius.medium)
    val CardShape = RoundedCornerShape(TejasRadius.large)
    val SpatialGlassShape = RoundedCornerShape(TejasRadius.spatial)
    val FloatingNavShape = RoundedCornerShape(TejasRadius.extraLarge)
    val InputShape = RoundedCornerShape(TejasRadius.medium)
    val ChipShape = RoundedCornerShape(TejasRadius.small)
    val SheetShape = RoundedCornerShape(
        topStart = TejasRadius.extraLarge,
        topEnd = TejasRadius.extraLarge
    )
}

val TejasShapes = Shapes(
    extraSmall = RoundedCornerShape(TejasRadius.extraSmall),
    small = RoundedCornerShape(TejasRadius.small),
    medium = RoundedCornerShape(TejasRadius.medium),
    large = RoundedCornerShape(TejasRadius.large),
    extraLarge = RoundedCornerShape(TejasRadius.extraLarge)
)
