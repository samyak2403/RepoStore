package com.samyak.repostore.ui.cards

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.samyak.repostore.R

@Composable
fun ScreenshotCard(
    imageUrl: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val shape = RoundedCornerShape(14.dp)

    Surface(
        modifier = modifier
            .padding(horizontal = 4.dp)
            .width(120.dp)
            .height(200.dp)
            .clip(shape)
            .applePressableCard(onClick = onClick, scaleDown = 0.97f),
        shape = shape,
        color = colors.surfaceContainerLow,
        border = BorderStroke(0.75.dp, colors.outlineVariant)
    ) {
        GlideSingleImageBox(
            imageUrl = imageUrl,
            placeholderResId = R.drawable.bg_screenshot_placeholder,
            centerCrop = true,
            modifier = Modifier.fillMaxSize()
        )
    }
}
