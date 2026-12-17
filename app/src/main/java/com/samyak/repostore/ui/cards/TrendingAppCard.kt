package com.samyak.repostore.ui.cards

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.samyak.repostore.data.model.AppItem

@Composable
fun TrendingAppCard(
    item: AppItem,
    position: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    HeroAppCard(
        item = item,
        position = position,
        includeScreenshotNames = false,
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .height(184.dp)
    )
}
