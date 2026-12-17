package com.samyak.repostore.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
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
import com.samyak.repostore.data.model.AppCategory
import com.samyak.repostore.data.model.AppItem
import com.samyak.repostore.ui.adapter.AppShelf
import com.samyak.repostore.ui.cards.AppTileCard
import com.samyak.repostore.ui.cards.FeaturedAppCard
import com.samyak.repostore.ui.cards.PlayStoreAppCard
import com.samyak.repostore.ui.cards.applePressableCard
import com.samyak.repostore.ui.cards.rememberReducedMotion
import com.samyak.repostore.ui.cards.rememberRepoStoreCardColors
import com.samyak.repostore.ui.viewmodel.GameUiState
import com.samyak.repostore.ui.viewmodel.GameViewModel
import com.samyak.repostore.ui.viewmodel.GameViewModelFactory
import com.samyak.repostore.ui.viewmodel.ListType
import com.samyak.repostore.util.RateLimitDialog
import kotlin.math.abs

@Composable
fun GameRoute(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val viewModelStore = remember { ViewModelStore() }
    val viewModel = remember(viewModelStore, context) {
        val repository = (context.applicationContext as RepoStoreApp).repository
        ViewModelProvider(
            viewModelStore,
            GameViewModelFactory(repository)
        )[GameViewModel::class.java]
    }
    DisposableEffect(viewModelStore) {
        onDispose { viewModelStore.clear() }
    }

    val uiState by viewModel.uiState.collectAsState()
    var isRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(uiState) {
        when (val state = uiState) {
            is GameUiState.Error -> {
                isRefreshing = false
                RateLimitDialog.showIfNeeded(context, state.message)
            }
            GameUiState.Loading -> Unit
            is GameUiState.Success,
            GameUiState.Empty,
            is GameUiState.LoadingMore -> {
                isRefreshing = false
            }
        }
    }

    GameScreen(
        uiState = uiState,
        isRefreshing = isRefreshing,
        onRefresh = {
            isRefreshing = true
            viewModel.refresh()
        },
        onRetry = { viewModel.retry() },
        onAppClick = { appItem ->
            context.openDetailScreen(appItem.repo.owner.login, appItem.repo.name)
        },
        onFeaturedSeeMoreClick = {
            context.openAppListScreen(
                ListType.FEATURED,
                context.getString(R.string.featured_games),
                AppCategory.GAMES.name
            )
        },
        onPopularSeeMoreClick = {
            context.openAppListScreen(
                ListType.TRENDING,
                context.getString(R.string.popular_games),
                AppCategory.GAMES.name
            )
        },
        onNewSeeMoreClick = {
            context.openAppListScreen(
                ListType.UPDATED,
                context.getString(R.string.new_games),
                AppCategory.GAMES.name
            )
        },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(
    uiState: GameUiState,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onAppClick: (AppItem) -> Unit,
    onFeaturedSeeMoreClick: () -> Unit,
    onPopularSeeMoreClick: () -> Unit,
    onNewSeeMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()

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
                    text = stringResource(R.string.games),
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
                    GameUiState.Loading -> {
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

                    GameUiState.Empty -> {
                        StoreRetryState(
                            message = stringResource(R.string.no_games_found),
                            onRetry = onRetry
                        )
                    }

                    is GameUiState.Error -> {
                        StoreRetryState(
                            message = uiState.message,
                            onRetry = onRetry
                        )
                    }

                    is GameUiState.Success -> {
                        GameSectionsContent(
                            games = uiState.games,
                            onAppClick = onAppClick,
                            onFeaturedSeeMoreClick = onFeaturedSeeMoreClick,
                            onPopularSeeMoreClick = onPopularSeeMoreClick,
                            onNewSeeMoreClick = onNewSeeMoreClick
                        )
                    }

                    is GameUiState.LoadingMore -> {
                        GameSectionsContent(
                            games = uiState.currentGames,
                            onAppClick = onAppClick,
                            onFeaturedSeeMoreClick = onFeaturedSeeMoreClick,
                            onPopularSeeMoreClick = onPopularSeeMoreClick,
                            onNewSeeMoreClick = onNewSeeMoreClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GameSectionsContent(
    games: List<AppItem>,
    onAppClick: (AppItem) -> Unit,
    onFeaturedSeeMoreClick: () -> Unit,
    onPopularSeeMoreClick: () -> Unit,
    onNewSeeMoreClick: () -> Unit
) {
    if (games.isEmpty()) return

    val sections = remember(games) {
        val sortedByStars = games.sortedByDescending { it.repo.stars }
        val featured = sortedByStars.take(minOf(5, games.size))
        val popularSource = (if (games.size > 5) sortedByStars.drop(3) else sortedByStars)
            .ifEmpty { sortedByStars }
        val popular = AppShelf.trimToShelf(popularSource, AppShelf.Style.TILES)
        val newSource = games.sortedByDescending { it.repo.updatedAt }.ifEmpty { sortedByStars }
        val newGames = AppShelf.trimToShelf(newSource, AppShelf.Style.ROWS)
        Triple(featured, popular, newGames)
    }
    val (featuredGames, popularGames, newGames) = sections

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp, bottom = 24.dp)
    ) {
        StoreFeaturedCarouselSection(
            title = stringResource(R.string.featured_games),
            items = featuredGames,
            onSeeMoreClick = onFeaturedSeeMoreClick,
            onAppClick = onAppClick
        )

        Spacer(modifier = Modifier.height(16.dp))

        StoreShelfSection(
            title = stringResource(R.string.popular_games),
            items = popularGames,
            style = AppShelf.Style.TILES,
            onSeeMoreClick = onPopularSeeMoreClick,
            onAppClick = onAppClick
        )

        Spacer(modifier = Modifier.height(16.dp))

        StoreShelfSection(
            title = stringResource(R.string.new_games),
            items = newGames,
            style = AppShelf.Style.ROWS,
            onSeeMoreClick = onNewSeeMoreClick,
            onAppClick = onAppClick
        )
    }
}

@Composable
internal fun StoreFeaturedCarouselSection(
    title: String,
    items: List<AppItem>,
    onSeeMoreClick: () -> Unit,
    onAppClick: (AppItem) -> Unit
) {
    if (items.isEmpty()) return
    val colors = rememberRepoStoreCardColors()
    val pagerState = rememberPagerState(pageCount = { items.size })

    Column(modifier = Modifier.fillMaxWidth()) {
        StoreSectionHeader(title = title, onSeeMoreClick = onSeeMoreClick)

        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(184.dp)
        ) { page ->
            val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
            val scaleY = (1f - abs(offset) * 0.1f).coerceIn(0.88f, 1f)
            FeaturedAppCard(
                item = items[page],
                position = page,
                onClick = { onAppClick(items[page]) },
                modifier = Modifier.graphicsLayer { this.scaleY = scaleY }
            )
        }

        if (items.size > 1) {
            Spacer(modifier = Modifier.height(12.dp))
            StorePagerDots(
                count = items.size,
                currentPage = pagerState.currentPage,
                activeColor = colors.primary,
                inactiveColor = colors.outlineVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
internal fun StoreShelfSection(
    title: String,
    items: List<AppItem>,
    style: AppShelf.Style,
    onSeeMoreClick: () -> Unit,
    onAppClick: (AppItem) -> Unit
) {
    if (items.isEmpty()) return
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val columnWidth = remember(screenWidthDp) {
        val columns = if (screenWidthDp >= 600) 2 else 1
        val usable = (screenWidthDp - 8).coerceAtLeast(160)
        ((usable / columns) - 40).coerceAtLeast(220).dp
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        StoreSectionHeader(title = title, onSeeMoreClick = onSeeMoreClick)

        when (style) {
            AppShelf.Style.TILES -> {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(
                        items = items,
                        key = { "tile_${it.repo.id}" }
                    ) { item ->
                        AppTileCard(item = item, onClick = { onAppClick(item) })
                    }
                }
            }
            AppShelf.Style.ROWS -> {
                val columns = remember(items) { items.chunked(AppShelf.ROW_COUNT) }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(
                        items = columns,
                        key = { column -> "col_${column.firstOrNull()?.repo?.id ?: 0L}" }
                    ) { columnItems ->
                        Column(modifier = Modifier.width(columnWidth)) {
                            columnItems.forEach { item ->
                                PlayStoreAppCard(item = item, onClick = { onAppClick(item) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StoreSectionHeader(
    title: String,
    onSeeMoreClick: () -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = colors.onSurface,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.25).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .applePressableCard(onClick = onSeeMoreClick, scaleDown = 0.92f),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_forward),
                contentDescription = stringResource(R.string.see_more),
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun StorePagerDots(
    count: Int,
    currentPage: Int,
    activeColor: androidx.compose.ui.graphics.Color,
    inactiveColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { index ->
            val selected = index == currentPage
            val width by animateDpAsState(
                targetValue = if (selected) 18.dp else 7.dp,
                animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.85f),
                label = "gamePagerDot"
            )
            Box(
                modifier = Modifier
                    .width(width)
                    .height(7.dp)
                    .clip(CircleShape)
                    .background(if (selected) activeColor else inactiveColor)
            )
        }
    }
}

@Composable
internal fun StoreRetryState(
    message: String,
    onRetry: () -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onRetry
            )
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$message\n\n${stringResource(R.string.tap_to_retry)}",
            color = colors.onSurfaceVariant,
            fontSize = 15.5.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center
        )
    }
}
