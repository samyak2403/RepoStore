package com.samyak.repostore.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.samyak.repostore.R
import com.samyak.repostore.RepoStoreApp
import com.samyak.repostore.data.model.AppItem
import com.samyak.repostore.data.model.SearchFilters
import com.samyak.repostore.data.model.SortOption
import com.samyak.repostore.data.model.UpdatedWithin
import com.samyak.repostore.ui.cards.RankedAppRowCard
import com.samyak.repostore.ui.cards.applePressableCard
import com.samyak.repostore.ui.cards.rememberRepoStoreCardColors
import com.samyak.repostore.ui.viewmodel.SearchUiState
import com.samyak.repostore.ui.viewmodel.SearchViewModel
import com.samyak.repostore.ui.viewmodel.SearchViewModelFactory
import com.samyak.repostore.util.RateLimitDialog
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private enum class SearchPickerDialog { SORT, LANGUAGE, STARS, UPDATED }

@Composable
fun SearchRoute(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val viewModelStore = remember { ViewModelStore() }
    val viewModel = remember(viewModelStore, context) {
        val repository = (context.applicationContext as RepoStoreApp).repository
        ViewModelProvider(
            viewModelStore,
            SearchViewModelFactory(repository)
        )[SearchViewModel::class.java]
    }
    DisposableEffect(viewModelStore) {
        onDispose { viewModelStore.clear() }
    }

    val uiState by viewModel.uiState.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val filters by viewModel.filters.collectAsState()
    val showFilters by viewModel.showFilters.collectAsState()
    val totalResults by viewModel.totalResults.collectAsState()

    LaunchedEffect(uiState) {
        if (uiState is SearchUiState.Error) {
            RateLimitDialog.showIfNeeded(context, (uiState as SearchUiState.Error).message)
        }
    }

    SearchScreen(
        query = query,
        uiState = uiState,
        filters = filters,
        showFilters = showFilters,
        hasActiveFilters = filters != SearchFilters.DEFAULT,
        totalResults = totalResults,
        onBackClick = onBackClick,
        onQueryChange = { viewModel.search(it) },
        onClearClick = { viewModel.clearSearch() },
        onSearchSubmit = { viewModel.search(query) },
        onToggleFilters = { viewModel.toggleShowFilters() },
        onSortSelect = { viewModel.updateSortOption(it) },
        onLanguageSelect = { viewModel.updateLanguageFilter(it) },
        onMinStarsSelect = { viewModel.updateMinStars(it) },
        onUpdatedWithinSelect = { viewModel.updateUpdatedWithin(it) },
        onAndroidOnlyToggle = { viewModel.toggleAndroidOnly(it) },
        onHasApkToggle = { viewModel.toggleHasReleases(it) },
        onResetFilters = { viewModel.resetFilters() },
        onLoadMore = { viewModel.loadMore() },
        onAppClick = { appItem ->
            context.openDetailScreen(appItem.repo.owner.login, appItem.repo.name)
        },
        modifier = modifier
    )
}

