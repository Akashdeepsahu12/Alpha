package com.couplefit.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val Shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),     // iOS Badges / Small elements
    medium = RoundedCornerShape(18.dp),   // Veri buttons / fields
    large = RoundedCornerShape(30.dp),    // Veri card radius
    extraLarge = RoundedCornerShape(40.dp) // Veri sheets
)

