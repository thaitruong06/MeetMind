package com.team7.meetmind.presentation.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val MeetMindShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

object MeetMindSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp

    val screenHorizontal = 20.dp
    val authHorizontal = 24.dp
    val cardPadding = 16.dp
    val heroPadding = 20.dp
    val itemGap = 12.dp
    val sectionGap = 24.dp
    val groupGap = 2.dp
    val bottomBarClearance = 24.dp
}

object MeetMindMotion {
    fun spatialFloatSpring() = spring<Float>(dampingRatio = 0.72f, stiffness = 380f)
    fun spatialDpSpring() = spring<Dp>(dampingRatio = 0.72f, stiffness = 380f)
    fun effectsColorSpring() = spring<Color>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
}

/**
 * Signature Material 3 Expressive segmented card stack geometry:
 * outer edges are deeply rounded while adjacent inner edges tighten cleanly.
 */
fun groupedItemShape(
    index: Int,
    count: Int,
    outerRadius: Dp = 22.dp,
    innerRadius: Dp = 6.dp
): RoundedCornerShape {
    if (count <= 1) return RoundedCornerShape(outerRadius)
    val top = if (index == 0) outerRadius else innerRadius
    val bottom = if (index == count - 1) outerRadius else innerRadius
    return RoundedCornerShape(
        topStart = top,
        topEnd = top,
        bottomEnd = bottom,
        bottomStart = bottom
    )
}
