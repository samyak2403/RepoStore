package com.samyak.repostore.ui.screens

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.samyak.repostore.R
import com.samyak.repostore.RepoStoreApp
import com.samyak.repostore.data.model.AppItem
import com.samyak.repostore.ui.cards.GlideAppIcon
import com.samyak.repostore.ui.cards.RankedAppRowCard
import com.samyak.repostore.ui.cards.applePressableCard
import com.samyak.repostore.ui.cards.rememberRepoStoreCardColors
import com.samyak.repostore.ui.cards.showComposeScreenDialog
import com.samyak.repostore.ui.viewmodel.DeveloperUiState
import com.samyak.repostore.ui.viewmodel.DeveloperViewModel
import com.samyak.repostore.ui.viewmodel.DeveloperViewModelFactory
import com.samyak.repostore.util.RateLimitDialog
import com.samyak.repostore.util.openExternalUrl

fun Context.openDeveloperScreen(
    developerName: String,
    avatarUrl: String? = null
) {
    if (developerName.isBlank()) return
    showComposeScreenDialog { dismiss ->
        DeveloperRoute(
            developerName = developerName,
            avatarUrl = avatarUrl,
            onBackClick = dismiss
        )
    }
}

@Composable
fun DeveloperRoute(
    developerName: String,
    avatarUrl: String? = null,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val viewModelStore = remember(developerName) { ViewModelStore() }
    val viewModel = remember(viewModelStore, developerName) {
        val repository = (context.applicationContext as RepoStoreApp).repository
        ViewModelProvider(
            viewModelStore,
            DeveloperViewModelFactory(repository, developerName)
        )[DeveloperViewModel::class.java]
    }

    DisposableEffect(viewModelStore) {
        onDispose { viewModelStore.clear() }
    }

    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState) {
        val error = uiState as? DeveloperUiState.Error ?: return@LaunchedEffect
        RateLimitDialog.showIfNeeded(context, error.message)
    }

    DeveloperScreen(
        developerName = developerName,
        avatarUrl = avatarUrl,
        uiState = uiState,
        onBackClick = onBackClick,
        onRefresh = { viewModel.refresh() },
        onRetry = { viewModel.retry() },
        onLoadMore = { viewModel.loadMore() },
        onGithubProfileClick = {
            context.openExternalUrl("https://github.com/$developerName")
        },
        onAppClick = { appItem ->
            context.openDetailScreen(appItem.repo.owner.login, appItem.repo.name)
        },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperScreen(
    developerName: String,
    avatarUrl: String?,
    uiState: DeveloperUiState,
    onBackClick: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onGithubProfileClick: () -> Unit,
    onAppClick: (AppItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val listState = rememberLazyListState()

    val apps = when (uiState) {
        is DeveloperUiState.Success -> uiState.apps
        is DeveloperUiState.LoadingMore -> uiState.currentApps
        else -> emptyList()
    }

    val shouldLoadMore by remember(listState) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val totalCount = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalCount > 0 && lastVisible >= totalCount - 5
        }
    }

    LaunchedEffect(shouldLoadMore, uiState) {
        if (shouldLoadMore && uiState is DeveloperUiState.Success) {
            onLoadMore()
        }
    }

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
                    text = developerName,
                    color = colors.onSurface,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    lineHeight = 24.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            PullToRefreshBox(
                isRefreshing = false,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    item(key = "developer_header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            GlideAppIcon(
                                iconUrls = emptyList(),
                                fallbackUrl = avatarUrl ?: "",
                                contentDescription = developerName,
                                size = 80.dp,
                                borderStroke = BorderStroke(0.75.dp, colors.outlineVariant),
                                circleCrop = true
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = developerName,
                                color = colors.onSurface,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                                lineHeight = 28.sp,
                                textAlign = TextAlign.Center
                            )

                            if (apps.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.repositories_count, apps.size),
                                    color = colors.onSurfaceVariant,
                                    fontSize = 13.5.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedButton(
                                onClick = onGithubProfileClick,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.outlineVariant),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = colors.primary
                                ),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_github_mark),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.view_github_profile),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)

                        Text(
                            text = stringResource(R.string.repositories),
                            color = colors.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.2).sp,
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .padding(top = 16.dp, bottom = 8.dp)
                        )
                    }

                    when (uiState) {
                        is DeveloperUiState.Loading -> {
                            item(key = "developer_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = colors.primary,
                                        strokeWidth = 2.5.dp
                                    )
                                }
                            }
                        }

                        is DeveloperUiState.Empty -> {
                            item(key = "developer_empty") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.no_repos_found),
                                        color = colors.onSurfaceVariant,
                                        fontSize = 15.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        is DeveloperUiState.Error -> {
                            item(key = "developer_error") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val shape = RoundedCornerShape(16.dp)
                                    Surface(
                                        modifier = Modifier
                                            .clip(shape)
                                            .applePressableCard(onClick = onRetry, scaleDown = 0.98f),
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
                        }

                        is DeveloperUiState.Success,
                        is DeveloperUiState.LoadingMore -> {
                            itemsIndexed(
                                items = apps,
                                key = { _, item -> item.repo.id }
                            ) { index, item ->
                                RankedAppRowCard(
                                    item = item,
                                    rank = index + 1,
                                    onClick = { onAppClick(item) }
                                )
                            }

                            if (uiState is DeveloperUiState.LoadingMore) {
                                item(key = "developer_loading_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp),
                                        contentAlignment = Alignment.Center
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
