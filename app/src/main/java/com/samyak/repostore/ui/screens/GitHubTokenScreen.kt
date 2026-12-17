package com.samyak.repostore.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samyak.repostore.R
import com.samyak.repostore.RepoStoreApp
import com.samyak.repostore.data.api.RetrofitClient
import com.samyak.repostore.data.auth.GitHubAuth
import com.samyak.repostore.ui.cards.applePressableCard
import com.samyak.repostore.ui.cards.rememberRepoStoreCardColors
import com.samyak.repostore.util.openExternalUrl

private const val GITHUB_TOKENS_URL = "https://github.com/settings/tokens/new"

@Composable
fun GitHubTokenRoute(
    onBackClick: () -> Unit,
    onTokenChanged: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var tokenInput by remember(context) {
        val current = GitHubAuth.getToken(context)
        val masked = if (current != null && current.length > 8) {
            "${current.take(4)}****${current.takeLast(4)}"
        } else {
            ""
        }
        mutableStateOf(masked)
    }
    var tokenError by remember { mutableStateOf<String?>(null) }
    var tokenVisible by remember { mutableStateOf(false) }

    GitHubTokenScreen(
        tokenInput = tokenInput,
        tokenError = tokenError,
        tokenVisible = tokenVisible,
        onBackClick = onBackClick,
        onTokenInputChange = { updated ->
            tokenInput = updated
            if (tokenError != null) tokenError = null
        },
        onToggleVisibility = { tokenVisible = !tokenVisible },
        onSaveClick = {
            val trimmed = tokenInput.trim()
            if (trimmed.isEmpty()) {
                clearStoredToken(context)
                Toast.makeText(context, R.string.token_removed, Toast.LENGTH_SHORT).show()
                onTokenChanged()
                onBackClick()
                return@GitHubTokenScreen
            }

            if (trimmed.any { it.isWhitespace() } || trimmed.contains("****")) {
                val invalidMsg = context.getString(R.string.invalid_token_format)
                tokenError = invalidMsg
                Toast.makeText(context, invalidMsg, Toast.LENGTH_SHORT).show()
                return@GitHubTokenScreen
            }

            if (GitHubAuth.saveToken(context, trimmed)) {
                refreshTokenAuth(context)
                Toast.makeText(context, R.string.token_saved, Toast.LENGTH_SHORT).show()
                onTokenChanged()
                onBackClick()
            } else {
                Toast.makeText(context, R.string.token_save_failed, Toast.LENGTH_SHORT).show()
            }
        },
        onClearClick = {
            tokenInput = ""
            tokenError = null
            clearStoredToken(context)
            Toast.makeText(context, R.string.token_removed, Toast.LENGTH_SHORT).show()
            onTokenChanged()
        },
        onCreateTokenClick = { context.openExternalUrl(GITHUB_TOKENS_URL) },
        modifier = modifier
    )
}

@Composable
fun GitHubTokenScreen(
    tokenInput: String,
    tokenError: String?,
    tokenVisible: Boolean,
    onBackClick: () -> Unit,
    onTokenInputChange: (String) -> Unit,
    onToggleVisibility: () -> Unit,
    onSaveClick: () -> Unit,
    onClearClick: () -> Unit,
    onCreateTokenClick: () -> Unit,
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
                    text = stringResource(R.string.github_token),
                    color = colors.onSurface,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    lineHeight = 24.sp
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.github_token_desc),
                    color = colors.onSurfaceVariant,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = onTokenInputChange,
                    singleLine = true,
                    isError = tokenError != null,
                    supportingText = tokenError?.let { errorMsg ->
                        { Text(text = errorMsg, color = colors.error, fontSize = 12.sp) }
                    },
                    label = { Text(stringResource(R.string.enter_token)) },
                    visualTransformation = if (tokenVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = if (tokenInput.isNotEmpty()) {
                        {
                            TextButton(onClick = onToggleVisibility) {
                                Text(
                                    text = if (tokenVisible) "Hide" else "Show",
                                    color = colors.primary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    } else {
                        null
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.outline,
                        focusedLabelColor = colors.primary,
                        unfocusedLabelColor = colors.onSurfaceVariant,
                        focusedTextColor = colors.onSurface,
                        unfocusedTextColor = colors.onSurface,
                        errorBorderColor = colors.error,
                        errorLabelColor = colors.error
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

                val saveShape = RoundedCornerShape(26.dp)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(saveShape)
                        .applePressableCard(onClick = onSaveClick, scaleDown = 0.97f),
                    shape = saveShape,
                    color = colors.primary
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.save_token),
                            color = colors.onPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onClearClick,
                    shape = RoundedCornerShape(26.dp),
                    border = BorderStroke(1.dp, colors.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.clear_token),
                        color = colors.onSurface,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(
                    onClick = onCreateTokenClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_github_mark),
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.create_token_on_github),
                            color = colors.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceContainerLow,
                    border = BorderStroke(0.75.dp, colors.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.how_to_create_token),
                            color = colors.onSurface,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = stringResource(R.string.token_instructions),
                            color = colors.onSurfaceVariant,
                            fontSize = 12.5.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
            }
        }
    }
}

private fun clearStoredToken(context: Context) {
    val app = context.applicationContext as? RepoStoreApp
    if (app != null) {
        app.setGitHubToken(null)
    } else {
        GitHubAuth.signOut(context)
        RetrofitClient.refreshAuth()
    }
}

private fun refreshTokenAuth(context: Context) {
    val app = context.applicationContext as? RepoStoreApp
    if (app != null) {
        app.refreshAuth()
    } else {
        RetrofitClient.refreshAuth()
    }
}
