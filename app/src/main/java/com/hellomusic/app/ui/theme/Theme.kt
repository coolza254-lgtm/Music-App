package com.hellomusic.app.ui.theme

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val HelloMusicDarkScheme = darkColorScheme(
    primary = Color(0xFFB8A1FF),
    onPrimary = Color(0xFF1A1033),
    primaryContainer = Color(0xFF332659),
    onPrimaryContainer = Color(0xFFE8DEFF),
    secondary = Color(0xFF8BE9FD),
    onSecondary = Color(0xFF0A2429),
    background = Color(0xFF0E0E13),
    onBackground = Color(0xFFF3F3F7),
    surface = Color(0xFF15151D),
    onSurface = Color(0xFFF3F3F7),
    surfaceVariant = Color(0xFF1F1F2B),
    onSurfaceVariant = Color(0xFFA6A6B8),
    outline = Color(0xFF343447),
    error = Color(0xFFFF6B81)
)

private val HelloMusicTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun HelloMusicTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HelloMusicDarkScheme,
        typography = HelloMusicTypography,
        content = content
    )
}

data class DynamicArtworkColors(
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val accent: Color,
    val miniPlayerTint: Color
)

@Composable
fun rememberDynamicArtworkColors(
    artModel: Any?,
    refreshKey: Long = 0L
): DynamicArtworkColors {
    val context = LocalContext.current
    val defaultTop = Color(0xFF231D38)
    val defaultBottom = Color(0xFF0E0E13)
    val defaultAccent = Color(0xFFB8A1FF)

    var targetTop by remember { mutableStateOf(defaultTop) }
    var targetAccent by remember { mutableStateOf(defaultAccent) }

    LaunchedEffect(artModel, refreshKey) {
        if (artModel == null) {
            targetTop = defaultTop
            targetAccent = defaultAccent
            return@LaunchedEffect
        }

        val extracted = withContext(Dispatchers.IO) {
            try {
                val loader = ImageLoader(context)
                val request = ImageRequest.Builder(context)
                    .data(artModel)
                    .size(160)
                    .allowHardware(false)
                    .build()
                val result = loader.execute(request)
                val bitmap = (result as? SuccessResult)?.drawable
                    ?.let { it as? BitmapDrawable }
                    ?.bitmap
                    ?: return@withContext null

                val palette = Palette.from(bitmap).generate()
                val darkColorInt = palette.darkVibrantSwatch?.rgb
                    ?: palette.darkMutedSwatch?.rgb
                    ?: palette.dominantSwatch?.rgb
                val accentColorInt = palette.lightVibrantSwatch?.rgb
                    ?: palette.vibrantSwatch?.rgb
                    ?: palette.dominantSwatch?.rgb

                val top = darkColorInt?.let { lerp(Color(it), Color(0xFF0E0E13), 0.35f) } ?: defaultTop
                val accent = accentColorInt?.let { lerp(Color(it), Color.White, 0.25f) } ?: defaultAccent
                top to accent
            } catch (_: Exception) {
                null
            }
        }

        if (extracted != null) {
            targetTop = extracted.first
            targetAccent = extracted.second
        } else {
            targetTop = defaultTop
            targetAccent = defaultAccent
        }
    }

    val animatedTop by animateColorAsState(
        targetValue = targetTop,
        animationSpec = tween(durationMillis = 650),
        label = "dynamicBgTop"
    )
    val animatedAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 650),
        label = "dynamicAccent"
    )
    val miniTint = lerp(animatedTop, Color(0xFF191924), 0.45f)

    return DynamicArtworkColors(
        backgroundTop = animatedTop,
        backgroundBottom = defaultBottom,
        accent = animatedAccent,
        miniPlayerTint = miniTint
    )
}
