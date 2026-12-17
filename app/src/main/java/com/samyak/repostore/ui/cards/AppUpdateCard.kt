package com.samyak.repostore.ui.cards

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samyak.repostore.R
import com.samyak.repostore.ui.adapter.AppUpdateAdapter
import com.samyak.repostore.ui.viewmodel.AppUpdate
import com.samyak.repostore.util.ApkArchitectureHelper
import java.util.Locale

@Composable
fun AppUpdateCard(
    item: AppUpdate,
    state: AppUpdateAdapter.ItemState,
    onItemClick: () -> Unit,
    onUpdateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val arch = remember(item.asset.name) {
        ApkArchitectureHelper.getShortArchitectureName(item.asset.name)
    }
    val sizeText = remember(item.sizeBytes, arch) {
        "${formatUpdateSize(item.sizeBytes)} • $arch"
    }
    val shape = RoundedCornerShape(14.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .applePressableCard(onClick = onItemClick, scaleDown = 0.985f)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlideAppIcon(
            iconUrls = emptyList(),
            fallbackUrl = "",
            contentDescription = item.appName,
            size = 48.dp,
            shape = RoundedCornerShape(12.dp),
            borderStroke = BorderStroke(0.5.dp, colors.outlineVariant),
            installedPackageName = item.packageName
        )

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.appName,
                color = colors.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                lineHeight = 20.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "${item.installedVersion} → ${item.latestVersion}",
                color = colors.primary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(1.dp))

            Text(
                text = sizeText,
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                letterSpacing = 0.15.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        when (state) {
            is AppUpdateAdapter.ItemState.Idle -> {
                OutlinedButton(
                    onClick = onUpdateClick,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, colors.outlineVariant),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = colors.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    modifier = Modifier.defaultMinSize(minWidth = 80.dp, minHeight = 40.dp)
                ) {
                    Text(
                        text = stringResource(R.string.update),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.1.sp,
                        maxLines = 1
                    )
                }
            }

            is AppUpdateAdapter.ItemState.Downloading -> {
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, colors.outlineVariant),
                    colors = ButtonDefaults.outlinedButtonColors(
                        disabledContentColor = colors.onSurfaceVariant
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    modifier = Modifier.defaultMinSize(minWidth = 80.dp, minHeight = 40.dp)
                ) {
                    Text(
                        text = "${state.progress}%",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            is AppUpdateAdapter.ItemState.Installing -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 80.dp, minHeight = 40.dp)
                        .padding(horizontal = 20.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.2.dp,
                        color = colors.primary
                    )
                }
            }
        }
    }
}

private fun formatUpdateSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    }
}
