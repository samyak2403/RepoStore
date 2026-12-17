package com.samyak.repostore.ui.cards

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.provider.Settings
import android.view.ViewGroup
import androidx.activity.ComponentDialog
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.samyak.repostore.R
import com.samyak.repostore.data.model.AppItem
import com.samyak.repostore.data.model.AppTag
import com.samyak.repostore.data.model.GitHubRepo
import com.samyak.repostore.ui.adapter.CardGradient
import com.samyak.repostore.util.AppNameFetcher
import com.samyak.repostore.util.appNameCache
import java.text.NumberFormat
import java.util.Locale

@Immutable
internal data class RepoStoreCardColors(
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceContainerLow: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val outlineVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val error: Color,
    val developerName: Color,
    val starYellow: Color,
    val tagNew: Color,
    val tagUpdated: Color,
    val tagArchived: Color,
    val chipBackground: Color
)

@Composable
internal fun rememberRepoStoreCardColors(): RepoStoreCardColors {
    return RepoStoreCardColors(
        surface = colorResource(R.color.md_theme_surface),
        surfaceVariant = colorResource(R.color.md_theme_surfaceVariant),
        surfaceContainerLow = colorResource(R.color.md_theme_surfaceContainerLow),
        onSurface = colorResource(R.color.md_theme_onSurface),
        onSurfaceVariant = colorResource(R.color.md_theme_onSurfaceVariant),
        outline = colorResource(R.color.md_theme_outline),
        outlineVariant = colorResource(R.color.md_theme_outlineVariant),
        primary = colorResource(R.color.md_theme_primary),
        onPrimary = colorResource(R.color.md_theme_onPrimary),
        error = colorResource(R.color.md_theme_error),
        developerName = colorResource(R.color.developer_name_color),
        starYellow = colorResource(R.color.star_yellow),
        tagNew = colorResource(R.color.tag_new),
        tagUpdated = colorResource(R.color.tag_updated),
        tagArchived = colorResource(R.color.tag_archived),
        chipBackground = colorResource(R.color.chip_background)
    )
}

@Composable
internal fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * Applies Apple-style immediate touch-down feedback with a critically damped
 * spring (`dampingRatio = 1.0`, crisp ~0.3s response) and respects reduced motion.
 */
@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.applePressableCard(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    scaleDown: Float = 0.975f,
    rippleColor: Color = Color.Unspecified
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reducedMotion = rememberReducedMotion()

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !reducedMotion) scaleDown else 1f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 550f
            )
        },
        label = "appleCardPressScale"
    )

    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = ripple(color = rippleColor),
            onClick = onClick,
            onLongClick = onLongClick
        )
    } else {
        Modifier.clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = ripple(color = rippleColor),
            onClick = onClick
        )
    }

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(clickModifier)
}

/**
 * Resolves the real app name using the shared [appNameCache] and [AppNameFetcher],
 * defaulting immediately to [repo.name].
 */
@Composable
internal fun rememberRealAppName(repo: GitHubRepo): String {
    val cached = appNameCache.get(repo.fullName)
    val state by produceState(initialValue = cached ?: repo.name, key1 = repo.fullName) {
        val hit = appNameCache.get(repo.fullName)
        if (hit != null) {
            value = hit
            return@produceState
        }
        value = repo.name
        val resolved = AppNameFetcher.fetchRealName(repo)
        if (resolved != null) {
            appNameCache.put(repo.fullName, resolved)
            value = resolved
        }
    }
    return state
}

@Composable
internal fun rememberRealAppName(
    fullName: String,
    owner: String,
    name: String,
    language: String?
): String {
    val cached = appNameCache.get(fullName)
    val state by produceState(initialValue = cached ?: name, key1 = fullName) {
        val hit = appNameCache.get(fullName)
        if (hit != null) {
            value = hit
            return@produceState
        }
        value = name
        val resolved = AppNameFetcher.fetchRealName(owner, name, "main", language)
        if (resolved != null) {
            appNameCache.put(fullName, resolved)
            value = resolved
        }
    }
    return state
}

/**
 * Loads an icon via Glide (preserving the fallback chain and disk caching) or from
 * [installedPackageName], drawing the resulting [Drawable] crisply onto Compose Canvas.
 */
