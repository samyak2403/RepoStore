package com.samyak.repostore.ui.cards

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samyak.repostore.data.model.AppCategory

@Composable
fun CategoryChipCard(
    category: AppCategory,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val reducedMotion = rememberReducedMotion()
    val title = stringResource(category.titleRes)
    val shape = RoundedCornerShape(999.dp)

    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.surfaceContainerLow,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 500f),
        label = "categoryChipBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.onPrimary else colors.onSurface,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 500f),
        label = "categoryChipFg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.outlineVariant,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 500f),
        label = "categoryChipBorder"
    )

    Surface(
        modifier = modifier
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .clip(shape)
            .applePressableCard(onClick = onClick, scaleDown = 0.96f),
        shape = shape,
        color = containerColor,
        border = BorderStroke(0.75.dp, borderColor)
    ) {
        Text(
            text = title,
            color = contentColor,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            letterSpacing = 0.1.sp,
            lineHeight = 17.sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}
