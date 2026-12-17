package com.samyak.repostore.ui.cards

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samyak.repostore.data.model.AppItem

@Composable
fun AppTileCard(
    item: AppItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val repo = item.repo
    val appName = rememberRealAppName(repo)
    val starsText = remember(repo.stars) { formatCompactCount(repo.stars) }
    val shape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .width(112.dp)
            .clip(shape)
            .applePressableCard(onClick = onClick, scaleDown = 0.965f)
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        GlideAppIcon(
            iconUrls = item.iconUrls,
            fallbackUrl = repo.owner.avatarUrl,
            contentDescription = appName,
            size = 96.dp,
            shape = RoundedCornerShape(22.dp),
            borderStroke = BorderStroke(0.5.dp, colors.outlineVariant)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = appName,
            color = colors.onSurface,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.1).sp,
            lineHeight = 17.sp,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(2.dp))

        StarMetaLabel(
            starsText = starsText,
            textColor = colors.onSurfaceVariant,
            starTint = colors.onSurfaceVariant,
            starSize = 11.dp,
            fontSize = 11
        )
    }
}
