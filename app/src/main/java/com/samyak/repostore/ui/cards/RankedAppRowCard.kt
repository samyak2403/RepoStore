package com.samyak.repostore.ui.cards

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samyak.repostore.data.model.AppItem
import com.samyak.repostore.data.model.AppTag
import com.samyak.repostore.data.model.FavoriteApp

@Composable
fun RankedAppRowCard(
    item: AppItem,
    rank: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val repo = item.repo
    val appName = rememberRealAppName(repo)
    RankedAppRowCardContent(
        rank = rank,
        appName = appName,
        developer = repo.owner.login,
        stars = repo.stars,
        language = repo.language ?: "Code",
        iconUrls = item.iconUrls,
        fallbackIconUrl = repo.owner.avatarUrl,
        tag = item.tag?.takeIf { it == AppTag.NEW || it == AppTag.UPDATED },
        installedPackageName = null,
        onClick = onClick,
        modifier = modifier
    )
}

@Composable
fun RankedAppRowCard(
    item: FavoriteApp,
    rank: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appName = rememberRealAppName(
        fullName = item.fullName,
        owner = item.ownerLogin,
        name = item.name,
        language = item.language
    )
    val installedPackageName = remember(item.ownerAvatarUrl) {
        if (item.ownerAvatarUrl.startsWith("pkg:")) item.ownerAvatarUrl.substring(4) else null
    }
    RankedAppRowCardContent(
        rank = rank,
        appName = appName,
        developer = item.ownerLogin,
        stars = item.stars,
        language = item.language ?: "Code",
        iconUrls = emptyList(),
        fallbackIconUrl = item.ownerAvatarUrl,
        tag = null,
        installedPackageName = installedPackageName,
        onClick = onClick,
        modifier = modifier
    )
}

@Composable
private fun RankedAppRowCardContent(
    rank: Int,
    appName: String,
    developer: String,
    stars: Int,
    language: String,
    iconUrls: List<String>,
    fallbackIconUrl: String,
    tag: AppTag?,
    installedPackageName: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val starsText = remember(stars) { formatCompactCount(stars) }
    val shape = RoundedCornerShape(14.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .applePressableCard(onClick = onClick, scaleDown = 0.985f)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = rank.toString(),
            color = colors.onSurfaceVariant,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 24.dp)
        )

        Spacer(modifier = Modifier.width(12.dp))

        GlideAppIcon(
            iconUrls = iconUrls,
            fallbackUrl = fallbackIconUrl,
            contentDescription = appName,
            size = 56.dp,
            shape = RoundedCornerShape(14.dp),
            borderStroke = BorderStroke(0.5.dp, colors.outlineVariant),
            installedPackageName = installedPackageName
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = appName,
                color = colors.onSurface,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.2).sp,
                lineHeight = 20.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = developer,
                color = colors.onSurfaceVariant,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                StarMetaLabel(
                    starsText = starsText,
                    textColor = colors.onSurfaceVariant,
                    starTint = colors.onSurfaceVariant,
                    starSize = 12.dp,
                    fontSize = 11
                )

                MetaDot(color = colors.onSurfaceVariant)

                Text(
                    text = language,
                    color = colors.onSurfaceVariant,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (tag != null) {
            Spacer(modifier = Modifier.width(8.dp))
            AppTagPill(tag = tag, colors = colors)
        }
    }
}
