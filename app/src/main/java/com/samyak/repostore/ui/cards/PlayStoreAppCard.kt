package com.samyak.repostore.ui.cards

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samyak.repostore.data.model.AppItem
import java.util.Locale

@Composable
fun PlayStoreAppCard(
    item: AppItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val repo = item.repo
    val appName = rememberRealAppName(repo)
    val starsText = remember(repo.stars) { formatCompactCount(repo.stars) }
    val subtitle = remember(repo.language, repo.topics) {
        listOfNotNull(
            repo.language?.takeIf { it.isNotBlank() },
            repo.topics?.firstOrNull()?.takeIf { it.isNotBlank() }
        ).takeIf { it.isNotEmpty() }?.joinToString(" • ")
    }
    val apkSize = remember(item.latestRelease) { formatApkSize(item) }
    val shape = RoundedCornerShape(14.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .applePressableCard(onClick = onClick, scaleDown = 0.98f)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlideAppIcon(
            iconUrls = item.iconUrls,
            fallbackUrl = repo.owner.avatarUrl,
            contentDescription = appName,
            size = 56.dp,
            shape = RoundedCornerShape(14.dp),
            borderStroke = BorderStroke(0.5.dp, colors.outlineVariant)
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = appName,
                color = colors.onSurface,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.15).sp,
                lineHeight = 19.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = colors.onSurfaceVariant,
                    fontSize = 11.5.sp,
                    letterSpacing = 0.15.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                StarMetaLabel(
                    starsText = starsText,
                    textColor = colors.onSurfaceVariant,
                    starTint = colors.onSurfaceVariant,
                    starSize = 11.dp,
                    fontSize = 11
                )

                if (apkSize != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = apkSize,
                        color = colors.onSurfaceVariant,
                        fontSize = 11.sp,
                        letterSpacing = 0.15.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun formatApkSize(item: AppItem): String? {
    val apkSize = item.latestRelease?.assets
        ?.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
        ?.size
        ?: return null
    if (apkSize <= 0) return null
    val megabytes = apkSize / (1024.0 * 1024.0)
    return if (megabytes >= 10) {
        String.format(Locale.US, "%.0f MB", megabytes)
    } else {
        String.format(Locale.US, "%.1f MB", megabytes)
    }
}
