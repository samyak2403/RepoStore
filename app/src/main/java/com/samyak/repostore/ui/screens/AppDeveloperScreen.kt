package com.samyak.repostore.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samyak.repostore.R
import com.samyak.repostore.RepoStoreApp
import com.samyak.repostore.data.model.GitHubUser
import com.samyak.repostore.ui.cards.GlideAppIcon
import com.samyak.repostore.ui.cards.applePressableCard
import com.samyak.repostore.ui.cards.rememberRepoStoreCardColors
import com.samyak.repostore.util.RateLimitDialog
import com.samyak.repostore.util.openExternalUrl

sealed interface AppDeveloperUiState {
    data object Loading : AppDeveloperUiState
    data class Success(
        val user: GitHubUser,
        val contributors: List<GitHubUser>
    ) : AppDeveloperUiState
    data class Error(val message: String) : AppDeveloperUiState
}

private const val DEVELOPER_USERNAME = "samyak2403"

@Composable
fun AppDeveloperRoute(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var reloadTick by remember { mutableIntStateOf(0) }
    var uiState by remember { mutableStateOf<AppDeveloperUiState>(AppDeveloperUiState.Loading) }

    LaunchedEffect(reloadTick) {
        uiState = AppDeveloperUiState.Loading
        val repository = (context.applicationContext as RepoStoreApp).repository
        val userResult = repository.getUser(DEVELOPER_USERNAME)
        val contributorsResult = repository.getContributors(DEVELOPER_USERNAME, "RepoStore")

        userResult.fold(
            onSuccess = { user ->
                uiState = AppDeveloperUiState.Success(
                    user = user,
                    contributors = contributorsResult.getOrDefault(emptyList())
                )
            },
            onFailure = { error ->
                val errorMsg = error.message ?: context.getString(R.string.network_error)
                uiState = AppDeveloperUiState.Error(errorMsg)
                RateLimitDialog.showIfNeeded(context, errorMsg)
            }
        )
    }

    AppDeveloperScreen(
        uiState = uiState,
        onBackClick = onBackClick,
        onRetryClick = { reloadTick++ },
        onOpenUrl = { url -> context.openExternalUrl(url) },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDeveloperScreen(
    uiState: AppDeveloperUiState,
    onBackClick: () -> Unit,
    onRetryClick: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    var showContributorsSheet by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .applePressableCard(onClick = onBackClick, scaleDown = 0.92f),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = stringResource(R.string.back),
                        tint = colors.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Text(
                    text = stringResource(R.string.developer),
                    color = colors.onSurface,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    lineHeight = 24.sp
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when (uiState) {
                    is AppDeveloperUiState.Loading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = colors.primary,
                                strokeWidth = 2.5.dp
                            )
                        }
                    }

                    is AppDeveloperUiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val shape = RoundedCornerShape(16.dp)
                            Surface(
                                modifier = Modifier
                                    .clip(shape)
                                    .applePressableCard(onClick = onRetryClick, scaleDown = 0.98f),
                                shape = shape,
                                color = colors.surfaceContainerLow,
                                border = BorderStroke(0.75.dp, colors.outlineVariant)
                            ) {
                                Text(
                                    text = "${uiState.message}\n\n${stringResource(R.string.tap_to_retry)}",
                                    color = colors.error,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
                                )
                            }
                        }
                    }

                    is AppDeveloperUiState.Success -> {
                        val user = uiState.user
                        val contributors = uiState.contributors

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(24.dp)
                        ) {
                            // Profile Header
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                GlideAppIcon(
                                    iconUrls = emptyList(),
                                    fallbackUrl = user.avatarUrl,
                                    contentDescription = user.name ?: user.login,
                                    size = 120.dp,
                                    borderStroke = BorderStroke(0.75.dp, colors.outlineVariant),
                                    circleCrop = true
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Text(
                                    text = user.name ?: user.login,
                                    color = colors.onSurface,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.45).sp,
                                    lineHeight = 30.sp,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(4.dp))

                                Text(
                                    text = stringResource(R.string.username_format, user.login),
                                    color = colors.onSurfaceVariant,
                                    fontSize = 15.sp,
                                    letterSpacing = 0.1.sp,
                                    textAlign = TextAlign.Center
                                )

                                if (!user.bio.isNullOrEmpty()) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = user.bio,
                                        color = colors.onSurface,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(24.dp))

                            // Stats Card
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = colors.surfaceContainerLow,
                                border = BorderStroke(0.75.dp, colors.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                ) {
                                    DeveloperStatColumn(
                                        value = user.publicRepos.toString(),
                                        label = stringResource(R.string.repositories),
                                        modifier = Modifier.weight(1f)
                                    )
                                    DeveloperStatColumn(
                                        value = user.followers.toString(),
                                        label = stringResource(R.string.followers),
                                        modifier = Modifier.weight(1f)
                                    )
                                    DeveloperStatColumn(
                                        value = user.following.toString(),
                                        label = stringResource(R.string.following),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            // Info rows
                            val hasInfo = !user.location.isNullOrEmpty() ||
                                !user.company.isNullOrEmpty() ||
                                !user.blog.isNullOrEmpty()
                            if (hasInfo) {
                                Spacer(modifier = Modifier.height(24.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (!user.location.isNullOrEmpty()) {
                                        DeveloperInfoRow(
                                            iconRes = R.drawable.ic_location,
                                            text = user.location
                                        )
                                    }
                                    if (!user.company.isNullOrEmpty()) {
                                        DeveloperInfoRow(
                                            iconRes = R.drawable.ic_company,
                                            text = user.company
                                        )
                                    }
                                    if (!user.blog.isNullOrEmpty()) {
                                        DeveloperInfoRow(
                                            iconRes = R.drawable.ic_link,
                                            text = user.blog,
                                            textColor = colors.developerName,
                                            onClick = { onOpenUrl(user.blog) }
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(24.dp))

                            // View on GitHub Button
                            Button(
                                onClick = { onOpenUrl(user.htmlUrl) },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primary,
                                    contentColor = colors.onPrimary
                                ),
                                contentPadding = PaddingValues(vertical = 12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_github_mark),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.view_github_profile),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.1).sp
                                )
                            }

                            // Contributors Section
                            if (contributors.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(24.dp))

                                Text(
                                    text = stringResource(R.string.contributors),
                                    color = colors.onSurface,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.2).sp
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                val maxToShow = 6
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    contributors.take(maxToShow).forEach { contributor ->
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .applePressableCard(
                                                    onClick = { onOpenUrl(contributor.htmlUrl) },
                                                    scaleDown = 0.92f
                                                )
                                        ) {
                                            GlideAppIcon(
                                                iconUrls = emptyList(),
                                                fallbackUrl = contributor.avatarUrl,
                                                contentDescription = contributor.name ?: contributor.login,
                                                size = 40.dp,
                                                borderStroke = BorderStroke(0.5.dp, colors.outlineVariant),
                                                circleCrop = true
                                            )
                                        }
                                    }

                                    if (contributors.size > maxToShow) {
                                        val remaining = contributors.size - maxToShow
                                        Surface(
                                            modifier = Modifier
                                                .height(40.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .applePressableCard(
                                                    onClick = { showContributorsSheet = true },
                                                    scaleDown = 0.94f
                                                ),
                                            shape = RoundedCornerShape(999.dp),
                                            color = colors.surfaceContainerLow,
                                            border = BorderStroke(0.75.dp, colors.outlineVariant)
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 12.dp)
                                            ) {
                                                Text(
                                                    text = "+$remaining",
                                                    color = colors.onSurfaceVariant,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (showContributorsSheet) {
                            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                            ModalBottomSheet(
                                onDismissRequest = { showContributorsSheet = false },
                                sheetState = sheetState,
                                containerColor = colors.surface,
                                contentColor = colors.onSurface
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                ) {
                                    Text(
                                        text = stringResource(R.string.contributors),
                                        color = colors.onSurface,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = (-0.25).sp,
                                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                                    )

                                    LazyColumn(
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        items(
                                            items = contributors,
                                            key = { it.login }
                                        ) { contributor ->
                                            val rowShape = RoundedCornerShape(14.dp)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(rowShape)
                                                    .applePressableCard(
                                                        onClick = {
                                                            showContributorsSheet = false
                                                            onOpenUrl(contributor.htmlUrl)
                                                        },
                                                        scaleDown = 0.985f
                                                    )
                                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                GlideAppIcon(
                                                    iconUrls = emptyList(),
                                                    fallbackUrl = contributor.avatarUrl,
                                                    contentDescription = contributor.name ?: contributor.login,
                                                    size = 40.dp,
                                                    borderStroke = BorderStroke(0.5.dp, colors.outlineVariant),
                                                    circleCrop = true
                                                )
                                                Spacer(modifier = Modifier.width(16.dp))
                                                Text(
                                                    text = contributor.name ?: contributor.login,
                                                    color = colors.onSurface,
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))
                                }
                            }
                        }
                    }
                }

                // Soft scroll-edge fade under the top bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(colors.surface, Color.Transparent)
                            )
                        )
                )
            }
        }
    }
}

@Composable
private fun DeveloperStatColumn(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = colors.onSurface,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = colors.onSurfaceVariant,
            fontSize = 12.sp,
            letterSpacing = 0.15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DeveloperInfoRow(
    @DrawableRes iconRes: Int,
    text: String,
    textColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null
) {
    val colors = rememberRepoStoreCardColors()
    val resolvedColor = if (textColor == Color.Unspecified) colors.onSurface else textColor
    val rowModifier = if (onClick != null) {
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .applePressableCard(onClick = onClick, scaleDown = 0.985f)
            .padding(vertical = 4.dp)
    } else {
        Modifier.fillMaxWidth()
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = text,
            color = resolvedColor,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