@Composable
fun SearchScreen(
    query: String,
    uiState: SearchUiState,
    filters: SearchFilters,
    showFilters: Boolean,
    hasActiveFilters: Boolean,
    totalResults: Int,
    onBackClick: () -> Unit,
    onQueryChange: (String) -> Unit,
    onClearClick: () -> Unit,
    onSearchSubmit: () -> Unit,
    onToggleFilters: () -> Unit,
    onSortSelect: (SortOption) -> Unit,
    onLanguageSelect: (String?) -> Unit,
    onMinStarsSelect: (Int?) -> Unit,
    onUpdatedWithinSelect: (UpdatedWithin?) -> Unit,
    onAndroidOnlyToggle: (Boolean) -> Unit,
    onHasApkToggle: (Boolean) -> Unit,
    onResetFilters: () -> Unit,
    onLoadMore: () -> Unit,
    onAppClick: (AppItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    var activePicker by remember { mutableStateOf<SearchPickerDialog?>(null) }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible to info.totalItemsCount
        }
            .map { (lastVisible, total) -> total > 0 && lastVisible >= total - 5 }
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
            // Search Bar - Play Store Style
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceVariant
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .applePressableCard(onClick = onBackClick, scaleDown = 0.92f),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.back),
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search_apps_games),
                                color = colors.onSurfaceVariant,
                                fontSize = 15.5.sp
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = colors.onSurface,
                                fontSize = 15.5.sp
                            ),
                            cursorBrush = SolidColor(colors.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }

                    if (query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .applePressableCard(onClick = onClearClick, scaleDown = 0.92f),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.clear),
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .applePressableCard(onClick = onToggleFilters, scaleDown = 0.92f),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_filter),
                            contentDescription = stringResource(R.string.filter),
                            tint = if (showFilters || hasActiveFilters) colors.primary else colors.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Filter Chips Strip
            AnimatedVisibility(visible = showFilters) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp)
                ) {
                    item(key = "filter_sort") {
                        val isSelected = filters.sortBy != SortOption.BEST_MATCH
                        SearchChip(
                            label = if (isSelected) filters.sortBy.displayName else stringResource(R.string.sort_by),
                            selected = isSelected,
                            iconRes = R.drawable.ic_sort,
                            onClick = { activePicker = SearchPickerDialog.SORT }
                        )
                    }
                    item(key = "filter_language") {
                        val isSelected = filters.language != null
                        SearchChip(
                            label = filters.language ?: stringResource(R.string.language),
                            selected = isSelected,
                            iconRes = R.drawable.ic_code,
                            onClick = { activePicker = SearchPickerDialog.LANGUAGE }
                        )
                    }
                    item(key = "filter_stars") {
                        val stars = filters.minStars
                        val isSelected = stars != null && stars > 0
                        SearchChip(
                            label = if (isSelected) {
                                stringResource(R.string.min_stars_format, stars!!)
                            } else {
                                stringResource(R.string.stars)
                            },
                            selected = isSelected,
                            iconRes = R.drawable.ic_star,
                            onClick = { activePicker = SearchPickerDialog.STARS }
                        )
                    }
                    item(key = "filter_updated") {
                        val isSelected = filters.updatedWithin != null
                        SearchChip(
                            label = filters.updatedWithin?.displayName ?: stringResource(R.string.updated),
                            selected = isSelected,
                            iconRes = R.drawable.ic_update,
                            onClick = { activePicker = SearchPickerDialog.UPDATED }
                        )
                    }
                    item(key = "filter_android_only") {
                        SearchChip(
                            label = stringResource(R.string.android_only),
                            selected = filters.androidOnly,
                            iconRes = null,
                            onClick = { onAndroidOnlyToggle(!filters.androidOnly) }
                        )
                    }
                    item(key = "filter_has_apk") {
                        val checked = filters.hasReleases || filters.hasApk
                        SearchChip(
                            label = stringResource(R.string.has_apk),
                            selected = checked,
                            iconRes = null,
                            onClick = { onHasApkToggle(!checked) }
                        )
                    }
                    if (hasActiveFilters) {
                        item(key = "filter_reset") {
                            SearchChip(
                                label = stringResource(R.string.reset),
                                selected = false,
                                iconRes = R.drawable.ic_close,
                                onClick = onResetFilters
                            )
                        }
                    }
                }
            }

            if (totalResults > 0 && uiState is SearchUiState.Success) {
                Text(
                    text = stringResource(R.string.results_count, totalResults),
                    color = colors.onSurfaceVariant,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            when (uiState) {
                SearchUiState.Idle -> {
                    SearchEmptyState(message = stringResource(R.string.search_hint))
                }
                SearchUiState.Loading -> {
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
                SearchUiState.Empty -> {
                    SearchEmptyState(message = stringResource(R.string.no_results))
                }
                is SearchUiState.Error -> {
                    SearchEmptyState(message = uiState.message)
                }
                is SearchUiState.Success -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            items = uiState.apps,
                            key = { _, item -> item.repo.id }
                        ) { index, appItem ->
                            RankedAppRowCard(
                                item = appItem,
                                rank = index + 1,
                                onClick = { onAppClick(appItem) }
                            )
                        }
                    }
                }
            }
        }
    }

    when (activePicker) {
        SearchPickerDialog.SORT -> {
            val options = listOf(
                stringResource(R.string.best_match),
                stringResource(R.string.most_stars),
                stringResource(R.string.most_forks),
                stringResource(R.string.recently_updated_sort)
            )
            val values = listOf(SortOption.BEST_MATCH, SortOption.STARS, SortOption.FORKS, SortOption.UPDATED)
            SearchOptionPickerDialog(
                title = stringResource(R.string.sort_by),
                options = options,
                onSelect = { idx -> onSortSelect(values[idx]) },
                onDismiss = { activePicker = null }
            )
        }
        SearchPickerDialog.LANGUAGE -> {
            val languages = listOf(stringResource(R.string.any_language)) + SearchFilters.POPULAR_LANGUAGES
            SearchOptionPickerDialog(
                title = stringResource(R.string.language),
                options = languages,
                onSelect = { idx -> onLanguageSelect(if (idx == 0) null else languages[idx]) },
                onDismiss = { activePicker = null }
            )
        }
        SearchPickerDialog.STARS -> {
            val starOptions = SearchFilters.MIN_STAR_OPTIONS
            val labels = starOptions.map { stars ->
                if (stars == 0) stringResource(R.string.any_stars) else stringResource(R.string.min_stars_format, stars)
            }
            SearchOptionPickerDialog(
                title = stringResource(R.string.stars),
                options = labels,
                onSelect = { idx -> onMinStarsSelect(if (idx == 0) null else starOptions[idx]) },
                onDismiss = { activePicker = null }
            )
        }
        SearchPickerDialog.UPDATED -> {
            val timeOptions = UpdatedWithin.entries
            val labels = listOf(
                stringResource(R.string.any_time),
                stringResource(R.string.last_week),
                stringResource(R.string.last_month),
                stringResource(R.string.last_3_months),
                stringResource(R.string.last_year)
            )
            SearchOptionPickerDialog(
                title = stringResource(R.string.updated),
                options = labels,
                onSelect = { idx -> onUpdatedWithinSelect(if (idx == 0) null else timeOptions[idx]) },
                onDismiss = { activePicker = null }
            )
        }
        null -> Unit
    }
}

