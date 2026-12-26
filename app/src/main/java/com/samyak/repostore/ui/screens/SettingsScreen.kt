package com.samyak.repostore.ui.screens

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.samyak.gitcore.util.IconResolver
import com.samyak.repostore.BuildConfig
import com.samyak.repostore.R
import com.samyak.repostore.RepoStoreApp
import com.samyak.repostore.data.auth.GitHubAuth
import com.samyak.repostore.data.prefs.ThemeSettingsStore
import com.samyak.repostore.data.prefs.UpdateNotificationStore
import com.samyak.repostore.ui.cards.GlideAppIcon
import com.samyak.repostore.ui.cards.applePressableCard
import com.samyak.repostore.ui.cards.formatCompactCount
import com.samyak.repostore.ui.cards.rememberRepoStoreCardColors
import com.samyak.repostore.ui.cards.showComposeScreenDialog
import com.samyak.repostore.ui.dialog.showLanguageDialog
import com.samyak.repostore.util.openExternalUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SOURCE_CODE_URL = "https://github.com/samyak2403/RepoStore"
private const val TELEGRAM_URL = "https://t.me/+q2rca77Sx9phYTE1"
private const val IPTVMINE_OWNER = "samyak2403"
private const val IPTVMINE_REPO = "IPTVMine-Pro"
private const val IPTVMINE_GITHUB_URL = "https://github.com/$IPTVMINE_OWNER/$IPTVMINE_REPO"

