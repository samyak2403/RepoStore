package com.samyak.repostore.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.samyak.repostore.R
import com.samyak.repostore.RepoStoreApp
import com.samyak.repostore.data.api.RetrofitClient
import com.samyak.repostore.data.auth.GitHubAuth
import com.samyak.repostore.data.auth.PendingDeviceFlow
import com.samyak.repostore.data.auth.SessionResetReason
import com.samyak.repostore.ui.cards.DrawableBox
import com.samyak.repostore.ui.cards.GlideAppIcon
import com.samyak.repostore.ui.cards.applePressableCard
import com.samyak.repostore.ui.cards.rememberReducedMotion
import com.samyak.repostore.ui.cards.rememberRepoStoreCardColors
import com.samyak.repostore.ui.cards.showComposeScreenDialog
import com.samyak.repostore.util.openExternalUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed interface GitHubSignInUiState {
    data object Loading : GitHubSignInUiState
    data class Code(val userCode: String, val verificationUri: String) : GitHubSignInUiState
    data class SignedIn(val user: GitHubAuth.GitHubUser?) : GitHubSignInUiState
    data class Error(val message: String) : GitHubSignInUiState
}

@Composable
fun GitHubSignInRoute(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var uiState by remember { mutableStateOf<GitHubSignInUiState>(GitHubSignInUiState.Loading) }
    var resetReason by remember { mutableStateOf(GitHubAuth.getSessionResetReason(context)) }
    val jobs = remember { SignInJobHolder() }

    suspend fun fetchUserProfile(token: String, showWelcomeToast: Boolean) {
        try {
            val user = GitHubAuth.fetchUser(token)
            if (user != null) {
                GitHubAuth.saveUser(context, user)
                uiState = GitHubSignInUiState.SignedIn(user)
                if (showWelcomeToast) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.signed_in_as, user.login),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } else {
                uiState = GitHubSignInUiState.SignedIn(GitHubAuth.getUser(context))
            }
        } catch (_: Exception) {
            uiState = GitHubSignInUiState.SignedIn(GitHubAuth.getUser(context))
        }
    }

    fun startPolling(deviceCode: String, intervalSeconds: Int, expiresAtEpochMs: Long) {
        jobs.pollingJob?.cancel()
        jobs.pollingJob = scope.launch {
            when (val result = GitHubAuth.pollForTokenResult(deviceCode, intervalSeconds, expiresAtEpochMs)) {
                is GitHubAuth.PollResult.Success -> {
                    val token = result.tokenResponse.accessToken
                    if (token.isNullOrBlank()) {
                        GitHubAuth.clearPendingDeviceFlow(context)
                        uiState = GitHubSignInUiState.Error(context.getString(R.string.unknown_error))
                        return@launch
                    }
                    if (!GitHubAuth.saveToken(context, token)) {
                        uiState = GitHubSignInUiState.Error(context.getString(R.string.token_save_failed))
                        return@launch
                    }
                    refreshAppAuth(context)
                    fetchUserProfile(token, showWelcomeToast = true)
                }
                is GitHubAuth.PollResult.Expired -> {
                    GitHubAuth.clearPendingDeviceFlow(context)
                    uiState = GitHubSignInUiState.Error(context.getString(R.string.auth_expired))
                }
                is GitHubAuth.PollResult.AccessDenied -> {
                    GitHubAuth.clearPendingDeviceFlow(context)
                    uiState = GitHubSignInUiState.Error(context.getString(R.string.auth_denied))
                }
                is GitHubAuth.PollResult.Error -> {
                    GitHubAuth.clearPendingDeviceFlow(context)
                    uiState = GitHubSignInUiState.Error(
                        result.message.ifBlank { context.getString(R.string.unknown_error) }
                    )
                }
            }
        }
    }

    fun startDeviceFlow(forceNew: Boolean) {
        jobs.cancelAll()
        if (forceNew) {
            GitHubAuth.clearPendingDeviceFlow(context)
        }
        uiState = GitHubSignInUiState.Loading

        jobs.flowJob = scope.launch {
            try {
                when (val result = GitHubAuth.requestDeviceCodeResult()) {
                    is GitHubAuth.DeviceCodeResult.Success -> {
                        val response = result.response
                        val expiresAt = System.currentTimeMillis() +
                            (response.expiresIn.coerceAtLeast(60) * 1000L)
                        val pending = PendingDeviceFlow(
                            deviceCode = response.deviceCode,
                            userCode = response.userCode,
                            verificationUri = response.verificationUri,
                            intervalSeconds = response.interval.coerceAtLeast(5),
                            expiresAtEpochMs = expiresAt
                        )
                        GitHubAuth.savePendingDeviceFlow(context, pending)
                        resetReason = GitHubAuth.getSessionResetReason(context)
                        uiState = GitHubSignInUiState.Code(pending.userCode, pending.verificationUri)
                        startPolling(pending.deviceCode, pending.intervalSeconds, pending.expiresAtEpochMs)
                    }
                    is GitHubAuth.DeviceCodeResult.Error -> {
                        uiState = GitHubSignInUiState.Error(
                            result.message.ifBlank { context.getString(R.string.failed_to_get_code) }
                        )
                    }
                }
            } catch (e: Exception) {
                uiState = GitHubSignInUiState.Error(
                    e.message ?: context.getString(R.string.unknown_error)
                )
            }
        }
    }

    fun completeExistingSignIn(fetchProfileIfMissing: Boolean, scopeRef: CoroutineScope) {
        jobs.pollingJob?.cancel()
        refreshAppAuth(context)
        uiState = GitHubSignInUiState.SignedIn(GitHubAuth.getUser(context))
        if (fetchProfileIfMissing) {
            val token = GitHubAuth.getToken(context) ?: return
            scopeRef.launch { fetchUserProfile(token, showWelcomeToast = false) }
        }
    }

    LaunchedEffect(Unit) {
        if (GitHubAuth.isSignedIn(context)) {
            completeExistingSignIn(
                fetchProfileIfMissing = GitHubAuth.getUser(context) == null,
                scopeRef = scope
            )
            return@LaunchedEffect
        }

        resetReason = GitHubAuth.getSessionResetReason(context)
        val pending = GitHubAuth.getPendingDeviceFlow(context)
        if (pending != null) {
            uiState = GitHubSignInUiState.Code(pending.userCode, pending.verificationUri)
            startPolling(pending.deviceCode, pending.intervalSeconds, pending.expiresAtEpochMs)
        } else {
            startDeviceFlow(forceNew = false)
        }
    }

    DisposableEffect(Unit) {
        onDispose { jobs.cancelAll() }
    }

    GitHubSignInScreen(
        uiState = uiState,
        resetReason = resetReason,
        onBackClick = onBackClick,
        onCopyCode = { code ->
            if (code.isNotBlank()) {
                copyTextToClipboard(context, code)
                Toast.makeText(context, R.string.code_copied, Toast.LENGTH_SHORT).show()
            }
        },
        onOpenGitHub = { code, url ->
            if (code.isNotBlank()) {
                copyTextToClipboard(context, code)
                Toast.makeText(context, R.string.code_copied_open_hint, Toast.LENGTH_LONG).show()
            }
            if (url.isNotBlank()) {
                context.openExternalUrl(url)
            }
        },
        onNewCodeClick = { startDeviceFlow(forceNew = true) },
        onUseTokenClick = {
            context.showComposeScreenDialog { dismiss ->
                GitHubTokenRoute(
                    onBackClick = dismiss,
                    onTokenChanged = {
                        if (GitHubAuth.isSignedIn(context)) {
                            completeExistingSignIn(fetchProfileIfMissing = true, scopeRef = scope)
                        }
                    }
                )
            }
        },
        onRetryClick = { startDeviceFlow(forceNew = true) },
        onSignOutClick = {
            jobs.cancelAll()
            GitHubAuth.signOut(context)
            refreshAppAuth(context)
            Toast.makeText(context, R.string.signed_out, Toast.LENGTH_SHORT).show()
            resetReason = GitHubAuth.getSessionResetReason(context)
            startDeviceFlow(forceNew = true)
        },
        modifier = modifier
    )
}