@Composable
private fun SearchChip(
    label: String,
    selected: Boolean,
    iconRes: Int?,
    onClick: () -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    FilterChip(
        selected = selected,
        onClick = onClick,
        leadingIcon = iconRes?.let { resId ->
            {
                Icon(
                    painter = painterResource(resId),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        },
        label = {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.surfaceContainerLow,
            labelColor = colors.onSurfaceVariant,
            iconColor = colors.onSurfaceVariant,
            selectedContainerColor = colors.primary,
            selectedLabelColor = colors.onPrimary,
            selectedLeadingIconColor = colors.onPrimary
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colors.outlineVariant,
            selectedBorderColor = colors.primary
        )
    )
}

@Composable
private fun SearchEmptyState(message: String) {
    val colors = rememberRepoStoreCardColors()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = stringResource(R.string.search),
            tint = colors.onSurfaceVariant,
            modifier = Modifier
                .size(96.dp)
                .alpha(0.5f)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = message,
            color = colors.onSurfaceVariant,
            fontSize = 15.5.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SearchOptionPickerDialog(
    title: String,
    options: List<String>,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = title,
                color = colors.onSurface,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, option ->
                    Text(
                        text = option,
                        color = colors.onSurface,
                        fontSize = 15.5.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelect(index)
                                onDismiss()
                            }
                            .padding(vertical = 12.dp, horizontal = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel), color = colors.primary)
            }
        }
    )
}
