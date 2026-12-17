package com.samyak.repostore.ui.screens

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.samyak.repostore.R
import com.samyak.repostore.ui.cards.applePressableCard
import com.samyak.repostore.ui.cards.rememberReducedMotion
import com.samyak.repostore.ui.cards.showComposeScreenDialog

internal fun Context.openScreenshotViewerScreen(
    screenshots: List<String>,
    initialPosition: Int
) {
    if (screenshots.isEmpty()) return
    showComposeScreenDialog { dismiss ->
        ScreenshotViewerScreen(
            screenshots = screenshots,
            initialPosition = initialPosition,
            onCloseClick = dismiss
        )
    }
}

@Composable
fun ScreenshotViewerScreen(
    screenshots: List<String>,
    initialPosition: Int,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (screenshots.isEmpty()) return

    val pagerState = rememberPagerState(
        initialPage = initialPosition.coerceIn(0, screenshots.lastIndex),
        pageCount = { screenshots.size }
    )
    var chromeVisible by remember { mutableStateOf(true) }
    val reducedMotion = rememberReducedMotion()
    val fadeDuration = if (reducedMotion) 100 else 200

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color.Black
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                ScreenshotPage(
                    imageUrl = screenshots[page],
                    onTap = { chromeVisible = !chromeVisible }
                )
            }

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(fadeDuration)),
                exit = fadeOut(tween(fadeDuration)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .applePressableCard(onClick = onCloseClick, scaleDown = 0.92f),
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.45f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.back),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(fadeDuration)),
                exit = fadeOut(tween(fadeDuration)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.6f),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Text(
                        text = stringResource(
                            R.string.page_indicator,
                            pagerState.currentPage + 1,
                            screenshots.size
                        ),
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ScreenshotPage(
    imageUrl: String,
    onTap: () -> Unit
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val errorPlaceholder = remember(appContext) {
        ContextCompat.getDrawable(appContext, R.drawable.bg_screenshot_placeholder)
    }
    var drawable by remember(imageUrl) { mutableStateOf<Drawable?>(null) }
    var isLoading by remember(imageUrl) { mutableStateOf(true) }
    val screenshotDesc = stringResource(R.string.screenshot)
    val interactionSource = remember { MutableInteractionSource() }

    DisposableEffect(appContext, imageUrl) {
        val glide = Glide.with(appContext)
        isLoading = true
        val target = object : CustomTarget<Drawable>() {
            override fun onResourceReady(resource: Drawable, transition: Transition<in Drawable>?) {
                drawable = resource
                isLoading = false
            }

            override fun onLoadCleared(placeholderDrawable: Drawable?) {
                drawable = null
            }

            override fun onLoadFailed(errorDrawable: Drawable?) {
                drawable = errorDrawable ?: errorPlaceholder
                isLoading = false
            }
        }

        glide
            .load(imageUrl)
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .error(R.drawable.bg_screenshot_placeholder)
            .into(target)

        onDispose { glide.clear(target) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .semantics { contentDescription = screenshotDesc }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onTap
            ),
        contentAlignment = Alignment.Center
    ) {
        FitCenterDrawableImage(
            drawable = drawable ?: errorPlaceholder,
            modifier = Modifier.fillMaxSize()
        )
        if (isLoading) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.size(36.dp),
                strokeWidth = 3.dp
            )
        }
    }
}