@Composable
fun GitHubSignInScreen(
    uiState: GitHubSignInUiState,
    resetReason: SessionResetReason?,
    onBackClick: () -> Unit,
    onCopyCode: (String) -> Unit,
    onOpenGitHub: (code: String, url: String) -> Unit,
    onNewCodeClick: () -> Unit,
    onUseTokenClick: () -> Unit,
    onRetryClick: () -> Unit,
    onSignOutClick: () -> Unit,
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
                    text = stringResource(R.string.github_sign_in),
                    color = colors.onSurface,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    lineHeight = 24.sp
                )
            }

            AnimatedContent(
                targetState = uiState,
                contentKey = { it::class },
                transitionSpec = {
                    val duration = if (reducedMotion) 120 else 220
                    fadeIn(animationSpec = tween(duration)) togetherWith
                        fadeOut(animationSpec = tween(duration))
                },
                label = "githubSignInState",
                modifier = Modifier.fillMaxSize()
            ) { state ->
                when (state) {
                    GitHubSignInUiState.Loading -> LoadingStateContent()
                    is GitHubSignInUiState.Code -> CodeStateContent(
                        userCode = state.userCode,
                        verificationUri = state.verificationUri,
                        resetReason = resetReason,
                        onCopyCode = { onCopyCode(state.userCode) },
                        onNewCodeClick = onNewCodeClick,
                        onOpenGitHub = { onOpenGitHub(state.userCode, state.verificationUri) },
                        onUseTokenClick = onUseTokenClick
                    )
                    is GitHubSignInUiState.SignedIn -> SignedInStateContent(
                        user = state.user,
                        onSignOutClick = onSignOutClick
                    )
                    is GitHubSignInUiState.Error -> ErrorStateContent(
                        message = state.message,
                        onRetryClick = onRetryClick,
                        onUseTokenClick = onUseTokenClick
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadingStateContent() {
    val colors = rememberRepoStoreCardColors()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(
            color = colors.primary,
            modifier = Modifier.size(44.dp),
            strokeWidth = 3.5.dp
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.connecting_to_github),
            color = colors.onSurface,
            fontSize = 15.5.sp
        )
    }
}

@Composable
private fun CodeStateContent(
    userCode: String,
    verificationUri: String,
    resetReason: SessionResetReason?,
    onCopyCode: () -> Unit,
    onNewCodeClick: () -> Unit,
    onOpenGitHub: () -> Unit,
    onUseTokenClick: () -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    val context = LocalContext.current
    val launcherDrawable = remember(context) {
        ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
    }
    val secondaryContainer = colorResource(R.color.md_theme_secondaryContainer)
    val onSecondaryContainer = colorResource(R.color.md_theme_onSecondaryContainer)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (resetReason != null) {
            val noticeTextRes = when (resetReason) {
                SessionResetReason.CORRUPTED_OR_RESTORED -> R.string.reauth_reset_notice_reinstall
                SessionResetReason.TOKEN_REVOKED -> R.string.reauth_reset_notice_revoked
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                shape = RoundedCornerShape(12.dp),
                color = secondaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_warning),
                        contentDescription = null,
                        tint = onSecondaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(noticeTextRes),
                        color = onSecondaryContainer,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.size(64.dp),
            shape = RoundedCornerShape(16.dp),
            color = colors.surfaceContainerLow,
            border = BorderStroke(0.75.dp, colors.outlineVariant)
        ) {
            DrawableBox(
                drawable = launcherDrawable,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.enter_code_on_github),
            color = colors.onSurface,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.25).sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.code_instructions),
            color = colors.onSurfaceVariant,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        val codeShape = RoundedCornerShape(14.dp)
        Surface(
            modifier = Modifier
                .clip(codeShape)
                .applePressableCard(onClick = onCopyCode, scaleDown = 0.96f),
            shape = codeShape,
            color = colors.surfaceContainerLow,
            border = BorderStroke(0.75.dp, colors.outlineVariant)
        ) {
            Text(
                text = userCode,
                color = colors.onSurface,
                fontFamily = FontFamily.Monospace,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 4.sp,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 16.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            TextButton(
                onClick = onCopyCode,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_copy),
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.copy_code),
                    color = colors.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            TextButton(
                onClick = onNewCodeClick,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.get_new_code),
                    color = colors.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = verificationUri,
            color = colors.primary,
            fontSize = 12.5.sp,
            letterSpacing = 0.15.sp
        )

        Spacer(modifier = Modifier.height(20.dp))

        val pillShape = RoundedCornerShape(28.dp)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(pillShape)
                .applePressableCard(onClick = onOpenGitHub, scaleDown = 0.97f),
            shape = pillShape,
            color = colors.primary
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_github_mark),
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.open_github),
                    color = colors.onPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.existing_account_hint),
            color = colors.onSurfaceVariant,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        TextButton(onClick = onUseTokenClick) {
            Text(
                text = stringResource(R.string.use_token_instead),
                color = colors.primary,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.waiting_for_authorization),
            color = colors.onSurfaceVariant,
            fontSize = 12.5.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        CircularProgressIndicator(
            color = colors.primary,
            modifier = Modifier.size(22.dp),
            strokeWidth = 2.5.dp
        )
    }
}

