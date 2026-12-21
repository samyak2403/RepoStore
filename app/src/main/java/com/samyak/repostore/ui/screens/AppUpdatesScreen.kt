package com.samyak.repostore.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
import com.samyak.repostore.ui.adapter.AppUpdateAdapter
import com.samyak.repostore.ui.cards.AppUpdateCard
import com.samyak.repostore.ui.cards.applePressableCard
import com.samyak.repostore.ui.cards.rememberRepoStoreCardColors
import com.samyak.repostore.ui.cards.showComposeScreenDialog
import com.samyak.repostore.ui.viewmodel.AppUpdate
import com.samyak.repostore.ui.viewmodel.AppUpdatesUiState
import com.samyak.repostore.ui.viewmodel.AppUpdatesViewModel
import com.samyak.repostore.ui.viewmodel.AppUpdatesViewModelFactory
import com.samyak.repostore.util.AppInstaller
import com.samyak.repostore.util.RateLimitDialog

fun Context.openAppUpdatesScreen() {
    showComposeScreenDialog { dismiss ->
        AppUpdatesRoute(onBackClick = dismiss)
    }
}

@Composable
fun AppUpdatesRoute(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as RepoStoreApp }
    val container = remember(app) { app.container }
    val appInstaller = remember(container) { container.appInstaller }

    val viewModelStore = remember { ViewModelStore() }
    val viewModel = remember(viewModelStore) {
        ViewModelProvider(
            viewModelStore,
            AppUpdatesViewModelFactory(
                repository = container.repository,
                installedAppMappingDao = container.installedAppMappingDao,
                favoriteAppDao = container.favoriteAppDao,
                cachedRepoDao = container.cachedRepoDao,
                appInstaller = appInstaller
            )
        )[AppUpdatesViewModel::class.java]
    }

    DisposableEffect(viewModelStore) {
        onDispose { viewModelStore.clear() }
    }

    val uiState by viewModel.uiState.collectAsState()
    val completedPackages = remember { mutableStateListOf<String>() }
    val itemStates = remember { mutableStateMapOf<String, AppUpdateAdapter.ItemState>() }

    val visibleUpdates = remember(uiState, completedPackages.size) {
        (uiState as? AppUpdatesUiState.Success)
            ?.updates
            ?.filterNot { it.packageName in completedPackages }
            .orEmpty()
    }

    // Sequential download queue — AppInstaller handles one download at a time.
    val queueState = remember { UpdateQueueState() }

    lateinit var processQueue: () -> Unit

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (canInstallPackagesForUpdates(context)) {
            processQueue()
        }
    }

    fun onDownloadFinished(appUpdate: AppUpdate, success: Boolean) {
        queueState.queuedPackages.remove(appUpdate.packageName)
        queueState.isProcessing = false
        if (success) {
            if (appUpdate.packageName !in completedPackages) {
                completedPackages.add(appUpdate.packageName)
            }
            itemStates.remove(appUpdate.packageName)
        } else {
            itemStates[appUpdate.packageName] = AppUpdateAdapter.ItemState.Idle
        }
        processQueue()
    }

    processQueue = {
        if (!queueState.isProcessing) {
            val next = queueState.queue.removeFirstOrNull()
            if (next != null) {
                if (!canInstallPackagesForUpdates(context)) {
                    Toast.makeText(context, R.string.install_permission_prompt, Toast.LENGTH_LONG).show()
                    try {
                        unknownSourcesLauncher.launch(
                            Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    } catch (_: Exception) {
                        try {
                            unknownSourcesLauncher.launch(
                                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                            )
                        } catch (_: Exception) {
                        }
                    }
                    queueState.queue.addFirst(next)
                } else {
                    queueState.isProcessing = true
                    itemStates[next.packageName] = AppUpdateAdapter.ItemState.Downloading(0)
                    Toast.makeText(
                        context,
                        context.getString(R.string.updating_app, next.appName),
                        Toast.LENGTH_SHORT
                    ).show()

                    appInstaller.download(
                        url = next.asset.downloadUrl,
                        fileName = next.asset.name,
                        title = next.appName,
                        repoName = next.repo,
                        ownerName = next.owner,
                        expectedSha256 = next.asset.sha256
                    ) { state ->
                        when (state) {
                            is AppInstaller.InstallState.Idle -> Unit
                            is AppInstaller.InstallState.Downloading -> {
                                itemStates[next.packageName] =
                                    AppUpdateAdapter.ItemState.Downloading(state.progress)
                            }
                            is AppInstaller.InstallState.Installing -> {
                                itemStates[next.packageName] = AppUpdateAdapter.ItemState.Installing
                            }
                            is AppInstaller.InstallState.Success -> {
                                onDownloadFinished(next, success = true)
                            }
                            is AppInstaller.InstallState.Error -> {
                                Toast.makeText(context, state.message, Toast.LENGTH_SHORT).show()
                                onDownloadFinished(next, success = false)
                            }
                        }
                    }
                }
            }
        }
    }

    fun enqueueUpdate(appUpdate: AppUpdate) {
        if (queueState.queuedPackages.add(appUpdate.packageName)) {
            queueState.queue.addLast(appUpdate)
            processQueue()
        }
    }

    LaunchedEffect(uiState) {
        when (val state = uiState) {
            is AppUpdatesUiState.Loading -> {
                completedPackages.clear()
            }
            is AppUpdatesUiState.Error -> {
                RateLimitDialog.showIfNeeded(context, state.message)
                Toast.makeText(context, state.message, Toast.LENGTH_SHORT).show()
            }
            is AppUpdatesUiState.Success,
            is AppUpdatesUiState.Empty -> Unit
        }
    }

    AppUpdatesScreen(
        uiState = uiState,
        updates = visibleUpdates,
        itemStates = itemStates,
        onBackClick = onBackClick,
        onRefresh = { viewModel.refresh() },
        onUpdateAll = { visibleUpdates.toList().forEach(::enqueueUpdate) },
        onUpdateClick = ::enqueueUpdate,
        onItemClick = { appUpdate ->
            context.openDetailScreen(appUpdate.owner, appUpdate.repo)
        },
        modifier = modifier
    )
}

