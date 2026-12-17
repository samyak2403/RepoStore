package com.samyak.repostore.ui.cards

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.samyak.repostore.data.model.AppItem

@Composable
fun FeaturedAppCard(
    item: AppItem,
    position: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    HeroAppCard(
        item = item,
        position = position,
        includeScreenshotNames = true,
        onClick = onClick,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp)
    )
}