@Composable
internal fun GlideAppIcon(
    iconUrls: List<String>,
    fallbackUrl: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    shape: Shape = RoundedCornerShape(14.dp),
    borderStroke: BorderStroke? = null,
    circleCrop: Boolean = false,
    installedPackageName: String? = null
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val placeholder = remember(appContext) {
        ContextCompat.getDrawable(appContext, R.drawable.ic_app_placeholder)
    }

    var drawable by remember(iconUrls, fallbackUrl, installedPackageName, circleCrop) {
        mutableStateOf(
            installedPackageName?.let { pkg ->
                try {
                    appContext.packageManager.getApplicationIcon(pkg)
                } catch (_: PackageManager.NameNotFoundException) {
                    placeholder
                } catch (_: Exception) {
                    placeholder
                }
            } ?: placeholder
        )
    }

    if (installedPackageName == null) {
        DisposableEffect(appContext, iconUrls, fallbackUrl, circleCrop) {
            val glide = Glide.with(appContext)
            val target = object : CustomTarget<Drawable>() {
                override fun onResourceReady(
                    resource: Drawable,
                    transition: Transition<in Drawable>?
                ) {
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
                .let { if (circleCrop) it.circleCrop() else it }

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
                        .let { if (circleCrop) it.circleCrop() else it }
                }
                chain.thumbnail(
                    glide
                        .load(fallbackUrl)
                        .diskCacheStrategy(DiskCacheStrategy.ALL)
                        .let { if (circleCrop) it.circleCrop() else it }
                )
            }

            finalRequest.into(target)

            onDispose {
                glide.clear(target)
            }
        }
    }

    val finalShape = if (circleCrop) CircleShape else shape

    Box(
        modifier = modifier
            .size(size)
            .clip(finalShape)
            .then(
                if (borderStroke != null) {
                    Modifier.border(borderStroke, finalShape)
                } else {
                    Modifier
                }
            )
    ) {
        DrawableBox(
            drawable = drawable ?: placeholder,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
internal fun GlideSingleImageBox(
    imageUrl: String,
    placeholderResId: Int,
    modifier: Modifier = Modifier,
    centerCrop: Boolean = true
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val placeholder = remember(appContext, placeholderResId) {
        ContextCompat.getDrawable(appContext, placeholderResId)
    }
    var drawable by remember(imageUrl, placeholderResId) { mutableStateOf<Drawable?>(null) }

    DisposableEffect(appContext, imageUrl, placeholderResId) {
        val glide = Glide.with(appContext)
        val target = object : CustomTarget<Drawable>() {
            override fun onResourceReady(
                resource: Drawable,
                transition: Transition<in Drawable>?
            ) {
                drawable = resource
            }

            override fun onLoadCleared(placeholderDrawable: Drawable?) {
                drawable = null
            }

            override fun onLoadFailed(errorDrawable: Drawable?) {
                drawable = null
            }
        }

        glide
            .load(imageUrl)
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .into(target)

        onDispose {
            glide.clear(target)
        }
    }

    val reducedMotion = rememberReducedMotion()
    val imageAlpha by animateFloatAsState(
        targetValue = if (drawable != null) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 400f)
        },
        label = "glideSingleImageAlpha"
    )

    Box(modifier = modifier) {
        DrawableBox(
            drawable = placeholder,
            centerCrop = centerCrop,
            modifier = Modifier.fillMaxSize()
        )
        if (drawable != null) {
            DrawableBox(
                drawable = drawable,
                centerCrop = centerCrop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = imageAlpha }
            )
        }
    }
}

@Composable
internal fun DrawableBox(
    drawable: Drawable?,
    modifier: Modifier = Modifier,
    centerCrop: Boolean = false
) {
    Canvas(modifier = modifier) {
        val d = drawable ?: return@Canvas
        drawIntoCanvas { canvas ->
            val width = size.width.toInt().coerceAtLeast(1)
            val height = size.height.toInt().coerceAtLeast(1)
            if (centerCrop && d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                val scale = maxOf(
                    width.toFloat() / d.intrinsicWidth,
                    height.toFloat() / d.intrinsicHeight
                )
                val scaledW = (d.intrinsicWidth * scale).toInt()
                val scaledH = (d.intrinsicHeight * scale).toInt()
                val left = (width - scaledW) / 2
                val top = (height - scaledH) / 2
                d.setBounds(left, top, left + scaledW, top + scaledH)
            } else {
                d.setBounds(0, 0, width, height)
            }
            d.draw(canvas.nativeCanvas)
        }
    }
}

/**
 * Shared hero card background for Featured and Trending cards:
 * luminous 3-stop diagonal gradient + right-edge concentric circles when no banner
 * has loaded, smoothly transitioning to the loaded repository banner image.
 */