private class UpdateQueueState {
    val queue = ArrayDeque<AppUpdate>()
    val queuedPackages = mutableSetOf<String>()
    var isProcessing = false
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppUpdatesScreen(
    uiState: AppUpdatesUiState,
    updates: List<AppUpdate>,
    itemStates: Map<String, AppUpdateAdapter.ItemState>,
    onBackClick: () -> Unit,
    onRefresh: () -> Unit,
    onUpdateAll: () -> Unit,
    onUpdateClick: (AppUpdate) -> Unit,
    onItemClick: (AppUpdate) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()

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
                    text = stringResource(R.string.app_updates),
                    color = colors.onSurface,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    lineHeight = 24.sp
                )
            }

            PullToRefreshBox(
                isRefreshing = false,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                when {
                    uiState is AppUpdatesUiState.Loading -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                color = colors.primary,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.checking_for_updates),
                                color = colors.onSurfaceVariant,
                                fontSize = 15.sp
                            )
                        }
                    }

                    uiState is AppUpdatesUiState.Error -> {
                        UpdatesEmptyOrErrorState(
                            title = stringResource(R.string.updates_check_failed),
                            subtitle = uiState.message,
                            buttonLabel = stringResource(R.string.retry),
                            onButtonClick = onRefresh
                        )
                    }

                    uiState is AppUpdatesUiState.Empty || updates.isEmpty() -> {
                        UpdatesEmptyOrErrorState(
                            title = stringResource(R.string.no_updates_available),
                            subtitle = stringResource(R.string.no_updates_available_hint),
                            buttonLabel = stringResource(R.string.check_for_updates),
                            onButtonClick = onRefresh
                        )
                    }

                    else -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.available_updates, updates.size),
                                    color = colors.onSurface,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.25).sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                Spacer(modifier = Modifier.width(12.dp))

                                Button(
                                    onClick = onUpdateAll,
                                    enabled = updates.isNotEmpty(),
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primary,
                                        contentColor = colors.onPrimary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.update_all),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 16.dp)
                            ) {
                                items(
                                    items = updates,
                                    key = { it.packageName }
                                ) { update ->
                                    AppUpdateCard(
                                        item = update,
                                        state = itemStates[update.packageName]
                                            ?: AppUpdateAdapter.ItemState.Idle,
                                        onItemClick = { onItemClick(update) },
                                        onUpdateClick = { onUpdateClick(update) }
                                    )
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
private fun UpdatesEmptyOrErrorState(
    title: String,
    subtitle: String,
    buttonLabel: String,
    onButtonClick: () -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_update),
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier
                .size(80.dp)
                .graphicsLayer { alpha = 0.5f }
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = title,
            color = colors.onSurfaceVariant,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = subtitle,
            color = colors.onSurfaceVariant,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        OutlinedButton(
            onClick = onButtonClick,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, colors.outlineVariant),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = colors.primary
            ),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
        ) {
            Text(
                text = buttonLabel,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private fun canInstallPackagesForUpdates(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.packageManager.canRequestPackageInstalls()
    } else {
        true
    }
}