@Composable
fun SettingsRoute(
    showTopBar: Boolean,
    onBackClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val themeSettingsStore = remember(context) {
        (context.applicationContext as? RepoStoreApp)?.container?.themeSettingsStore
            ?: ThemeSettingsStore.getInstance(context)
    }
    val updateNotificationStore = remember(context) {
        (context.applicationContext as? RepoStoreApp)?.container?.updateNotificationStore
            ?: UpdateNotificationStore.getInstance(context)
    }

    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
                (context.applicationContext as? RepoStoreApp)?.refreshAuth()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val themeMode by themeSettingsStore.themeModeFlow.collectAsState(initial = ThemeSettingsStore.THEME_SYSTEM)
    val updateCheckIntervalHours by updateNotificationStore.intervalHoursFlow.collectAsState(
        initial = UpdateNotificationStore.DEFAULT_INTERVAL_HOURS
    )
    var showUpdateScheduleDialog by remember { mutableStateOf(false) }

    val accountState = remember(context, resumeTick) {
        val user = GitHubAuth.getUser(context)
        val isSignedIn = GitHubAuth.isSignedIn(context)
        if (isSignedIn && user != null) {
            SettingsAccountState(
                title = user.login,
                subtitle = context.getString(R.string.rate_limit_increased),
                avatarUrl = user.avatarUrl?.takeIf { it.isNotEmpty() }
            )
        } else {
            val resetReason = GitHubAuth.getSessionResetReason(context)
            SettingsAccountState(
                title = context.getString(R.string.github_sign_in),
                subtitle = if (resetReason != null) {
                    context.getString(R.string.sign_in_session_reset_subtitle)
                } else {
                    context.getString(R.string.sign_in_to_increase_limit)
                },
                avatarUrl = null
            )
        }
    }

    val currentLanguage = remember(context, resumeTick) {
        resolveCurrentLanguageLabel(context)
    }

    var moreAppState by remember { mutableStateOf(SettingsMoreAppState()) }
    LaunchedEffect(resumeTick, context) {
        val app = context.applicationContext as? RepoStoreApp ?: return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            val catalogItem = runCatching {
                app.container.awesomeCatalogDataSource
                    .findOrFetchByFullName("$IPTVMINE_OWNER/$IPTVMINE_REPO")
            }.getOrNull()

            val liveRepo = if (GitHubAuth.isSignedIn(context) || catalogItem == null) {
                app.repository
                    .getRepoDetails(
                        IPTVMINE_OWNER,
                        IPTVMINE_REPO,
                        forceRefresh = GitHubAuth.isSignedIn(context)
                    )
                    .getOrNull()
            } else {
                null
            }

            val repo = liveRepo ?: catalogItem?.repo
            if (repo != null) {
                val resolvedIcons = catalogItem?.iconUrls?.takeIf { it.isNotEmpty() }
                    ?: IconResolver.resolve(repo.owner.login, repo.name, repo.defaultBranch, repo.language)
                SettingsMoreAppState(
                    subtitle = repo.description?.takeIf { it.isNotBlank() },
                    iconUrls = resolvedIcons,
                    fallbackIconUrl = repo.owner.avatarUrl,
                    starCount = repo.stars.takeIf { it > 0 },
                    htmlUrl = repo.htmlUrl.ifBlank { IPTVMINE_GITHUB_URL }
                )
            } else {
                null
            }
        }
        if (loaded != null) {
            moreAppState = loaded
        }
    }

    SettingsScreen(
        accountState = accountState,
        currentLanguage = currentLanguage,
        selectedThemeMode = themeMode,
        moreAppState = moreAppState,
        showTopBar = showTopBar,
        onBackClick = onBackClick,
        onAccountClick = {
            context.showComposeScreenDialog { dismiss ->
                GitHubSignInRoute(
                    onBackClick = {
                        resumeTick++
                        dismiss()
                    }
                )
            }
        },
        onLanguageClick = { context.showLanguageDialog() },
        onThemeSelect = { mode -> scope.launch { themeSettingsStore.setThemeMode(mode) } },
        onMyAppsClick = {
            context.showComposeScreenDialog { dismiss ->
                FavoriteRoute(onBackClick = dismiss)
            }
        },
        onAppUpdatesClick = { context.openAppUpdatesScreen() },
        updateCheckIntervalHours = updateCheckIntervalHours,
        onUpdateScheduleClick = { showUpdateScheduleDialog = true },
        onDownloadSettingsClick = {
            context.showComposeScreenDialog { dismiss ->
                DownloadSettingsRoute(onBackClick = dismiss)
            }
        },
        onMoreAppClick = { context.openDetailScreen(IPTVMINE_OWNER, IPTVMINE_REPO) },
        onMoreAppStarClick = { context.openExternalUrl(moreAppState.htmlUrl) },
        onAboutClick = {
            context.showComposeScreenDialog { dismiss ->
                AboutScreen(
                    versionName = BuildConfig.VERSION_NAME,
                    onBackClick = dismiss
                )
            }
        },
        onDeveloperClick = {
            context.showComposeScreenDialog { dismiss ->
                AppDeveloperRoute(onBackClick = dismiss)
            }
        },
        onDonateClick = {
            context.showComposeScreenDialog { dismiss ->
                DonateScreen(onBackClick = dismiss)
            }
        },
        onTelegramClick = { context.openExternalUrl(TELEGRAM_URL) },
        onLinkedInClick = { context.openExternalUrl(context.getString(R.string.linkedin_url)) },
        onLicensesClick = {
            context.showComposeScreenDialog { dismiss ->
                LicensesScreen(
                    onBackClick = dismiss,
                    onLibraryClick = { library -> context.openExternalUrl(library.url) }
                )
            }
        },
        onSourceCodeClick = { context.openExternalUrl(SOURCE_CODE_URL) },
        modifier = modifier
    )

    if (showUpdateScheduleDialog) {
        AlertDialog(
            onDismissRequest = { showUpdateScheduleDialog = false },
            title = { Text(stringResource(R.string.update_check_schedule)) },
            text = {
                Column {
                    UpdateNotificationStore.SUPPORTED_INTERVALS.forEach { hours ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .applePressableCard(
                                    onClick = {
                                        showUpdateScheduleDialog = false
                                        scope.launch {
                                            updateNotificationStore.setIntervalHours(hours)
                                            (context.applicationContext as? RepoStoreApp)
                                                ?.applyUpdateCheckSchedule(hours, replaceExisting = true)
                                        }
                                    },
                                    scaleDown = 0.985f
                                )
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = updateCheckIntervalHours == hours,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(updateIntervalLabelRes(hours)),
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showUpdateScheduleDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

private fun updateIntervalLabelRes(hours: Int): Int {
    return when (hours) {
        UpdateNotificationStore.INTERVAL_DISABLED -> R.string.update_check_disabled
        UpdateNotificationStore.INTERVAL_6_HOURS -> R.string.update_check_6_hours
        UpdateNotificationStore.INTERVAL_12_HOURS -> R.string.update_check_12_hours
        UpdateNotificationStore.INTERVAL_24_HOURS -> R.string.update_check_daily
        UpdateNotificationStore.INTERVAL_WEEKLY -> R.string.update_check_weekly
        else -> R.string.update_check_6_hours
    }
}

data class SettingsMoreAppState(
    val subtitle: String? = null,
    val iconUrls: List<String> = emptyList(),
    val fallbackIconUrl: String = "",
    val starCount: Int? = null,
    val htmlUrl: String = IPTVMINE_GITHUB_URL
)

data class SettingsAccountState(
    val title: String,
    val subtitle: String,
    val avatarUrl: String?
)

@Composable
fun SettingsScreen(
    accountState: SettingsAccountState,
    currentLanguage: String,
    selectedThemeMode: Int,
    moreAppState: SettingsMoreAppState,
    showTopBar: Boolean,
    onBackClick: () -> Unit,
    onAccountClick: () -> Unit,
    onLanguageClick: () -> Unit,
    onThemeSelect: (Int) -> Unit,
    onMyAppsClick: () -> Unit,
    onAppUpdatesClick: () -> Unit,
    updateCheckIntervalHours: Int = UpdateNotificationStore.DEFAULT_INTERVAL_HOURS,
    onUpdateScheduleClick: () -> Unit = {},
    onDownloadSettingsClick: () -> Unit,
    onMoreAppClick: () -> Unit,
    onMoreAppStarClick: () -> Unit,
    onAboutClick: () -> Unit,
    onDeveloperClick: () -> Unit,
    onDonateClick: () -> Unit,
    onTelegramClick: () -> Unit,
    onLinkedInClick: () -> Unit,
    onLicensesClick: () -> Unit,
    onSourceCodeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val linkedInUrl = stringResource(R.string.linkedin_name)

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (showTopBar) {
                        Modifier.statusBarsPadding().navigationBarsPadding()
                    } else {
                        Modifier
                    }
                )
        ) {
            if (showTopBar) {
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
                        text = stringResource(R.string.settings),
                        color = colors.onSurface,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp,
                        lineHeight = 24.sp
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 100.dp))
            ) {
                // Account Card
                val accountShape = RoundedCornerShape(16.dp)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(accountShape)
                        .applePressableCard(onClick = onAccountClick, scaleDown = 0.985f),
                    shape = accountShape,
                    color = colors.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (accountState.avatarUrl != null) {
                            GlideAppIcon(
                                iconUrls = emptyList(),
                                fallbackUrl = accountState.avatarUrl,
                                contentDescription = accountState.title,
                                size = 56.dp,
                                circleCrop = true
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceContainerLow),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_account),
                                    contentDescription = accountState.title,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = accountState.title,
                                color = colors.onSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = accountState.subtitle,
                                color = colors.onSurfaceVariant,
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Appearance Section
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.appearance),
                        color = colors.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    SettingsRowCard(
                        iconRes = R.drawable.ic_language,
                        title = stringResource(R.string.language),
                        subtitle = currentLanguage,
                        onClick = onLanguageClick
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ThemeOptionCard(
                            iconRes = R.drawable.ic_settings,
                            label = stringResource(R.string.theme_system),
                            selected = selectedThemeMode == ThemeSettingsStore.THEME_SYSTEM,
                            onClick = { onThemeSelect(ThemeSettingsStore.THEME_SYSTEM) },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeOptionCard(
                            iconRes = R.drawable.ic_favorite,
                            label = stringResource(R.string.theme_for_you),
                            selected = selectedThemeMode == ThemeSettingsStore.THEME_FOR_YOU,
                            onClick = { onThemeSelect(ThemeSettingsStore.THEME_FOR_YOU) },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeOptionCard(
                            iconRes = R.drawable.ic_dark_mood,
                            label = stringResource(R.string.theme_dark),
                            selected = selectedThemeMode == ThemeSettingsStore.THEME_DARK,
                            onClick = { onThemeSelect(ThemeSettingsStore.THEME_DARK) },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeOptionCard(
                            iconRes = R.drawable.ic_light_mode,
                            label = stringResource(R.string.theme_light),
                            selected = selectedThemeMode == ThemeSettingsStore.THEME_LIGHT,
                            onClick = { onThemeSelect(ThemeSettingsStore.THEME_LIGHT) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                SettingsRowCard(
                    iconRes = R.drawable.ic_apps,
                    title = stringResource(R.string.favorite_apps),
                    onClick = onMyAppsClick
                )

                Spacer(modifier = Modifier.height(12.dp))

                SettingsRowCard(
                    iconRes = R.drawable.ic_update,
                    title = stringResource(R.string.app_updates),
                    onClick = onAppUpdatesClick
                )

                Spacer(modifier = Modifier.height(12.dp))

                SettingsRowCard(
                    iconRes = R.drawable.ic_update,
                    title = stringResource(R.string.update_check_schedule),
                    subtitle = stringResource(updateIntervalLabelRes(updateCheckIntervalHours)),
                    onClick = onUpdateScheduleClick
                )

                Spacer(modifier = Modifier.height(12.dp))

                SettingsRowCard(
                    iconRes = R.drawable.ic_download,
                    title = stringResource(R.string.download_settings),
                    onClick = onDownloadSettingsClick
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.more_apps),
                    color = colors.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                MoreAppCard(
                    title = stringResource(R.string.iptvmine_pro_name),
                    subtitle = moreAppState.subtitle ?: stringResource(R.string.iptvmine_pro_subtitle),
                    iconUrls = moreAppState.iconUrls,
                    fallbackUrl = moreAppState.fallbackIconUrl,
                    starCount = moreAppState.starCount,
                    onClick = onMoreAppClick,
                    onStarClick = onMoreAppStarClick
                )

                Spacer(modifier = Modifier.height(16.dp))

                SettingsRowCard(
                    iconRes = R.drawable.ic_info,
                    title = stringResource(R.string.about),
                    onClick = onAboutClick
                )

                Spacer(modifier = Modifier.height(12.dp))

                SettingsRowCard(
                    iconRes = R.drawable.ic_person,
                    title = stringResource(R.string.developer),
                    onClick = onDeveloperClick
                )

                Spacer(modifier = Modifier.height(12.dp))

                SettingsRowCard(
                    iconRes = R.drawable.ic_favorite,
                    title = stringResource(R.string.donate),
                    onClick = onDonateClick
                )

                Spacer(modifier = Modifier.height(12.dp))

                SettingsRowCard(
                    iconRes = R.drawable.ic_telegram,
                    title = stringResource(R.string.join_telegram),
                    subtitle = stringResource(R.string.join_telegram_subtitle),
                    tintLeadingIcon = false,
                    trailingIconRes = R.drawable.ic_open_in_browser,
                    onClick = onTelegramClick
                )

                Spacer(modifier = Modifier.height(12.dp))

                SettingsRowCard(
                    iconRes = R.drawable.ic_linkedin,
                    title = linkedInUrl,
                    subtitle = stringResource(R.string.linkedin),
                    tintLeadingIcon = false,
                    trailingIconRes = R.drawable.ic_open_in_browser,
                    onClick = onLinkedInClick
                )

                Spacer(modifier = Modifier.height(12.dp))

                SettingsRowCard(
                    iconRes = R.drawable.ic_code,
                    title = stringResource(R.string.open_source_licenses),
                    onClick = onLicensesClick
                )

                Spacer(modifier = Modifier.height(12.dp))

                SettingsRowCard(
                    iconRes = R.drawable.ic_github_mark,
                    title = stringResource(R.string.source_code),
                    trailingIconRes = R.drawable.ic_open_in_browser,
                    onClick = onSourceCodeClick
                )
            }
        }
    }
}

@Composable
private fun MoreAppCard(
    title: String,
    subtitle: String,
    iconUrls: List<String>,
    fallbackUrl: String,
    starCount: Int?,
    onClick: () -> Unit,
    onStarClick: () -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    val cardShape = RoundedCornerShape(14.dp)
    val pillShape = RoundedCornerShape(999.dp)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .applePressableCard(onClick = onClick, scaleDown = 0.985f),
        shape = cardShape,
        color = colors.surfaceVariant
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlideAppIcon(
                iconUrls = iconUrls,
                fallbackUrl = fallbackUrl,
                contentDescription = title,
                size = 44.dp,
                shape = RoundedCornerShape(11.dp),
                borderStroke = BorderStroke(0.5.dp, colors.outlineVariant)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.onSurface,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = colors.onSurfaceVariant,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Surface(
                modifier = Modifier
                    .clip(pillShape)
                    .applePressableCard(onClick = onStarClick, scaleDown = 0.94f),
                shape = pillShape,
                color = colors.surfaceContainerLow,
                border = BorderStroke(0.75.dp, colors.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_star),
                        contentDescription = stringResource(R.string.star_this_project),
                        tint = colors.starYellow,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = starCount?.let(::formatCompactCount) ?: "—",
                        color = colors.onSurface,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsRowCard(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String? = null,
    tintLeadingIcon: Boolean = true,
    @DrawableRes trailingIconRes: Int = R.drawable.ic_arrow_right,
    onClick: () -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    val shape = RoundedCornerShape(12.dp)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .applePressableCard(onClick = onClick, scaleDown = 0.985f),
        shape = shape,
        color = colors.surfaceVariant
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (tintLeadingIcon) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = title,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = title,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (subtitle != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = colors.onSurfaceVariant,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Icon(
                painter = painterResource(trailingIconRes),
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun ThemeOptionCard(
    @DrawableRes iconRes: Int,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = colorResource(
        if (selected) R.color.theme_card_selected_bg else R.color.theme_card_unselected_bg
    )
    val contentTint = colorResource(
        if (selected) R.color.theme_card_selected_tint else R.color.theme_card_unselected_tint
    )
    val border = if (selected) {
        BorderStroke(2.dp, colorResource(R.color.theme_card_selected_stroke))
    } else {
        null
    }
    val shape = RoundedCornerShape(16.dp)

    Surface(
        modifier = modifier
            .clip(shape)
            .applePressableCard(onClick = onClick, scaleDown = 0.96f),
        shape = shape,
        color = bgColor,
        border = border
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = label,
                color = contentTint,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun resolveCurrentLanguageLabel(context: Context): String {
    val currentLocales = AppCompatDelegate.getApplicationLocales()
    if (currentLocales.isEmpty) {
        return context.getString(R.string.theme_system)
    }
    val currentLocale = currentLocales.get(0) ?: return context.getString(R.string.theme_system)
    return if (currentLocale.language == "hi" && currentLocale.country == "IN") {
        context.getString(R.string.hinglish)
    } else {
        currentLocale.getDisplayName(currentLocale)
    }
}
