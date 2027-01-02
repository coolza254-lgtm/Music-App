package com.hellomusic.app.ui.theme

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object EditorialColors {
    // Apple Music Crisp Light palette (kept under EditorialColors token names for clean compatibility)
    val Paper = Color(0xFFFFFFFF)
    val CardWhite = Color(0xFFFFFFFF)
    val NavSurface = Color(0xFAFCFCFE)
    val Stone = Color(0xFFF2F2F7)
    val Hairline = Color(0xFFE5E5EA)
    val Charcoal = Color(0xFF1C1C1E)
    val MutedGray = Color(0xFF6E6E73)
    val SoftGray = Color(0xFF8E8E93)
    val Terracotta = Color(0xFFFA2D48) // Apple Music Signature Rose Red
    val TerracottaSoft = Color(0xFFFFEBEF)
    val ErrorRed = Color(0xFFFF3B30)
    val WarmHaloDefault = Color(0xFFF2F2F7)
}

private val HelloMusicLightScheme = lightColorScheme(
    primary = EditorialColors.Terracotta,
    onPrimary = Color.White,
    primaryContainer = EditorialColors.TerracottaSoft,
    onPrimaryContainer = Color(0xFF8A1024),
    secondary = EditorialColors.Charcoal,
    onSecondary = Color.White,
    secondaryContainer = EditorialColors.Stone,
    onSecondaryContainer = EditorialColors.Charcoal,
    background = EditorialColors.Paper,
    onBackground = EditorialColors.Charcoal,
    surface = EditorialColors.CardWhite,
    onSurface = EditorialColors.Charcoal,
    surfaceVariant = EditorialColors.Stone,
    onSurfaceVariant = EditorialColors.MutedGray,
    outline = EditorialColors.Hairline,
    error = EditorialColors.ErrorRed
)

private val HelloMusicTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.7).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.15).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun HelloMusicTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HelloMusicLightScheme,
        typography = HelloMusicTypography,
        content = content
    )
}

data class DynamicArtworkColors(
    val haloColor: Color,
    val accent: Color,
    val miniPlayerBg: Color
)

@Composable
fun rememberDynamicArtworkColors(
    artModel: Any?,
    refreshKey: Long = 0L
): DynamicArtworkColors {
    val context = LocalContext.current
    val defaultHalo = EditorialColors.WarmHaloDefault
    val defaultAccent = EditorialColors.Terracotta

    var targetHalo by remember { mutableStateOf(defaultHalo) }
    var targetAccent by remember { mutableStateOf(defaultAccent) }

    LaunchedEffect(artModel, refreshKey) {
        if (artModel == null) {
            targetHalo = defaultHalo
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
                val swatchColorInt = palette.mutedSwatch?.rgb
                    ?: palette.dominantSwatch?.rgb
                    ?: palette.vibrantSwatch?.rgb
                val accentColorInt = palette.vibrantSwatch?.rgb
                    ?: palette.darkVibrantSwatch?.rgb
                    ?: palette.dominantSwatch?.rgb

                // Delicate luminous ambient glow against crisp white Apple Music canvas
                val halo = swatchColorInt?.let {
                    lerp(Color(it), Color.White, 0.78f)
                } ?: defaultHalo

                // Keep accent grounded & readable on crisp white
                val accent = accentColorInt?.let {
                    lerp(Color(it), EditorialColors.Charcoal, 0.22f)
                } ?: defaultAccent

                halo to accent
            } catch (_: Exception) {
                null
            }
        }

        if (extracted != null) {
            targetHalo = extracted.first
            targetAccent = extracted.second
        } else {
            targetHalo = defaultHalo
            targetAccent = defaultAccent
        }
    }

    val animatedHalo by animateColorAsState(
        targetValue = targetHalo,
        animationSpec = tween(durationMillis = 650),
        label = "editorialHalo"
    )
    val animatedAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 650),
        label = "editorialAccent"
    )

    return DynamicArtworkColors(
        haloColor = animatedHalo,
        accent = animatedAccent,
        miniPlayerBg = EditorialColors.CardWhite
    )
}
