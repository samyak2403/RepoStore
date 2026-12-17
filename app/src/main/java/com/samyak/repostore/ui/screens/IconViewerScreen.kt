package com.samyak.repostore.ui.screens

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.samyak.repostore.R
import com.samyak.repostore.ui.cards.applePressableCard
import com.samyak.repostore.ui.cards.showComposeScreenDialog

internal fun Context.openIconViewerScreen(
    iconUrls: List<String>,
    fallbackUrl: String,
    appName: String
) {
    if (fallbackUrl.isEmpty()) return
    showComposeScreenDialog { dismiss ->
        IconViewerScreen(
            iconUrls = iconUrls,
            fallbackUrl = fallbackUrl,
            appName = appName,
            onCloseClick = dismiss
        )
    }
}

@Composable
fun IconViewerScreen(
    iconUrls: List<String>,
    fallbackUrl: String,
    appName: String,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val placeholder = remember(appContext) {
        ContextCompat.getDrawable(appContext, R.drawable.ic_app_placeholder)
    }
    var drawable by remember(iconUrls, fallbackUrl) { mutableStateOf(placeholder) }

    DisposableEffect(appContext, iconUrls, fallbackUrl) {
        val glide = Glide.with(appContext)
        val target = object : CustomTarget<Drawable>() {
            override fun onResourceReady(resource: Drawable, transition: Transition<in Drawable>?) {
                drawable = resource
            }

            override fun onLoadCleared(placeholderDrawable: Drawable?) {
                drawable = placeholderDrawable ?: placeholder
            }

            override fun onLoadFailed(errorDrawable: Drawable?) {
                drawable = errorDrawable ?: placeholder
            }
        }

        val avatarRequest = glide
            .load(fallbackUrl)
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .placeholder(R.drawable.ic_app_placeholder)
            .error(R.drawable.ic_app_placeholder)

        val finalRequest = if (iconUrls.isEmpty()) {
            avatarRequest
        } else {
            var chain = avatarRequest
            iconUrls.reversed().forEach { url ->
                chain = glide
                    .load(url)
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .timeout(3000)
                    .error(chain)
            }
            chain.thumbnail(
                glide.load(fallbackUrl).diskCacheStrategy(DiskCacheStrategy.ALL)
            )
        }

        finalRequest.into(target)
        onDispose { glide.clear(target) }
    }

    val iconDescription = stringResource(R.string.app_icon)

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color.Black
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
                        .applePressableCard(onClick = onCloseClick, scaleDown = 0.92f),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.back),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Text(
                    text = appName,
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp)
                    .semantics { contentDescription = iconDescription },
                contentAlignment = Alignment.Center
            ) {
                FitCenterDrawableImage(
                    drawable = drawable ?: placeholder,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
internal fun FitCenterDrawableImage(
    drawable: Drawable?,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val d = drawable ?: return@Canvas
        val canvasW = size.width.toInt().coerceAtLeast(1)
        val canvasH = size.height.toInt().coerceAtLeast(1)
        val intrinsicW = d.intrinsicWidth
        val intrinsicH = d.intrinsicHeight

        drawIntoCanvas { canvas ->
            if (intrinsicW > 0 && intrinsicH > 0) {
                val scale = minOf(
                    canvasW.toFloat() / intrinsicW,
                    canvasH.toFloat() / intrinsicH
                )
                val targetW = (intrinsicW * scale).toInt().coerceAtLeast(1)
                val targetH = (intrinsicH * scale).toInt().coerceAtLeast(1)
                val left = (canvasW - targetW) / 2
                val top = (canvasH - targetH) / 2
                d.setBounds(left, top, left + targetW, top + targetH)
            } else {
                d.setBounds(0, 0, canvasW, canvasH)
            }
            d.draw(canvas.nativeCanvas)
        }
    }
}
