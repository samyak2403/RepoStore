package com.samyak.repostore.ui.screens

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.samyak.repostore.R
import com.samyak.repostore.RepoStoreApp
import com.samyak.repostore.data.model.FavoriteApp
import com.samyak.repostore.ui.cards.RankedAppRowCard
import com.samyak.repostore.ui.cards.applePressableCard
import com.samyak.repostore.ui.cards.rememberReducedMotion
import com.samyak.repostore.ui.cards.rememberRepoStoreCardColors
import com.samyak.repostore.ui.viewmodel.FavoriteUiState
import com.samyak.repostore.ui.viewmodel.FavoriteViewModel
import com.samyak.repostore.ui.viewmodel.FavoriteViewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun FavoriteRoute(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val viewModelStore = remember { ViewModelStore() }
    val viewModel = remember(viewModelStore, context) {
        val app = context.applicationContext as RepoStoreApp
        ViewModelProvider(
            viewModelStore,
            FavoriteViewModelFactory(
                favoriteAppDao = app.favoriteAppDao,
                installedAppMappingDao = app.installedAppMappingDao,
                packageManager = context.packageManager,
                cachedRepoDao = app.container.cachedRepoDao,
                repository = app.container.repository
            )
        )[FavoriteViewModel::class.java]
    }
    DisposableEffect(viewModelStore) {
        onDispose { viewModelStore.clear() }
    }

    val uiState by viewModel.uiState.collectAsState()
    val filterMode by viewModel.filterMode.collectAsState()

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = exportFavorites(context, viewModel, uri)
                Toast.makeText(
                    context,
                    if (ok) R.string.export_successful else R.string.export_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = importFavorites(context, viewModel, uri)
                Toast.makeText(
                    context,
                    if (ok) R.string.import_successful else R.string.import_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    FavoriteScreen(
        uiState = uiState,
        filterMode = filterMode,
        onBackClick = onBackClick,
        onExportClick = { exportLauncher.launch("favorites.json") },
        onImportClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
        onFilterSelect = { viewModel.setFilterMode(it) },
        onAppClick = { app -> context.openDetailScreen(app.ownerLogin, app.name) },
        modifier = modifier
    )
}

@Composable
fun FavoriteScreen(
    uiState: FavoriteUiState,
    filterMode: FavoriteViewModel.FilterMode,
    onBackClick: () -> Unit,
    onExportClick: () -> Unit,
    onImportClick: () -> Unit,
    onFilterSelect: (FavoriteViewModel.FilterMode) -> Unit,
    onAppClick: (FavoriteApp) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val reducedMotion = rememberReducedMotion()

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
                    text = stringResource(R.string.favorite_apps),
                    color = colors.onSurface,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    lineHeight = 24.sp,
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .applePressableCard(onClick = onExportClick, scaleDown = 0.92f),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_export_svgrepo),
                        contentDescription = stringResource(R.string.export_to_json),
                        tint = colors.onSurface,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .applePressableCard(onClick = onImportClick, scaleDown = 0.92f),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_import_svgrepo),
                        contentDescription = stringResource(R.string.import_from_json),
                        tint = colors.onSurface,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FavoriteFilterChip(
                    label = stringResource(R.string.all_installed),
                    selected = filterMode == FavoriteViewModel.FilterMode.ALL_INSTALLED,
                    onClick = { onFilterSelect(FavoriteViewModel.FilterMode.ALL_INSTALLED) }
                )
                FavoriteFilterChip(
                    label = stringResource(R.string.favorite_apps),
                    selected = filterMode == FavoriteViewModel.FilterMode.FAVORITES,
                    onClick = { onFilterSelect(FavoriteViewModel.FilterMode.FAVORITES) }
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = uiState,
                    contentKey = { it::class },
                    transitionSpec = {
                        val duration = if (reducedMotion) 120 else 200
                        fadeIn(animationSpec = tween(duration)) togetherWith
                            fadeOut(animationSpec = tween(duration))
                    },
                    label = "favoriteUiState",
                    modifier = Modifier.fillMaxSize()
                ) { state ->
                    when (state) {
                        FavoriteUiState.Loading -> {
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

                        FavoriteUiState.Empty -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(32.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_favorite_border),
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .alpha(0.5f)
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.no_favorite_apps),
                                    color = colors.onSurfaceVariant,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.no_favorite_apps_hint),
                                    color = colors.onSurfaceVariant,
                                    fontSize = 13.5.sp,
                                    lineHeight = 19.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        is FavoriteUiState.Success -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)
                            ) {
                                itemsIndexed(
                                    items = state.apps,
                                    key = { _, item -> "${item.ownerLogin}/${item.name}".lowercase() }
                                ) { index, favoriteApp ->
                                    RankedAppRowCard(
                                        item = favoriteApp,
                                        rank = index + 1,
                                        onClick = { onAppClick(favoriteApp) }
                                    )
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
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
private fun FavoriteFilterChip(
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

private suspend fun exportFavorites(
    context: Context,
    viewModel: FavoriteViewModel,
    uri: Uri
): Boolean {
    return try {
        val favorites = viewModel.getFavoritesForExport()
        val json = Gson().toJson(favorites)
        withContext(Dispatchers.IO) {
            val stream = context.contentResolver.openOutputStream(uri) ?: return@withContext false
            stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            true
        }
    } catch (_: Exception) {
        false
    }
}

private suspend fun importFavorites(
    context: Context,
    viewModel: FavoriteViewModel,
    uri: Uri
): Boolean {
    return try {
        val json = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader().use { it.readText() }
            }
        }
        if (json.isNullOrBlank()) return false
        val type = object : TypeToken<List<FavoriteApp>>() {}.type
        val parsed: List<FavoriteApp>? = Gson().fromJson(json, type)
        val valid = parsed
            ?.filter { it.ownerLogin.isNotBlank() && it.name.isNotBlank() }
            .orEmpty()
        if (parsed != null && (valid.isNotEmpty() || parsed.isEmpty())) {
            viewModel.importFavorites(valid)
            true
        } else {
            false
        }
    } catch (_: Exception) {
        false
    }
}
