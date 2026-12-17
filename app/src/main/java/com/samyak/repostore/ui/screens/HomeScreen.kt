package com.samyak.repostore.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.samyak.repostore.R
import com.samyak.repostore.RepoStoreApp
import com.samyak.repostore.data.model.AppCategory
import com.samyak.repostore.data.model.AppItem
import com.samyak.repostore.ui.adapter.AppShelf
import com.samyak.repostore.ui.cards.applePressableCard
import com.samyak.repostore.ui.cards.rememberRepoStoreCardColors
import com.samyak.repostore.ui.viewmodel.HomeUiState
import com.samyak.repostore.ui.viewmodel.HomeViewModel
import com.samyak.repostore.ui.viewmodel.HomeViewModelFactory
import com.samyak.repostore.ui.viewmodel.ListType
import com.samyak.repostore.util.RateLimitDialog
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun HomeRoute(
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val viewModelStore = remember { ViewModelStore() }
    val viewModel = remember(viewModelStore, context) {
        val repository = (context.applicationContext as RepoStoreApp).repository
        ViewModelProvider(
            viewModelStore,
            HomeViewModelFactory(repository)
        )[HomeViewModel::class.java]
    }
    DisposableEffect(viewModelStore) {
        onDispose { viewModelStore.clear() }
    }

    val uiState by viewModel.uiState.collectAsState()
    val categoryApps by viewModel.categoryApps.collectAsState()
    val newReleaseApps by viewModel.newReleaseApps.collectAsState()
    var isRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(uiState) {
        when (val state = uiState) {
            is HomeUiState.Error -> {
                isRefreshing = false
                RateLimitDialog.showIfNeeded(context, state.message)
            }
            HomeUiState.Loading -> Unit
            is HomeUiState.Success,
            HomeUiState.Empty,
            is HomeUiState.LoadingMore -> {
                isRefreshing = false
            }
        }
    }

    HomeScreen(
        uiState = uiState,
        newReleaseApps = newReleaseApps,
        displayCategories = viewModel.displayCategories,
        categoryApps = categoryApps,
        isRefreshing = isRefreshing,
        onSearchClick = onSearchClick,
        onMoreCategoriesClick = { context.openCategoriesScreen() },
        onRefresh = {
            isRefreshing = true
            viewModel.refresh()
        },
        onRetry = { viewModel.retry() },
        onLoadCategory = { viewModel.loadCategoryIfNeeded(it) },
        onLoadMoreCategories = { viewModel.loadMoreCategories() },
        onFeaturedSeeMoreClick = {
            context.openAppListScreen(
                ListType.FEATURED,
                context.getString(R.string.recommended_for_you),
                AppCategory.ALL.name
            )
        },
        onNewReleasesSeeMoreClick = {
            context.openAppListScreen(
                ListType.UPDATED,
                context.getString(R.string.new_releases),
                AppCategory.ALL.name
            )
        },
        onCategorySeeMoreClick = { category ->
            context.openAppListScreen(
                ListType.CATEGORY,
                context.getString(category.titleRes),
                category.name
            )
        },
        onAppClick = { appItem ->
            context.openDetailScreen(appItem.repo.owner.login, appItem.repo.name)
        },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    newReleaseApps: List<AppItem>,
    displayCategories: List<AppCategory>,
    categoryApps: Map<AppCategory, List<AppItem>>,
    isRefreshing: Boolean,
    onSearchClick: () -> Unit,
    onMoreCategoriesClick: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLoadCategory: (AppCategory) -> Unit,
    onLoadMoreCategories: () -> Unit,
    onFeaturedSeeMoreClick: () -> Unit,
    onNewReleasesSeeMoreClick: () -> Unit,
    onCategorySeeMoreClick: (AppCategory) -> Unit,
    onAppClick: (AppItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val visibleTabCategories = remember(displayCategories) { displayCategories.take(5) }
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var pendingScrollCategory by remember { mutableStateOf<AppCategory?>(null) }
    val categorySectionOffset = if (newReleaseApps.isNotEmpty()) 2 else 1

    val loadedCategorySections = remember(displayCategories, categoryApps) {
        displayCategories.mapIndexedNotNull { index, category ->
            val apps = categoryApps[category]?.takeIf { it.isNotEmpty() } ?: return@mapIndexedNotNull null
            val style = if (index % 2 == 0) AppShelf.Style.ROWS else AppShelf.Style.TILES
            Triple(category, apps, style)
        }
    }

    LaunchedEffect(loadedCategorySections, pendingScrollCategory, categorySectionOffset) {
        val targetCategory = pendingScrollCategory ?: return@LaunchedEffect
        val loadedIndex = loadedCategorySections.indexOfFirst { it.first == targetCategory }
        if (loadedIndex >= 0) {
            pendingScrollCategory = null
            listState.animateScrollToItem(loadedIndex + categorySectionOffset)
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible to layoutInfo.totalItemsCount
        }
            .map { (lastVisible, total) -> total > 0 && lastVisible >= total - 2 }
            .distinctUntilChanged()
            .collect { nearEnd ->
                if (nearEnd) onLoadMoreCategories()
            }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surface
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Search Bar like Play Store
            val searchShape = RoundedCornerShape(24.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .height(48.dp)
                    .clip(searchShape)
                    .applePressableCard(onClick = onSearchClick, scaleDown = 0.985f),
                shape = searchShape,
                color = colors.surfaceVariant
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = stringResource(R.string.search),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )

                    Spacer(modifier = Modifier.width(14.dp))

                    Text(
                        text = stringResource(R.string.search_apps_games),
                        color = colors.onSurfaceVariant,
                        fontSize = 15.5.sp,
                        modifier = Modifier.weight(1f)
                    )

                    Icon(
                        painter = painterResource(R.drawable.ic_github_mark),
                        contentDescription = stringResource(R.string.profile),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Category Tab Strip (All + first 5 categories + More)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
            ) {
                item(key = "tab_all") {
                    HomeCategoryTabChip(
                        label = stringResource(AppCategory.ALL.titleRes),
                        selected = selectedTabIndex == 0,
                        onClick = {
                            selectedTabIndex = 0
                            pendingScrollCategory = null
                            scope.launch { listState.animateScrollToItem(0) }
                        }
                    )
                }

                itemsIndexed(
                    items = visibleTabCategories,
                    key = { _, category -> "tab_${category.name}" }
                ) { idx, category ->
                    val tabIndex = idx + 1
                    HomeCategoryTabChip(
                        label = stringResource(category.titleRes),
                        selected = selectedTabIndex == tabIndex,
                        onClick = {
                            selectedTabIndex = tabIndex
                            onLoadCategory(category)
                            val loadedIdx = loadedCategorySections.indexOfFirst { it.first == category }
                            if (loadedIdx >= 0) {
                                pendingScrollCategory = null
                                scope.launch { listState.animateScrollToItem(loadedIdx + categorySectionOffset) }
                            } else {
                                pendingScrollCategory = category
                            }
                        }
                    )
                }

                item(key = "tab_more") {
                    HomeCategoryTabChip(
                        label = stringResource(R.string.more),
                        selected = false,
                        onClick = {
                            selectedTabIndex = 0
                            onMoreCategoriesClick()
                        }
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                when (uiState) {
                    HomeUiState.Loading -> {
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

                    HomeUiState.Empty -> {
                        StoreRetryState(
                            message = stringResource(R.string.no_apps_found),
                            onRetry = onRetry
                        )
                    }

                    is HomeUiState.Error -> {
                        StoreRetryState(
                            message = uiState.message,
                            onRetry = onRetry
                        )
                    }

                    is HomeUiState.Success -> {
                        HomeFeedList(
                            featuredSource = uiState.apps,
                            newReleaseSource = newReleaseApps,
                            loadedCategorySections = loadedCategorySections,
                            listState = listState,
                            onFeaturedSeeMoreClick = onFeaturedSeeMoreClick,
                            onNewReleasesSeeMoreClick = onNewReleasesSeeMoreClick,
                            onCategorySeeMoreClick = onCategorySeeMoreClick,
                            onAppClick = onAppClick
                        )
                    }

                    is HomeUiState.LoadingMore -> {
                        HomeFeedList(
                            featuredSource = uiState.currentApps,
                            newReleaseSource = newReleaseApps,
                            loadedCategorySections = loadedCategorySections,
                            listState = listState,
                            onFeaturedSeeMoreClick = onFeaturedSeeMoreClick,
                            onNewReleasesSeeMoreClick = onNewReleasesSeeMoreClick,
                            onCategorySeeMoreClick = onCategorySeeMoreClick,
                            onAppClick = onAppClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeFeedList(
    featuredSource: List<AppItem>,
    newReleaseSource: List<AppItem>,
    loadedCategorySections: List<Triple<AppCategory, List<AppItem>, AppShelf.Style>>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onFeaturedSeeMoreClick: () -> Unit,
    onNewReleasesSeeMoreClick: () -> Unit,
    onCategorySeeMoreClick: (AppCategory) -> Unit,
    onAppClick: (AppItem) -> Unit
) {
    val featuredApps = remember(featuredSource) {
        featuredSource
            .sortedByDescending { it.repo.stars }
            .take(minOf(5, featuredSource.size))
    }
    val newReleaseApps = remember(newReleaseSource) {
        AppShelf.trimToShelf(newReleaseSource, AppShelf.Style.TILES)
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "home_featured") {
            StoreFeaturedCarouselSection(
                title = stringResource(R.string.recommended_for_you),
                items = featuredApps,
                onSeeMoreClick = onFeaturedSeeMoreClick,
                onAppClick = onAppClick
            )
        }

        if (newReleaseApps.isNotEmpty()) {
            item(key = "home_new_releases") {
                StoreShelfSection(
                    title = stringResource(R.string.new_releases),
                    items = newReleaseApps,
                    style = AppShelf.Style.TILES,
                    onSeeMoreClick = onNewReleasesSeeMoreClick,
                    onAppClick = onAppClick
                )
            }
        }

        itemsIndexed(
            items = loadedCategorySections,
            key = { _, (category, _, _) -> "cat_${category.name}" }
        ) { _, (category, apps, style) ->
            val trimmed = remember(apps, style) { AppShelf.trimToShelf(apps, style) }
            StoreShelfSection(
                title = stringResource(category.titleRes),
                items = trimmed,
                style = style,
                onSeeMoreClick = { onCategorySeeMoreClick(category) },
                onAppClick = onAppClick
            )
        }
    }
}

@Composable
private fun HomeCategoryTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                fontSize = 13.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.surfaceContainerLow,
            labelColor = colors.onSurfaceVariant,
            selectedContainerColor = colors.primary,
            selectedLabelColor = colors.onPrimary
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colors.outlineVariant,
            selectedBorderColor = colors.primary
        )
    )
}