@Composable
private fun SignedInStateContent(
    user: GitHubAuth.GitHubUser?,
    onSignOutClick: () -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    val green = colorResource(R.color.green_500)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val avatarUrl = user?.avatarUrl?.takeIf { it.isNotBlank() }
        Box(modifier = Modifier.size(92.dp)) {
            if (avatarUrl != null) {
                GlideAppIcon(
                    iconUrls = emptyList(),
                    fallbackUrl = avatarUrl,
                    contentDescription = stringResource(R.string.signed_in),
                    size = 88.dp,
                    circleCrop = true,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceVariant)
                        .align(Alignment.Center),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_account),
                        contentDescription = stringResource(R.string.signed_in),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(48.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .align(Alignment.BottomEnd),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check_circle),
                    contentDescription = null,
                    tint = green,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.signed_in_successfully),
            color = colors.onSurface,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(12.dp))

        val displayName = user?.name?.takeIf { it.isNotBlank() }
            ?: user?.login
            ?: stringResource(R.string.signed_in)
        Text(
            text = displayName,
            color = colors.onSurface,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )

        if (user != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.user_handle, user.login),
                color = colors.primary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = stringResource(R.string.rate_limit_increased),
            color = colors.onSurfaceVariant,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(28.dp))

        OutlinedButton(
            onClick = onSignOutClick,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, colors.outline),
            modifier = Modifier.height(48.dp)
        ) {
            Text(
                text = stringResource(R.string.sign_out),
                color = colors.onSurface,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ErrorStateContent(
    message: String,
    onRetryClick: () -> Unit,
    onUseTokenClick: () -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    val red = colorResource(R.color.red_500)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_error),
            contentDescription = null,
            tint = red,
            modifier = Modifier.size(64.dp)
        )

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.something_went_wrong),
            color = colors.onSurface,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = message,
            color = colors.onSurfaceVariant,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onRetryClick,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primary,
                contentColor = colors.onPrimary
            ),
            modifier = Modifier.height(48.dp)
        ) {
            Text(
                text = stringResource(R.string.retry),
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = onUseTokenClick,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, colors.outline),
            modifier = Modifier.height(48.dp)
        ) {
            Text(
                text = stringResource(R.string.use_token_instead),
                color = colors.onSurface,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

private class SignInJobHolder {
    var pollingJob: Job? = null
    var flowJob: Job? = null

    fun cancelAll() {
        pollingJob?.cancel()
        flowJob?.cancel()
    }
}

private fun refreshAppAuth(context: Context) {
    val app = context.applicationContext as? RepoStoreApp
    if (app != null) {
        app.refreshAuth()
    } else {
        RetrofitClient.refreshAuth()
    }
}

private fun copyTextToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("GitHub Code", text))
}
