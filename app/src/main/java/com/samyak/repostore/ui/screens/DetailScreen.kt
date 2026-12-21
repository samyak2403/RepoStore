package com.samyak.repostore.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.widget.TextView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.samyak.gitcore.util.DownloadCounter
import com.samyak.gitcore.util.IconResolver
import com.samyak.repostore.R
import com.samyak.repostore.RepoStoreApp
import com.samyak.repostore.data.model.AppItem
import com.samyak.repostore.data.model.FavoriteApp
import com.samyak.repostore.data.model.GitHubRelease
import com.samyak.repostore.data.model.GitHubRepo
import com.samyak.repostore.data.model.ReleaseAsset
import com.samyak.repostore.ui.cards.AppTileCard
import com.samyak.repostore.ui.cards.GlideAppIcon
import com.samyak.repostore.ui.cards.ReleaseVariantCard
import com.samyak.repostore.ui.cards.ScreenshotCard
import com.samyak.repostore.ui.cards.applePressableCard
import com.samyak.repostore.ui.cards.formatCompactCount
import com.samyak.repostore.ui.cards.rememberReducedMotion
import com.samyak.repostore.ui.cards.rememberRepoStoreCardColors
import com.samyak.repostore.ui.cards.showComposeScreenDialog
import com.samyak.repostore.ui.viewmodel.DetailUiState
import com.samyak.repostore.ui.viewmodel.DetailViewModel
import com.samyak.repostore.ui.viewmodel.DetailViewModelFactory
import com.samyak.repostore.util.ApkArchitectureHelper
import com.samyak.repostore.util.ApkSelectionResult
import com.samyak.repostore.util.AppInstaller
import com.samyak.repostore.util.RateLimitDialog
import com.samyak.repostore.util.SecurityStatus
import com.samyak.repostore.util.VersionComparator
import com.samyak.repostore.util.openExternalUrl
import io.noties.markwon.Markwon
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.html.HtmlPlugin
import io.noties.markwon.image.glide.GlideImagesPlugin
import io.noties.markwon.linkify.LinkifyPlugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private const val ABOUT_COLLAPSED_LINES = 4
private const val RELEASE_NOTES_COLLAPSED_LINES = 6
private const val README_COLLAPSED_LINES = 8

fun Context.openDetailScreen(owner: String, repoName: String) {
    if (owner.isBlank() || repoName.isBlank()) return
    showComposeScreenDialog { dismiss ->
        DetailRoute(
            owner = owner,
            repoName = repoName,
            onBackClick = dismiss
        )
    }
}

private sealed interface DetailActionMode {
    data object Install : DetailActionMode
    data object Update : DetailActionMode
    data object Open : DetailActionMode
    data object ViewRelease : DetailActionMode
    data object ViewOnGitHub : DetailActionMode
    data class Downloading(val progress: Int, val downloaded: String, val total: String) : DetailActionMode
    data object Installing : DetailActionMode
}

