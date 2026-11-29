package com.offcalls.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Radii from prototype: 14 card / 12 banner / 10 button & input / 6 tag.
 * Mapped to Material 3 buckets so default components pick the right one.
 */
val OffCallsShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),   // tag
    small      = RoundedCornerShape(8.dp),   // small button / pill
    medium     = RoundedCornerShape(10.dp),  // button / input
    large      = RoundedCornerShape(14.dp),  // card
    extraLarge = RoundedCornerShape(18.dp),  // heads-up notification
)
