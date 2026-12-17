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
import androidx.compose.material3.Surface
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

@Composable
fun AppListCard(
    item: AppItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val repo = item.repo
    val appName = rememberRealAppName(repo)
    val starsText = remember(repo.stars) { formatCompactCount(repo.stars, groupUnderThousand = true) }
    val shape = RoundedCornerShape(18.dp)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(shape)
            .applePressableCard(onClick = onClick),
        shape = shape,
        color = colors.surface,
        border = BorderStroke(0.75.dp, colors.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                GlideAppIcon(
                    iconUrls = item.iconUrls,
                    fallbackUrl = repo.owner.avatarUrl,
                    contentDescription = appName,
                    size = 56.dp,
                    borderStroke = BorderStroke(0.5.dp, colors.outlineVariant),
                    circleCrop = true
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = appName,
                        color = colors.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                        lineHeight = 20.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = repo.owner.login,
                        color = colors.developerName,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    item.latestRelease?.let { release ->
                        Text(
                            text = release.tagName,
                            color = colors.onSurfaceVariant,
                            fontSize = 11.sp,
                            letterSpacing = 0.2.sp,
                            lineHeight = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (item.tag != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    AppTagPill(tag = item.tag, colors = colors)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = repo.description ?: "No description available",
                color = colors.onSurfaceVariant,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                StarMetaLabel(
                    starsText = starsText,
                    textColor = colors.onSurfaceVariant,
                    starTint = colors.onSurfaceVariant,
                    starSize = 12.dp,
                    fontSize = 12
                )

                MetaDot(color = colors.onSurfaceVariant)

                Text(
                    text = repo.language ?: "Unknown",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
