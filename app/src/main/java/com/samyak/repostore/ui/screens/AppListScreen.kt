package com.samyak.repostore.ui.screens

import android.content.Context
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.samyak.repostore.ui.cards.RankedAppRowCard
import com.samyak.repostore.ui.cards.applePressableCard
import com.samyak.repostore.ui.cards.rememberReducedMotion
import com.samyak.repostore.ui.cards.rememberRepoStoreCardColors
import com.samyak.repostore.ui.cards.showComposeScreenDialog
import com.samyak.repostore.ui.viewmodel.AppListUiState
import com.samyak.repostore.ui.viewmodel.AppListViewModel
import com.samyak.repostore.ui.viewmodel.AppListViewModelFactory
import com.samyak.repostore.ui.viewmodel.ListType
import com.samyak.repostore.util.RateLimitDialog

fun Context.openAppListScreen(
    listType: ListType,
    title: String,
    category: String? = null
) {
    showComposeScreenDialog { dismiss ->
        AppListRoute(
            listType = listType,
            title = title,
            category = category,
            onBackClick = dismiss
        )
    }
}

@Composable
fun AppListRoute(
    listType: ListType,
    title: String,
    category: String? = null,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val viewModelStore = remember(listType, category) { ViewModelStore() }
    val viewModel = remember(viewModelStore, listType, category) {
        val repository = (context.applicationContext as RepoStoreApp).repository
        ViewModelProvider(
            viewModelStore,
            AppListViewModelFactory(repository, listType.name, category)
        )[AppListViewModel::class.java]
    }

    DisposableEffect(viewModelStore) {
        onDispose { viewModelStore.clear() }
    }

    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState) {
        val errorState = uiState as? AppListUiState.Error ?: return@LaunchedEffect
        RateLimitDialog.showIfNeeded(context, errorState.message)
    }

    AppListScreen(
        title = title,
        uiState = uiState,
        onBackClick = onBackClick,
        onRefresh = { viewModel.refresh() },
        onRetry = { viewModel.retry() },
        onLoadMore = { viewModel.loadMore() },
        onItemClick = { appItem ->
            context.openDetailScreen(appItem.repo.owner.login, appItem.repo.name)
        },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppListScreen(
    title: String,
    uiState: AppListUiState,
    onBackClick: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onItemClick: (AppItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val listState = rememberLazyListState()

    val shouldLoadMore by remember(listState) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val totalCount = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalCount > 0 && lastVisible >= totalCount - 5
        }
    }

    LaunchedEffect(shouldLoadMore, uiState) {
        if (shouldLoadMore && uiState is AppListUiState.Success) {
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
                    text = title,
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
                when (uiState) {
                    is AppListUiState.Loading -> {
                        AppListSkeleton()
                    }

                    is AppListUiState.Empty -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.no_apps_found),
                                color = colors.onSurfaceVariant,
                                fontSize = 15.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    is AppListUiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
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

                    is AppListUiState.Success,
                    is AppListUiState.LoadingMore -> {
                        val apps = when (uiState) {
                            is AppListUiState.Success -> uiState.apps
                            is AppListUiState.LoadingMore -> uiState.currentApps
                            else -> emptyList()
                        }

                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            itemsIndexed(
                                items = apps,
                                key = { _, item -> item.repo.id }
                            ) { index, item ->
                                RankedAppRowCard(
                                    item = item,
                                    rank = index + 1,
                                    onClick = { onItemClick(item) }
                                )
                            }

                            if (uiState is AppListUiState.LoadingMore) {
                                item(key = "loading_more_footer") {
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

@Composable
private fun AppListSkeleton() {
    val colors = rememberRepoStoreCardColors()
    val reducedMotion = rememberReducedMotion()
    val pulseAlpha = if (reducedMotion) {
        0.55f
    } else {
        val transition = rememberInfiniteTransition(label = "appListSkeletonPulse")
        val animated by transition.animateFloat(
            initialValue = 0.4f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850),
                repeatMode = RepeatMode.Reverse
            ),
            label = "appListSkeletonAlpha"
        )
        animated
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 4.dp)
            .graphicsLayer { alpha = pulseAlpha }
    ) {
        repeat(8) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.surfaceVariant)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceVariant)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .height(15.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.surfaceVariant)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.surfaceVariant)
                    )
                }
            }
        }
    }
}