@Composable
internal fun HeroCardBackground(
    position: Int,
    bannerUrls: List<String>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val reducedMotion = rememberReducedMotion()
    var bannerDrawable by remember(bannerUrls) { mutableStateOf<Drawable?>(null) }

    val candidates = remember(bannerUrls) { bannerUrls.take(10) }

    DisposableEffect(appContext, candidates) {
        if (candidates.isEmpty()) {
            bannerDrawable = null
            return@DisposableEffect onDispose {}
        }

        val glide = Glide.with(appContext)
        val target = object : CustomTarget<Drawable>() {
            override fun onResourceReady(
                resource: Drawable,
                transition: Transition<in Drawable>?
            ) {
                bannerDrawable = resource
            }

            override fun onLoadCleared(placeholder: Drawable?) {
                bannerDrawable = null
            }

            override fun onLoadFailed(errorDrawable: Drawable?) {
                bannerDrawable = null
            }
        }

        var chain = glide
            .load(candidates.last())
            .diskCacheStrategy(DiskCacheStrategy.ALL)
        for (i in candidates.size - 2 downTo 0) {
            chain = glide
                .load(candidates[i])
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .error(chain)
        }
        chain.into(target)

        onDispose {
            glide.clear(target)
        }
    }

    val hasBanner = bannerDrawable != null
    val bannerAlpha by animateFloatAsState(
        targetValue = if (hasBanner) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 400f)
        },
        label = "heroBannerAlpha"
    )
    val overlayAlpha by animateFloatAsState(
        targetValue = if (hasBanner) 1f else CardGradient.GRADIENT_OVERLAY_ALPHA,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 400f)
        },
        label = "heroScrimAlpha"
    )

    val shade = remember(position) { CardGradient.shadeForPosition(position) }
    val circleTintColor = remember(shade) { Color(CardGradient.circleTintForEndColor(shade.endColor)) }
    val gradientColors = remember(shade) {
        listOf(Color(shade.startColor), Color(shade.centerColor), Color(shade.endColor))
    }

    Box(modifier = modifier) {
        // 3-stop diagonal BL -> TR gradient fallback + concentric decorative circles
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = gradientColors,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, 0f)
                )
            )

            // Concentric circles anchored 32.dp in from the right edge, matching bg_card_circle_decor
            val center = Offset(x = size.width - 32.dp.toPx(), y = size.height / 2f)
            drawCircle(
                color = circleTintColor.copy(alpha = 0.13f),
                radius = 120.dp.toPx(),
                center = center
            )
            drawCircle(
                color = circleTintColor.copy(alpha = 0.20f),
                radius = 84.dp.toPx(),
                center = center
            )
            drawCircle(
                color = circleTintColor.copy(alpha = 0.28f),
                radius = 48.dp.toPx(),
                center = center
            )
        }

        // Loaded repository banner
        if (bannerDrawable != null) {
            DrawableBox(
                drawable = bannerDrawable,
                centerCrop = true,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = bannerAlpha }
            )
        }

        // Bottom-up readability scrim (matching bg_featured_overlay)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = overlayAlpha }
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.5f to Color(0x33000000),
                        1.0f to Color(0x99000000)
                    )
                )
        )
    }
}

internal fun buildHeroBannerUrls(
    owner: String,
    repoName: String,
    branch: String,
    includeScreenshotNames: Boolean
): List<String> {
    val folders = listOf(
        "screenshots", "screenshot", "images", "image", "assets",
        "art", "media", "pics", "pictures", "img",
        "fastlane/metadata/android/en-US/images"
    )
    val bannerNames = buildList {
        addAll(
            listOf(
                "banner.png", "banner.jpg", "banner.jpeg", "banner.webp",
                "feature.png", "feature.jpg", "feature_graphic.png", "feature_graphic.jpg",
                "header.png", "header.jpg", "cover.png", "cover.jpg"
            )
        )
        if (includeScreenshotNames) {
            addAll(
                listOf(
                    "1.png", "1.jpg", "01.png", "01.jpg",
                    "screenshot1.png", "screenshot1.jpg", "screenshot_1.png", "screenshot_1.jpg"
                )
            )
        }
    }

    val urls = ArrayList<String>(10)
    for (folder in folders) {
        for (name in bannerNames) {
            urls.add("https://raw.githubusercontent.com/$owner/$repoName/$branch/$folder/$name")
            if (urls.size >= 10) return urls
        }
    }
    for (name in bannerNames) {
        urls.add("https://raw.githubusercontent.com/$owner/$repoName/$branch/$name")
        if (urls.size >= 10) return urls
    }
    return urls
}