@Composable
fun DetailRoute(
    owner: String,
    repoName: String,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val app = remember(context) { context.applicationContext as RepoStoreApp }
    val container = remember(app) { app.container }
    val appInstaller = remember(container) { container.appInstaller }
    val favoriteAppDao = remember(container) { container.favoriteAppDao }
    val securityChecker = remember(container) { container.securityChecker }

    val viewModelStore = remember(owner, repoName) { ViewModelStore() }
    val viewModel = remember(viewModelStore, owner, repoName) {
        ViewModelProvider(
            viewModelStore,
            DetailViewModelFactory(app.repository)
        )[DetailViewModel::class.java]
    }

    DisposableEffect(viewModelStore) {
        onDispose {
            appInstaller.cancel()
            viewModelStore.clear()
        }
    }

    val markwon = remember(context) {
        Markwon.builder(context)
            .usePlugin(GlideImagesPlugin.create(context))
            .usePlugin(LinkifyPlugin.create())
            .usePlugin(TablePlugin.create(context))
            .usePlugin(StrikethroughPlugin.create())
            .usePlugin(HtmlPlugin.create())
            .build()
    }

    LaunchedEffect(owner, repoName) {
        viewModel.loadAppDetails(owner, repoName, forceRefresh = false)
    }

    val uiState by viewModel.uiState.collectAsState()
    val readme by viewModel.readme.collectAsState()
    val screenshots by viewModel.screenshots.collectAsState()
    val realAppName by viewModel.realAppName.collectAsState()
    val similarApps by viewModel.similarApps.collectAsState()

    var installCheckTick by remember { mutableIntStateOf(0) }
    var selectedAsset by remember { mutableStateOf<ReleaseAsset?>(null) }
    var allApkAssets by remember { mutableStateOf<List<ReleaseAsset>>(emptyList()) }
    var installedPackageName by remember { mutableStateOf<String?>(null) }
    var installedVersion by remember { mutableStateOf<String?>(null) }
    var isInstalled by remember { mutableStateOf(false) }
    var hasUpdate by remember { mutableStateOf(false) }
    var installProgressState by remember { mutableStateOf<AppInstaller.InstallState?>(null) }
    var pendingInstallAsset by remember { mutableStateOf<ReleaseAsset?>(null) }
    var totalDownloadsFormatted by remember { mutableStateOf<String?>(null) }
    var securityStatus by remember { mutableStateOf<SecurityStatus?>(null) }
    var showVariantPicker by remember { mutableStateOf(false) }
    var mismatchPackageDialog by remember { mutableStateOf<String?>(null) }
    var showSignatureMismatchDialog by remember { mutableStateOf(false) }
    var similarRequestedForRepoId by remember { mutableStateOf<Long?>(null) }

    // Package install/uninstall broadcast + resume refresh
    DisposableEffect(context, lifecycleOwner) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                installCheckTick++
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                installCheckTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
        }
    }

    fun startDownload(asset: ReleaseAsset) {
        if (!canInstallPackages(context)) {
            return
        }
        installProgressState = AppInstaller.InstallState.Downloading(0, "0 MB", "0 MB")
        appInstaller.download(
            url = asset.downloadUrl,
            fileName = asset.name,
            title = repoName,
            repoName = repoName,
            ownerName = owner,
            expectedSha256 = asset.sha256
        ) { state ->
            when (state) {
                is AppInstaller.InstallState.Idle -> {
                    installProgressState = null
                }
                is AppInstaller.InstallState.Downloading -> {
                    installProgressState = state
                }
                is AppInstaller.InstallState.Installing -> {
                    installProgressState = state
                }
                is AppInstaller.InstallState.Success -> {
                    installProgressState = null
                    Toast.makeText(context, R.string.download_complete, Toast.LENGTH_SHORT).show()
                    installCheckTick++
                }
                is AppInstaller.InstallState.Error -> {
                    installProgressState = null
                    if (state.message.contains("INSTALL_FAILED_UPDATE_INCOMPATIBLE", ignoreCase = true) ||
                        state.message.contains("signature", ignoreCase = true) ||
                        state.message.contains("incompatible", ignoreCase = true)
                    ) {
                        showSignatureMismatchDialog = true
                    } else {
                        Toast.makeText(context, state.message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val asset = pendingInstallAsset
        pendingInstallAsset = null
        if (asset != null && canInstallPackages(context)) {
            startDownload(asset)
        } else if (asset != null) {
            Toast.makeText(context, R.string.install_permission_required, Toast.LENGTH_LONG).show()
        }
    }

    fun launchDownloadOrPermission(asset: ReleaseAsset) {
        if (!canInstallPackages(context)) {
            pendingInstallAsset = asset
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
                    unknownSourcesLauncher.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES))
                } catch (_: Exception) {
                    pendingInstallAsset = null
                    Toast.makeText(context, R.string.install_permission_required, Toast.LENGTH_LONG).show()
                }
            }
        } else {
            startDownload(asset)
        }
    }

    // Handle error rate-limit dialog and success side effects
    LaunchedEffect(uiState) {
        when (val state = uiState) {
            is DetailUiState.Error -> RateLimitDialog.showIfNeeded(context, state.message)
            is DetailUiState.Success -> {
                if (similarRequestedForRepoId != state.repo.id) {
                    similarRequestedForRepoId = state.repo.id
                    viewModel.loadSimilarApps(state.repo)
                }
            }
            is DetailUiState.Loading -> Unit
        }
    }

    val successState = uiState as? DetailUiState.Success
    val currentRepo = successState?.repo
    val currentRelease = successState?.release

    // Select best APK when release changes
    LaunchedEffect(currentRelease?.tagName, currentRelease?.assets) {
        val release = currentRelease
        if (release == null) {
            allApkAssets = emptyList()
            selectedAsset = null
        } else {
            val apks = release.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
            allApkAssets = apks
            if (apks.isEmpty()) {
                selectedAsset = null
            } else {
                val selection = ApkArchitectureHelper.selectBestApk(release.assets)
                val autoSelected = when (selection) {
                    is ApkSelectionResult.Single -> selection.asset
                    is ApkSelectionResult.ExactMatch -> selection.asset
                    is ApkSelectionResult.Universal -> selection.asset
                    is ApkSelectionResult.Fallback -> selection.asset
                    is ApkSelectionResult.NoApkFound -> null
                }
                if (selectedAsset == null || apks.none { it.id == selectedAsset?.id }) {
                    selectedAsset = autoSelected
                }
            }
        }
    }

    // Load total downloads across all releases
    LaunchedEffect(currentRepo?.id, currentRelease?.tagName) {
        val repo = currentRepo ?: return@LaunchedEffect
        totalDownloadsFormatted = DownloadCounter.totalFormatted(
            currentRelease?.assets?.map { it.downloadCount } ?: emptyList()
        )
        val result = app.repository.getTotalDownloads(repo.owner.login, repo.name)
        result.getOrNull()?.let { total ->
            totalDownloadsFormatted = DownloadCounter.format(total)
        }
    }

    // Security check for currently selected APK
    LaunchedEffect(selectedAsset?.id) {
        val asset = selectedAsset
        if (asset == null) {
            securityStatus = null
            return@LaunchedEffect
        }
        securityStatus = SecurityStatus.Checking
        securityStatus = securityChecker.check(asset)
    }

    // Installed state detection
    LaunchedEffect(currentRepo?.id, currentRelease?.tagName, selectedAsset?.id, installCheckTick) {
        val repo = currentRepo ?: return@LaunchedEffect
        if (selectedAsset == null) {
            installedPackageName = null
            installedVersion = null
            isInstalled = false
            hasUpdate = false
            return@LaunchedEffect
        }
        val detectedPkg = withContext(Dispatchers.IO) {
            appInstaller.findPackage(
                repo.name,
                repo.owner.login,
                currentRelease?.tagName,
                defaultBranch = repo.defaultBranch,
                language = repo.language
            )
        }
        installedPackageName = detectedPkg
        val installed = detectedPkg?.let { appInstaller.isInstalled(it) } ?: false
        isInstalled = installed
        if (installed && detectedPkg != null) {
            val instVer = appInstaller.getInstalledVersion(detectedPkg)
            installedVersion = instVer
            val tag = currentRelease?.tagName
            hasUpdate = instVer != null && tag != null && VersionComparator.isNewerVersion(instVer, tag)
        } else {
            installedVersion = null
            hasUpdate = false
        }
    }

    val isFavorite by if (currentRepo != null) {
        favoriteAppDao.isFavorite(currentRepo.id).collectAsState(initial = false)
    } else {
        remember { mutableStateOf(false) }
    }

    val actionMode = remember(installProgressState, currentRelease, allApkAssets, isInstalled, hasUpdate) {
        when (val prog = installProgressState) {
            is AppInstaller.InstallState.Downloading ->
                DetailActionMode.Downloading(prog.progress, prog.downloaded, prog.total)
            is AppInstaller.InstallState.Installing -> DetailActionMode.Installing
            else -> when {
                currentRelease == null -> DetailActionMode.ViewOnGitHub
                allApkAssets.isEmpty() -> DetailActionMode.ViewRelease
                isInstalled && hasUpdate -> DetailActionMode.Update
                isInstalled -> DetailActionMode.Open
                else -> DetailActionMode.Install
            }
        }
    }

    val showSplitDropdown = remember(currentRelease, actionMode) {
        currentRelease != null && actionMode !is DetailActionMode.Open
    }

    val showUninstall = isInstalled && installedPackageName != null && allApkAssets.isNotEmpty()

    DetailScreen(
        uiState = uiState,
        realAppName = realAppName,
        isFavorite = isFavorite,
        totalDownloadsText = totalDownloadsFormatted ?: "0",
        securityStatus = securityStatus,
        selectedAsset = selectedAsset,
        installedVersion = installedVersion,
        actionMode = actionMode,
        showSplitDropdown = showSplitDropdown,
        showUninstallButton = showUninstall,
        screenshots = screenshots,
        readme = readme,
        similarApps = similarApps,
        markwon = markwon,
        onBackClick = onBackClick,
        onRetryClick = { viewModel.retry(owner, repoName) },
        onDeveloperClick = { repo ->
            context.openDeveloperScreen(repo.owner.login, repo.owner.avatarUrl)
        },
        onIconClick = { repo, iconUrls ->
            context.openIconViewerScreen(iconUrls, repo.owner.avatarUrl, repo.name)
        },
        onFavoriteClick = { repo ->
            scope.launch {
                val currentlyFav = favoriteAppDao.isFavoriteSync(repo.id)
                if (currentlyFav) {
                    favoriteAppDao.removeFavorite(repo.id)
                    Toast.makeText(context, R.string.removed_from_favorites, Toast.LENGTH_SHORT).show()
                } else {
                    favoriteAppDao.addFavorite(FavoriteApp.fromRepo(repo))
                    Toast.makeText(context, R.string.added_to_favorites, Toast.LENGTH_SHORT).show()
                }
            }
        },
        onSecurityClick = { status ->
            val message = securityDetailMessage(context, status, selectedAsset?.apkSecurity)
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        },
        onPrimaryActionClick = { repo, release ->
            when (actionMode) {
                is DetailActionMode.Install,
                is DetailActionMode.Update -> {
                    selectedAsset?.let { launchDownloadOrPermission(it) }
                        ?: context.openExternalUrl(repo.htmlUrl)
                }
                is DetailActionMode.Open -> {
                    val pkg = installedPackageName
                    if (pkg == null || !appInstaller.launch(pkg)) {
                        Toast.makeText(context, R.string.cannot_open_app, Toast.LENGTH_SHORT).show()
                    }
                }
                is DetailActionMode.ViewRelease -> {
                    context.openExternalUrl(release?.htmlUrl ?: repo.htmlUrl)
                }
                is DetailActionMode.ViewOnGitHub -> {
                    context.openExternalUrl(repo.htmlUrl)
                }
                is DetailActionMode.Downloading,
                is DetailActionMode.Installing -> Unit
            }
        },
        onPrimaryActionLongClick = if (actionMode is DetailActionMode.Open && installedPackageName != null) {
            { mismatchPackageDialog = installedPackageName }
        } else {
            null
        },
        onVariantDropdownClick = { showVariantPicker = true },
        onUninstallClick = {
            installedPackageName?.let { appInstaller.uninstall(it) }
        },
        onGithubClick = { repo -> context.openExternalUrl(repo.htmlUrl) },
        onScreenshotClick = { position ->
            context.openScreenshotViewerScreen(screenshots, position)
        },
        onSimilarAppClick = { appItem ->
            context.openDetailScreen(appItem.repo.owner.login, appItem.repo.name)
        },
        modifier = modifier
    )

    if (showVariantPicker) {
        ReleaseVariantPickerSheet(
            assets = allApkAssets,
            selectedAssetId = selectedAsset?.id,
            onAssetSelected = { asset ->
                selectedAsset = asset
                showVariantPicker = false
            },
            onDismiss = { showVariantPicker = false }
        )
    }

    mismatchPackageDialog?.let { pkg ->
        val appLabel = remember(pkg, context) {
            try {
                val info = context.packageManager.getApplicationInfo(pkg, 0)
                context.packageManager.getApplicationLabel(info).toString()
            } catch (_: Exception) {
                pkg
            }
        }
        AlertDialog(
            onDismissRequest = { mismatchPackageDialog = null },
            title = { Text(stringResource(R.string.app_mismatch_title)) },
            text = { Text(stringResource(R.string.app_mismatch_message, appLabel, pkg)) },
            confirmButton = {
                TextButton(onClick = {
                    mismatchPackageDialog = null
                    if (!appInstaller.launch(pkg)) {
                        Toast.makeText(context, R.string.cannot_open_app, Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text(stringResource(R.string.open))
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        mismatchPackageDialog = null
                        appInstaller.clearMapping(repoName, owner)
                        scope.launch {
                            delay(300)
                            installCheckTick++
                        }
                    }) {
                        Text(stringResource(R.string.forget_mapping))
                    }
                    TextButton(onClick = {
                        mismatchPackageDialog = null
                        selectedAsset?.let { launchDownloadOrPermission(it) }
                            ?: currentRepo?.htmlUrl?.let { context.openExternalUrl(it) }
                    }) {
                        Text(stringResource(R.string.install_anyway))
                    }
                }
            }
        )
    }

    if (showSignatureMismatchDialog) {
        AlertDialog(
            onDismissRequest = { showSignatureMismatchDialog = false },
            title = { Text(stringResource(R.string.signature_mismatch_title)) },
            text = { Text(stringResource(R.string.signature_mismatch_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showSignatureMismatchDialog = false
                    installedPackageName?.let { appInstaller.uninstall(it) }
                }) {
                    Text(stringResource(R.string.uninstall_and_reinstall))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignatureMismatchDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun DetailScreen(
    uiState: DetailUiState,
    realAppName: String?,
    isFavorite: Boolean,
    totalDownloadsText: String,
    securityStatus: SecurityStatus?,
    selectedAsset: ReleaseAsset?,
    installedVersion: String?,
    actionMode: DetailActionMode,
    showSplitDropdown: Boolean,
    showUninstallButton: Boolean,
    screenshots: List<String>,
    readme: String?,
    similarApps: List<AppItem>,
    markwon: Markwon,
    onBackClick: () -> Unit,
    onRetryClick: () -> Unit,
    onDeveloperClick: (GitHubRepo) -> Unit,
    onIconClick: (GitHubRepo, List<String>) -> Unit,
    onFavoriteClick: (GitHubRepo) -> Unit,
    onSecurityClick: (SecurityStatus) -> Unit,
    onPrimaryActionClick: (GitHubRepo, GitHubRelease?) -> Unit,
    onPrimaryActionLongClick: (() -> Unit)?,
    onVariantDropdownClick: () -> Unit,
    onUninstallClick: () -> Unit,
    onGithubClick: (GitHubRepo) -> Unit,
    onScreenshotClick: (Int) -> Unit,
    onSimilarAppClick: (AppItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val installButtonBg = colorResource(R.color.install_button)
    val installButtonText = colorResource(R.color.install_button_text)
    val favoriteActiveColor = colorResource(R.color.favorite_active)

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
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when (uiState) {
                    is DetailUiState.Loading -> DetailSkeleton()

                    is DetailUiState.Error -> {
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

                    is DetailUiState.Success -> {
                        val repo = uiState.repo
                        val release = uiState.release
                        val iconUrls = remember(repo.owner.login, repo.name, repo.defaultBranch, repo.language) {
                            IconResolver.resolve(repo.owner.login, repo.name, repo.defaultBranch, repo.language)
                        }
                        val displayName = realAppName?.takeIf { it.isNotBlank() } ?: repo.name
                        var aboutExpanded by remember(repo.id) { mutableStateOf(false) }
                        var releaseExpanded by remember(repo.id) { mutableStateOf(false) }
                        var readmeExpanded by remember(repo.id) { mutableStateOf(false) }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                        ) {
                            // App Header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(18.dp))
                                        .applePressableCard(
                                            onClick = { onIconClick(repo, iconUrls) },
                                            scaleDown = 0.95f
                                        )
                                ) {
                                    GlideAppIcon(
                                        iconUrls = iconUrls,
                                        fallbackUrl = repo.owner.avatarUrl,
                                        contentDescription = stringResource(R.string.app_icon),
                                        size = 72.dp,
                                        shape = RoundedCornerShape(18.dp),
                                        borderStroke = BorderStroke(0.5.dp, colors.outlineVariant)
                                    )
                                }

                                Spacer(modifier = Modifier.width(16.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = displayName,
                                        color = colors.onSurface,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.4).sp,
                                        lineHeight = 27.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = repo.owner.login,
                                        color = colors.developerName,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .applePressableCard(
                                                onClick = { onDeveloperClick(repo) },
                                                scaleDown = 0.96f
                                            )
                                            .padding(vertical = 2.dp)
                                    )

                                    if (repo.archived) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = colors.tagArchived
                                        ) {
                                            Text(
                                                text = stringResource(R.string.archived),
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = 0.2.sp,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Surface(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .applePressableCard(
                                            onClick = { onFavoriteClick(repo) },
                                            scaleDown = 0.90f
                                        ),
                                    shape = CircleShape,
                                    color = colors.surfaceVariant
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            painter = painterResource(
                                                if (isFavorite) R.drawable.ic_favorite else R.drawable.ic_favorite_border
                                            ),
                                            contentDescription = stringResource(
                                                if (isFavorite) R.string.remove_from_favorites else R.string.add_to_favorites
                                            ),
                                            tint = if (isFavorite) favoriteActiveColor else colors.onSurface,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            // Stats Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatColumn(
                                    label = stringResource(R.string.stars),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = formatCompactCount(repo.stars, groupUnderThousand = true),
                                            color = colors.onSurface,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Icon(
                                            painter = painterResource(R.drawable.ic_star),
                                            contentDescription = stringResource(R.string.stars),
                                            tint = colors.onSurface,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }

                                StatDivider(colors.outlineVariant)

                                StatColumn(
                                    label = stringResource(R.string.forks),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = formatCompactCount(repo.forks, groupUnderThousand = true),
                                        color = colors.onSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }

                                StatDivider(colors.outlineVariant)

                                StatColumn(
                                    label = stringResource(R.string.downloads),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = totalDownloadsText,
                                        color = colors.onSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }

                                StatDivider(colors.outlineVariant)

                                StatColumn(
                                    label = stringResource(R.string.language),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = repo.language ?: "Code",
                                        color = colors.onSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (securityStatus != null) {
                                    StatDivider(colors.outlineVariant)

                                    val (secColorRes, secIconRes, secLabelRes) = when (securityStatus) {
                                        is SecurityStatus.Checking -> Triple(
                                            R.color.badge_unknown_text,
                                            R.drawable.ic_cat_security,
                                            R.string.security_stat_checking
                                        )
                                        is SecurityStatus.Safe -> Triple(
                                            R.color.badge_safe_text,
                                            R.drawable.ic_verified_shield,
                                            R.string.security_stat_safe
                                        )
                                        is SecurityStatus.Flagged -> Triple(
                                            R.color.badge_flagged_text,
                                            R.drawable.ic_warning,
                                            R.string.security_stat_warning
                                        )
                                        is SecurityStatus.Verified -> Triple(
                                            R.color.badge_safe_text,
                                            R.drawable.ic_verified_shield,
                                            R.string.security_stat_verified
                                        )
                                        is SecurityStatus.Unknown -> Triple(
                                            R.color.badge_unknown_text,
                                            R.drawable.ic_cat_security,
                                            R.string.security_stat_source
                                        )
                                    }
                                    val secColor = colorResource(secColorRes)

                                    StatColumn(
                                        label = stringResource(R.string.security_label),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .applePressableCard(
                                                onClick = { onSecurityClick(securityStatus) },
                                                scaleDown = 0.95f
                                            )
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                painter = painterResource(secIconRes),
                                                contentDescription = stringResource(R.string.security_label),
                                                tint = secColor,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(
                                                text = stringResource(secLabelRes),
                                                color = secColor,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            // Action Row: Uninstall + Split Install/Update/Open Button
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .padding(top = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (showUninstallButton) {
                                    OutlinedButton(
                                        onClick = onUninstallClick,
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.5.dp, colors.error),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = colors.error
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.uninstall),
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                val isBusy = actionMode is DetailActionMode.Downloading ||
                                    actionMode is DetailActionMode.Installing
                                val primaryTitle = when (actionMode) {
                                    is DetailActionMode.Install -> stringResource(R.string.install)
                                    is DetailActionMode.Update -> stringResource(R.string.update)
                                    is DetailActionMode.Open -> stringResource(R.string.open)
                                    is DetailActionMode.ViewRelease -> stringResource(R.string.view_release)
                                    is DetailActionMode.ViewOnGitHub -> stringResource(R.string.view_on_github)
                                    is DetailActionMode.Downloading ->
                                        "${actionMode.progress}% (${actionMode.downloaded}/${actionMode.total})"
                                    is DetailActionMode.Installing -> stringResource(R.string.installing)
                                }
                                val primarySubtitle = when (actionMode) {
                                    is DetailActionMode.Install,
                                    is DetailActionMode.Update,
                                    is DetailActionMode.Downloading -> formatAssetSubtitle(selectedAsset)
                                    else -> null
                                }

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .graphicsLayer { alpha = if (isBusy) 0.65f else 1f }
                                ) {
                                    val leftShape = if (showSplitDropdown) {
                                        RoundedCornerShape(
                                            topStart = 24.dp,
                                            bottomStart = 24.dp,
                                            topEnd = 6.dp,
                                            bottomEnd = 6.dp
                                        )
                                    } else {
                                        RoundedCornerShape(24.dp)
                                    }

                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clip(leftShape)
                                            .applePressableCard(
                                                enabled = !isBusy,
                                                onClick = { onPrimaryActionClick(repo, release) },
                                                onLongClick = onPrimaryActionLongClick,
                                                scaleDown = 0.98f,
                                                rippleColor = Color.White
                                            ),
                                        shape = leftShape,
                                        color = installButtonBg
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = primaryTitle,
                                                color = installButtonText,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!primarySubtitle.isNullOrBlank()) {
                                                Text(
                                                    text = primarySubtitle,
                                                    color = installButtonText.copy(alpha = 0.92f),
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    if (showSplitDropdown) {
                                        Spacer(modifier = Modifier.width(2.dp))
                                        val rightShape = RoundedCornerShape(
                                            topStart = 6.dp,
                                            bottomStart = 6.dp,
                                            topEnd = 24.dp,
                                            bottomEnd = 24.dp
                                        )
                                        Surface(
                                            modifier = Modifier
                                                .width(48.dp)
                                                .fillMaxHeight()
                                                .clip(rightShape)
                                                .applePressableCard(
                                                    enabled = !isBusy,
                                                    onClick = onVariantDropdownClick,
                                                    scaleDown = 0.95f,
                                                    rippleColor = Color.White
                                                ),
                                            shape = rightShape,
                                            color = installButtonBg
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_arrow_down),
                                                    contentDescription = stringResource(R.string.select_variant),
                                                    tint = installButtonText,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // View on GitHub Button
                            OutlinedButton(
                                onClick = { onGithubClick(repo) },
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.outlineVariant),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = colors.primary
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .padding(top = 8.dp)
                                    .height(48.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_github_mark),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.view_on_github),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // Screenshots Strip
                            if (screenshots.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.screenshots),
                                    color = colors.onSurface,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.2).sp,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    itemsIndexed(
                                        items = screenshots,
                                        key = { index, url -> "$index:$url" }
                                    ) { index, url ->
                                        ScreenshotCard(
                                            imageUrl = url,
                                            onClick = { onScreenshotClick(index) }
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)

                            // About This App Section
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                                ExpandableSectionHeader(
                                    title = stringResource(R.string.about_this_app),
                                    expanded = aboutExpanded,
                                    onClick = { aboutExpanded = !aboutExpanded }
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                Text(
                                    text = repo.description ?: stringResource(R.string.no_description),
                                    color = colors.onSurfaceVariant,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    maxLines = if (aboutExpanded) Int.MAX_VALUE else ABOUT_COLLAPSED_LINES,
                                    overflow = TextOverflow.Ellipsis
                                )

                                val topics = repo.topics.orEmpty().take(6)
                                if (topics.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    WrappingFlowRow(
                                        horizontalSpacing = 8.dp,
                                        verticalSpacing = 8.dp
                                    ) {
                                        topics.forEach { topic ->
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = colors.chipBackground,
                                                border = BorderStroke(0.5.dp, colors.outlineVariant)
                                            ) {
                                                Text(
                                                    text = topic,
                                                    color = colors.onSurfaceVariant,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = stringResource(R.string.updated_on),
                                        color = colors.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = formatIsoDate(repo.updatedAt),
                                        color = colors.onSurface,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                thickness = 1.dp,
                                color = colors.outlineVariant
                            )

                            // Similar Apps Shelf
                            if (similarApps.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.similar_apps),
                                        color = colors.onSurface,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.2).sp,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 8.dp)
                                    ) {
                                        items(
                                            items = similarApps,
                                            key = { it.repo.id }
                                        ) { item ->
                                            AppTileCard(
                                                item = item,
                                                onClick = { onSimilarAppClick(item) }
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    thickness = 1.dp,
                                    color = colors.outlineVariant
                                )
                            }

                            // What's New / Release Notes Section
                            if (release != null) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                ) {
                                    val versionText = if (installedVersion != null) {
                                        stringResource(
                                            R.string.version_installed_format,
                                            release.tagName,
                                            installedVersion
                                        )
                                    } else {
                                        release.tagName
                                    }

                                    ExpandableSectionHeader(
                                        title = stringResource(R.string.whats_new),
                                        trailingBadge = versionText,
                                        expanded = releaseExpanded,
                                        onClick = { releaseExpanded = !releaseExpanded }
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Text(
                                        text = release.name ?: release.tagName,
                                        color = colors.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = formatIsoDate(release.publishedAt),
                                        color = colors.onSurfaceVariant,
                                        fontSize = 11.5.sp
                                    )

                                    Spacer(modifier = Modifier.height(12.dp))

                                    val releaseNotes = release.body ?: stringResource(R.string.no_release_notes)
                                    MarkwonText(
                                        markdown = releaseNotes,
                                        markwon = markwon,
                                        maxLines = if (releaseExpanded) Int.MAX_VALUE else RELEASE_NOTES_COLLAPSED_LINES,
                                        textColor = colors.onSurfaceVariant
                                    )
                                }

                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    thickness = 1.dp,
                                    color = colors.outlineVariant
                                )
                            }

                            // README Section
                            if (!readme.isNullOrBlank()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                ) {
                                    ExpandableSectionHeader(
                                        title = stringResource(R.string.readme),
                                        expanded = readmeExpanded,
                                        onClick = { readmeExpanded = !readmeExpanded }
                                    )

                                    Spacer(modifier = Modifier.height(12.dp))

                                    MarkwonText(
                                        markdown = readme,
                                        markwon = markwon,
                                        maxLines = if (readmeExpanded) Int.MAX_VALUE else README_COLLAPSED_LINES,
                                        textColor = colors.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(24.dp))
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
private fun StatColumn(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    Column(
        modifier = modifier.padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        content()
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = colors.onSurfaceVariant,
            fontSize = 11.sp,
            letterSpacing = 0.15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StatDivider(color: Color) {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(36.dp)
            .background(color)
    )
}

@Composable
private fun ExpandableSectionHeader(
    title: String,
    expanded: Boolean,
    onClick: () -> Unit,
    trailingBadge: String? = null
) {
    val colors = rememberRepoStoreCardColors()
    val reducedMotion = rememberReducedMotion()
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 550f)
        },
        label = "expandChevronRotation"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .applePressableCard(onClick = onClick, scaleDown = 0.99f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = colors.onSurface,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            modifier = Modifier.weight(1f)
        )

        if (!trailingBadge.isNullOrBlank()) {
            Text(
                text = trailingBadge,
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(8.dp))
        }

        Icon(
            painter = painterResource(R.drawable.ic_arrow_forward),
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer { rotationZ = rotation }
        )
    }
}

@Composable
private fun MarkwonText(
    markdown: String,
    markwon: Markwon,
    maxLines: Int,
    textColor: Color
) {
    val argb = textColor.toArgb()
    AndroidView(
        modifier = Modifier.fillMaxWidth(),
        factory = { ctx ->
            TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setLineSpacing(4f * ctx.resources.displayMetrics.density, 1f)
                setTextColor(argb)
                setTextIsSelectable(true)
                ellipsize = TextUtils.TruncateAt.END
            }
        },
        update = { textView ->
            textView.setTextColor(argb)
            textView.maxLines = maxLines
            if (textView.tag != markdown) {
                textView.tag = markdown
                markwon.setMarkdown(textView, markdown)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReleaseVariantPickerSheet(
    assets: List<ReleaseAsset>,
    selectedAssetId: Long?,
    onAssetSelected: (ReleaseAsset) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val recommendedAssetId = remember(assets) {
        when (val result = ApkArchitectureHelper.selectBestApk(assets)) {
            is ApkSelectionResult.Single -> result.asset.id
            is ApkSelectionResult.ExactMatch -> result.asset.id
            is ApkSelectionResult.Universal -> result.asset.id
            is ApkSelectionResult.Fallback -> result.asset.id
            is ApkSelectionResult.NoApkFound -> null
        }
    }

    val sortedVariants = remember(assets, recommendedAssetId) {
        assets.sortedWith(
            compareByDescending<ReleaseAsset> { it.id == recommendedAssetId }
                .thenByDescending { ApkArchitectureHelper.isApkCompatible(it.name) }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.select_variant),
                color = colors.onSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = stringResource(R.string.select_variant_subtitle),
                color = colors.onSurfaceVariant,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (sortedVariants.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp, horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.no_apk_variants_available),
                        color = colors.onSurfaceVariant,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(
                        items = sortedVariants,
                        key = { it.id }
                    ) { asset ->
                        ReleaseVariantCard(
                            asset = asset,
                            isRecommended = asset.id == recommendedAssetId,
                            isSelected = asset.id == selectedAssetId,
                            onClick = { onAssetSelected(asset) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSkeleton() {
    val colors = rememberRepoStoreCardColors()
    val reducedMotion = rememberReducedMotion()
    val pulseAlpha = if (reducedMotion) {
        0.55f
    } else {
        val transition = rememberInfiniteTransition(label = "detailSkeletonPulse")
        val animated by transition.animateFloat(
            initialValue = 0.4f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850),
                repeatMode = RepeatMode.Reverse
            ),
            label = "detailSkeletonAlpha"
        )
        animated
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .graphicsLayer { alpha = pulseAlpha }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.surfaceVariant)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.65f)
                        .height(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surfaceVariant)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.4f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surfaceVariant)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(colors.surfaceVariant)
        )

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(colors.surfaceVariant)
        )

        Spacer(modifier = Modifier.height(24.dp))

        repeat(4) { idx ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (idx == 3) 0.55f else 0.92f)
                    .height(14.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.surfaceVariant)
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

private fun formatAssetSubtitle(asset: ReleaseAsset?): String? {
    if (asset == null) return null
    val archStr = ApkArchitectureHelper.getShortArchitectureName(asset.name)
    val sizeMb = String.format(Locale.US, "%.1f MB", asset.size / (1024.0 * 1024.0))
    return "$archStr • $sizeMb"
}

private fun canInstallPackages(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.packageManager.canRequestPackageInstalls()
    } else {
        true
    }
}

private fun formatIsoDate(isoDate: String): String {
    return try {
        val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        inputFormat.timeZone = TimeZone.getTimeZone("UTC")
        val date = inputFormat.parse(isoDate)
        val outputFormat = SimpleDateFormat("MMM dd, yyyy", Locale.US)
        date?.let { outputFormat.format(it) } ?: isoDate
    } catch (_: Exception) {
        isoDate
    }
}

private fun securityDetailMessage(
    context: Context,
    status: SecurityStatus,
    apkSecurity: com.samyak.repostore.data.model.ApkSecurityInfo? = null
): String {
    val base = when (status) {
        is SecurityStatus.Checking -> context.getString(R.string.security_powered_by)
        is SecurityStatus.Safe ->
            if (status.totalEngines > 0) {
                context.getString(R.string.security_verified_detail, status.totalEngines)
            } else {
                context.getString(R.string.security_info_scan)
            }
        is SecurityStatus.Flagged ->
            if (status.totalEngines > 0) {
                context.getString(
                    R.string.security_flagged_detail,
                    status.malicious + status.suspicious,
                    status.totalEngines
                )
            } else {
                "${context.getString(R.string.security_flagged)} (${status.malicious + status.suspicious})"
            }
        is SecurityStatus.Verified -> context.getString(R.string.security_info_integrity)
        is SecurityStatus.Unknown -> context.getString(R.string.security_info_source)
    }

    if (apkSecurity == null) return base

    val extras = mutableListOf<String>()
    if (apkSecurity.signed == true) {
        val schemes = apkSecurity.signatureSchemes.takeIf { it.isNotEmpty() }?.joinToString(", ")
        extras.add(if (schemes != null) "Signed ($schemes)" else "Signed")
    }
    if (apkSecurity.trackerCount > 0) {
        val modules = (apkSecurity.adModules + apkSecurity.analyticsModules + apkSecurity.paymentModules).distinct()
        val detail = if (modules.isNotEmpty()) " (${modules.joinToString(", ")})" else ""
        extras.add("Trackers: ${apkSecurity.trackerCount}$detail")
    } else if (apkSecurity.isVerified) {
        extras.add("No trackers detected")
    }
    apkSecurity.reason?.takeIf { it.isNotBlank() }?.let { reason ->
        extras.add("Status: ${reason.replace('_', ' ')}")
    }

    return if (extras.isEmpty()) base else "$base\n${extras.joinToString(" • ")}"
}

@Composable
private fun WrappingFlowRow(
    horizontalSpacing: Dp,
    verticalSpacing: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Layout(
        content = content,
        modifier = modifier
    ) { measurables, constraints ->
        val hGap = horizontalSpacing.roundToPx()
        val vGap = verticalSpacing.roundToPx()
        val maxWidth = constraints.maxWidth
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)

        val rows = mutableListOf<List<Placeable>>()
        var currentRow = mutableListOf<Placeable>()
        var currentRowWidth = 0

        for (measurable in measurables) {
            val placeable = measurable.measure(childConstraints)
            val needed = if (currentRow.isEmpty()) placeable.width else hGap + placeable.width
            if (currentRow.isNotEmpty() && maxWidth != Int.MAX_VALUE && currentRowWidth + needed > maxWidth) {
                rows.add(currentRow)
                currentRow = mutableListOf(placeable)
                currentRowWidth = placeable.width
            } else {
                currentRow.add(placeable)
                currentRowWidth += needed
            }
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
        }

        val rowHeights = rows.map { row -> row.maxOfOrNull { it.height } ?: 0 }
        val totalHeight = if (rowHeights.isEmpty()) {
            0
        } else {
            rowHeights.sum() + vGap * (rowHeights.size - 1)
        }
        val layoutWidth = if (constraints.hasFixedWidth) {
            constraints.maxWidth
        } else {
            rows.maxOfOrNull { row ->
                row.sumOf { it.width } + hGap * (row.size - 1).coerceAtLeast(0)
            }?.coerceIn(constraints.minWidth, constraints.maxWidth) ?: constraints.minWidth
        }

        layout(layoutWidth, totalHeight.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            var y = 0
            rows.forEachIndexed { rowIndex, row ->
                var x = 0
                row.forEach { placeable ->
                    placeable.placeRelative(x, y)
                    x += placeable.width + hGap
                }
                y += rowHeights[rowIndex] + vGap
            }
        }
    }
}
