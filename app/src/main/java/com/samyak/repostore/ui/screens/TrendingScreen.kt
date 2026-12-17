package com.samyak.repostore.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.samyak.repostore.R
import com.samyak.repostore.RepoStoreApp
import com.samyak.repostore.data.model.AppItem
import com.samyak.repostore.ui.cards.TrendingAppCard
import com.samyak.repostore.ui.cards.rememberRepoStoreCardColors
import com.samyak.repostore.ui.viewmodel.TrendingUiState
import com.samyak.repostore.ui.viewmodel.TrendingViewModel
import com.samyak.repostore.ui.viewmodel.TrendingViewModelFactory
import com.samyak.repostore.util.RateLimitDialog
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
fun TrendingRoute(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val viewModelStore = remember { ViewModelStore() }
    val viewModel = remember(viewModelStore, context) {
        val repository = (context.applicationContext as RepoStoreApp).repository
        ViewModelProvider(
            viewModelStore,
            TrendingViewModelFactory(repository)
        )[TrendingViewModel::class.java]
    }
    DisposableEffect(viewModelStore) {
        onDispose { viewModelStore.clear() }
    }

    val uiState by viewModel.uiState.collectAsState()
    var isRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(uiState) {
        when (val state = uiState) {
            is TrendingUiState.Error -> {
                isRefreshing = false
                RateLimitDialog.showIfNeeded(context, state.message)
            }
            TrendingUiState.Loading -> Unit
            is TrendingUiState.Success,
            TrendingUiState.Empty,
            is TrendingUiState.LoadingMore -> {
                isRefreshing = false
            }
        }
    }

    TrendingScreen(
        uiState = uiState,
        isRefreshing = isRefreshing,
        onRefresh = {
            isRefreshing = true
            viewModel.refresh()
        },
        onRetry = { viewModel.retry() },
        onLoadMore = { viewModel.loadMore() },
        onAppClick = { appItem ->
            context.openDetailScreen(appItem.repo.owner.login, appItem.repo.name)
        },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrendingScreen(
    uiState: TrendingUiState,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onAppClick: (AppItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val listState = rememberLazyListState()

    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible to info.totalItemsCount
        }
            .map { (lastVisible, total) -> total > 0 && lastVisible >= total - 2 }
            .distinctUntilChanged()
            .collect { nearEnd ->
                if (nearEnd) onLoadMore()
            }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surface
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = stringResource(R.string.trending),
                    color = colors.onSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp
                )
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                when (uiState) {
                    TrendingUiState.Loading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = colors.primary,
                                modifier = Modifier.size(36.dp),
                                strokeWidth = 3.dp
                            )
                        }
                    }

                    TrendingUiState.Empty -> {
                        StoreRetryState(
                            message = "No trending apps found",
                            onRetry = onRetry
                        )
                    }

                    is TrendingUiState.Error -> {
                        StoreRetryState(
                            message = uiState.message,
                            onRetry = onRetry
                        )
                    }

                    is TrendingUiState.Success -> {
                        TrendingAppList(
                            apps = uiState.apps,
                            isLoadingMore = false,
                            listState = listState,
                            onAppClick = onAppClick
                        )
                    }

                    is TrendingUiState.LoadingMore -> {
                        TrendingAppList(
                            apps = uiState.currentApps,
                            isLoadingMore = true,
                            listState = listState,
                            onAppClick = onAppClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendingAppList(
    apps: List<AppItem>,
    isLoadingMore: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onAppClick: (AppItem) -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(vertical = 8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(
            items = apps,
            key = { _, item -> item.repo.id }
        ) { index, appItem ->
            TrendingAppCard(
                item = appItem,
                position = index,
                onClick = { onAppClick(appItem) }
            )
        }

        if (isLoadingMore) {
            item(key = "trending_loading_more") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = colors.primary,
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp
                    )
                }
            }
        }
    }
}
