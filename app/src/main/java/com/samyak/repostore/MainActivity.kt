package com.samyak.repostore

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.samyak.repostore.ui.cards.rememberReducedMotion
import com.samyak.repostore.ui.cards.rememberRepoStoreCardColors
import com.samyak.repostore.ui.screens.GameRoute
import com.samyak.repostore.ui.screens.HomeRoute
import com.samyak.repostore.ui.screens.SearchRoute
import com.samyak.repostore.ui.screens.SettingsRoute
import com.samyak.repostore.ui.screens.TrendingRoute
import com.samyak.repostore.ui.screens.openDetailScreen

private enum class MainTab(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int
) {
    GAMES(R.string.games, R.drawable.ic_games),
    APPS(R.string.apps, R.drawable.ic_apps),
    TRENDING(R.string.trending, R.drawable.ic_trending),
    SEARCH(R.string.search, R.drawable.ic_search),
    SETTINGS(R.string.settings, R.drawable.ic_settings)
}

class MainActivity : AppCompatActivity() {

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* result ignored */ }

    private var pendingDeepLink by mutableStateOf<Pair<String, String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        requestNotificationPermissionIfNeeded()
        extractDetailDeepLink(intent)

        setContent {
            val deepLink = pendingDeepLink
            LaunchedEffect(deepLink) {
                if (deepLink != null) {
                    pendingDeepLink = null
                    openDetailScreen(deepLink.first, deepLink.second)
                }
            }

            MainScreen(onExitSearchFromRoot = { finish() })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDetailDeepLink(intent)
    }

    private fun extractDetailDeepLink(intent: Intent?) {
        val owner = intent?.getStringExtra(EXTRA_DETAIL_OWNER) ?: return
        val repo = intent.getStringExtra(EXTRA_DETAIL_REPO) ?: return
        if (owner.isNotBlank() && repo.isNotBlank()) {
            intent.removeExtra(EXTRA_DETAIL_OWNER)
            intent.removeExtra(EXTRA_DETAIL_REPO)
            pendingDeepLink = owner to repo
        }
    }

    /**
     * Ask for POST_NOTIFICATIONS on Android 13+ so update-available
     * notifications can be shown.
     */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    companion object {
        private const val EXTRA_DETAIL_OWNER = "detail_owner"
        private const val EXTRA_DETAIL_REPO = "detail_repo"

        fun newDetailIntent(context: Context, owner: String, repo: String): Intent {
            return Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_DETAIL_OWNER, owner)
                putExtra(EXTRA_DETAIL_REPO, repo)
            }
        }
    }
}

@Composable
private fun MainScreen(
    onExitSearchFromRoot: () -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    val reducedMotion = rememberReducedMotion()
    val stateHolder = rememberSaveableStateHolder()

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.GAMES) }
    var searchReturnTab by rememberSaveable { mutableStateOf<MainTab?>(null) }

    BackHandler(enabled = selectedTab == MainTab.SEARCH && searchReturnTab != null) {
        selectedTab = searchReturnTab ?: MainTab.APPS
        searchReturnTab = null
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
            ) {
                Crossfade(
                    targetState = selectedTab,
                    animationSpec = tween(durationMillis = if (reducedMotion) 80 else 160),
                    label = "mainTabCrossfade"
                ) { tab ->
                    stateHolder.SaveableStateProvider(tab.name) {
                        when (tab) {
                            MainTab.GAMES -> GameRoute()
                            MainTab.APPS -> HomeRoute(
                                onSearchClick = {
                                    searchReturnTab = MainTab.APPS
                                    selectedTab = MainTab.SEARCH
                                }
                            )
                            MainTab.TRENDING -> TrendingRoute()
                            MainTab.SEARCH -> SearchRoute(
                                onBackClick = {
                                    val backTarget = searchReturnTab
                                    if (backTarget != null) {
                                        selectedTab = backTarget
                                        searchReturnTab = null
                                    } else {
                                        onExitSearchFromRoot()
                                    }
                                }
                            )
                            MainTab.SETTINGS -> SettingsRoute(showTopBar = false)
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.75.dp, color = colors.outlineVariant)

            NavigationBar(
                containerColor = colors.surfaceContainerLow,
                contentColor = colors.onSurface,
                tonalElevation = 0.dp
            ) {
                MainTab.entries.forEach { tab ->
                    val selected = selectedTab == tab
                    val label = stringResource(tab.labelRes)
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            if (tab != selectedTab) {
                                searchReturnTab = null
                                selectedTab = tab
                            }
                        },
                        icon = {
                            Icon(
                                painter = painterResource(tab.iconRes),
                                contentDescription = label,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        label = {
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.primary,
                            selectedTextColor = colors.primary,
                            unselectedIconColor = colors.onSurfaceVariant,
                            unselectedTextColor = colors.onSurfaceVariant,
                            indicatorColor = colors.surfaceVariant
                        )
                    )
                }
            }
        }
    }
}