@Composable
internal fun AppTagPill(
    tag: AppTag?,
    colors: RepoStoreCardColors,
    frosted: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (tag == null) return

    val (label, bgColor) = when (tag) {
        AppTag.NEW -> stringResource(R.string.tag_new) to colors.tagNew
        AppTag.UPDATED -> stringResource(R.string.tag_updated) to colors.tagUpdated
        AppTag.ARCHIVED -> stringResource(R.string.tag_archived) to colors.tagArchived
    }

    val containerColor = if (frosted) bgColor.copy(alpha = 0.88f) else bgColor
    val border = if (frosted) BorderStroke(0.5.dp, Color.White.copy(alpha = 0.28f)) else null

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = border
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.25.sp,
            lineHeight = 14.sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
internal fun StarMetaLabel(
    starsText: String,
    textColor: Color,
    starTint: Color,
    starSize: Dp = 12.dp,
    fontSize: Int = 12,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = starsText,
            color = textColor,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.15.sp,
            maxLines = 1
        )
        Icon(
            painter = painterResource(R.drawable.ic_star),
            contentDescription = stringResource(R.string.stars),
            tint = starTint,
            modifier = Modifier.size(starSize)
        )
    }
}

@Composable
internal fun MetaDot(color: Color, modifier: Modifier = Modifier) {
    Spacer(modifier = Modifier.width(8.dp))
    Box(
        modifier = modifier
            .size(3.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.55f))
    )
    Spacer(modifier = Modifier.width(8.dp))
}

internal fun formatCompactCount(number: Int, groupUnderThousand: Boolean = false): String {
    return when {
        number >= 1_000_000 -> String.format(Locale.US, "%.1fM", number / 1_000_000.0)
        number >= 1_000 -> String.format(Locale.US, "%.1fK", number / 1_000.0)
        groupUnderThousand -> NumberFormat.getInstance(Locale.US).format(number)
        else -> number.toString()
    }
}

@Composable
internal fun HeroAppCard(
    item: AppItem,
    position: Int,
    includeScreenshotNames: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val repo = item.repo
    val appName = rememberRealAppName(repo)
    val starsText = remember(repo.stars) { formatCompactCount(repo.stars) }
    val bannerUrls = remember(repo.owner.login, repo.name, repo.defaultBranch, includeScreenshotNames) {
        buildHeroBannerUrls(
            owner = repo.owner.login,
            repoName = repo.name,
            branch = repo.defaultBranch ?: "main",
            includeScreenshotNames = includeScreenshotNames
        )
    }
    val shape = RoundedCornerShape(20.dp)
    val textShadow = remember {
        Shadow(color = Color(0x33000000), offset = Offset(0f, 2f), blurRadius = 6f)
    }

    Surface(
        modifier = modifier
            .clip(shape)
            .applePressableCard(onClick = onClick, scaleDown = 0.975f, rippleColor = Color.White),
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(0.75.dp, colors.outlineVariant.copy(alpha = 0.7f))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            HeroCardBackground(
                position = position,
                bannerUrls = bannerUrls,
                modifier = Modifier.fillMaxSize()
            )

            if (item.tag != null) {
                AppTagPill(
                    tag = item.tag,
                    colors = colors,
                    frosted = true,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                GlideAppIcon(
                    iconUrls = item.iconUrls,
                    fallbackUrl = repo.owner.avatarUrl,
                    contentDescription = appName,
                    size = 64.dp,
                    shape = RoundedCornerShape(16.dp),
                    borderStroke = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.25f))
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = appName,
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.3).sp,
                            lineHeight = 21.sp,
                            shadow = textShadow
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = repo.owner.login,
                        style = TextStyle(
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 16.sp,
                            shadow = textShadow
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StarMetaLabel(
                            starsText = starsText,
                            textColor = Color.White,
                            starTint = colors.starYellow,
                            starSize = 12.dp,
                            fontSize = 11
                        )

                        MetaDot(color = Color.White)

                        Text(
                            text = repo.language ?: "Code",
                            style = TextStyle(
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.15.sp,
                                shadow = textShadow
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

internal fun Context.showComposeScreenDialog(
    content: @Composable (dismiss: () -> Unit) -> Unit
) {
    val dialog = ComponentDialog(this, R.style.Theme_RepoStore)
    dialog.window?.let { win ->
        WindowCompat.setDecorFitsSystemWindows(win, false)
        win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }
    val composeView = ComposeView(this).apply {
        setViewTreeLifecycleOwner(dialog)
        setViewTreeSavedStateRegistryOwner(dialog)
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            content { dialog.dismiss() }
        }
    }
    dialog.setContentView(composeView)
    dialog.show()
}
