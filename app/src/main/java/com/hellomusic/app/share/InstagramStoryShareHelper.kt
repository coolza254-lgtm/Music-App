package com.hellomusic.app.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.hellomusic.app.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object InstagramStoryShareHelper {

    private const val STORY_WIDTH = 1080
    private const val STORY_HEIGHT = 1920
    private const val INSTAGRAM_PACKAGE = "com.instagram.android"

    suspend fun shareToInstagramStory(
        context: Context,
        song: Song,
        showAudioQuality: Boolean = true
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val sharesDir = File(context.cacheDir, "shares").apply { mkdirs() }
            // Keep cache tidy by removing old story cards
            sharesDir.listFiles()?.forEach { it.delete() }

            val artBitmap = loadArtworkBitmap(context, song.effectiveArtModel)
            val cardBitmap = renderEditorialStoryCard(song, artBitmap, showAudioQuality)

            val outputFile = File(sharesDir, "hello_music_story_${System.currentTimeMillis()}.png")
            FileOutputStream(outputFile).use { out ->
                cardBitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            cardBitmap.recycle()

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outputFile
            )

            val launchedIg = tryLaunchInstagramStory(context, contentUri)
            if (!launchedIg) {
                launchFallbackShareSheet(context, contentUri, song)
            }
            launchedIg
        }
    }

    private fun tryLaunchInstagramStory(context: Context, imageUri: Uri): Boolean {
        val intent = Intent("com.instagram.share.ADD_TO_STORY").apply {
            setDataAndType(imageUri, "image/png")
            putExtra("source_application", context.packageName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            setPackage(INSTAGRAM_PACKAGE)
        }
        return if (intent.resolveActivity(context.packageManager) != null) {
            context.grantUriPermission(
                INSTAGRAM_PACKAGE,
                imageUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            context.startActivity(intent)
            true
        } else {
            false
        }
    }

    private fun launchFallbackShareSheet(context: Context, imageUri: Uri, song: Song) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, imageUri)
            putExtra(Intent.EXTRA_TEXT, "${song.title} — ${song.artist}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "แชร์เพลง \"${song.title}\"").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private suspend fun loadArtworkBitmap(context: Context, model: Any?): Bitmap? {
        if (model == null) return null
        return try {
            val loader = ImageLoader(context)
            val request = ImageRequest.Builder(context)
                .data(model)
                .size(900)
                .allowHardware(false)
                .build()
            val result = loader.execute(request)
            (result as? SuccessResult)?.drawable
                ?.let { it as? BitmapDrawable }
                ?.bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun renderEditorialStoryCard(
        song: Song,
        artBitmap: Bitmap?,
        showAudioQuality: Boolean
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(STORY_WIDTH, STORY_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val paperColor = Color.parseColor("#F7F5F2")
        val charcoalColor = Color.parseColor("#1D1C1A")
        val mutedGray = Color.parseColor("#6F6B64")
        val softGray = Color.parseColor("#9A948B")
        val terracotta = Color.parseColor("#D95D39")
        val terracottaSoft = Color.parseColor("#FBECE6")
        val stone = Color.parseColor("#EFECE7")
        val hairline = Color.parseColor("#E6E1D9")

        // Extract soft ambient halo color from album artwork
        val defaultHalo = Color.parseColor("#F1DDD3")
        val haloColor = if (artBitmap != null) {
            val palette = Palette.from(artBitmap).generate()
            val raw = palette.mutedSwatch?.rgb
                ?: palette.dominantSwatch?.rgb
                ?: palette.vibrantSwatch?.rgb
            if (raw != null) blendColors(raw, paperColor, 0.56f) else defaultHalo
        } else {
            defaultHalo
        }

        // 1. Warm paper background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, STORY_HEIGHT.toFloat(),
                blendColors(haloColor, paperColor, 0.55f),
                paperColor,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, STORY_WIDTH.toFloat(), STORY_HEIGHT.toFloat(), bgPaint)

        // 2. Soft radial ambient halo behind album art
        val artSize = 720f
        val artLeft = (STORY_WIDTH - artSize) / 2f
        val artTop = 440f
        val haloCenterX = STORY_WIDTH / 2f
        val haloCenterY = artTop + artSize / 2f
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                haloCenterX,
                haloCenterY,
                560f,
                intArrayOf(
                    haloColor,
                    Color.argb(110, Color.red(haloColor), Color.green(haloColor), Color.blue(haloColor)),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(haloCenterX, haloCenterY, 560f, haloPaint)

        // 3. Top subtle label
        val topLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedGray
            textSize = 30f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.22f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("NOW LISTENING", STORY_WIDTH / 2f, 345f, topLabelPaint)

        // 4. White-framed album art card with subtle drop shadow
        val framePadding = 16f
        val frameRect = RectF(
            artLeft - framePadding,
            artTop - framePadding,
            artLeft + artSize + framePadding,
            artTop + artSize + framePadding
        )
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            setShadowLayer(48f, 0f, 22f, Color.argb(46, 29, 28, 26))
        }
        canvas.drawRoundRect(frameRect, 40f, 40f, shadowPaint)

        val artRect = RectF(artLeft, artTop, artLeft + artSize, artTop + artSize)
        val clipPath = Path().apply {
            addRoundRect(artRect, 30f, 30f, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)
        if (artBitmap != null) {
            val srcRect = centerCropRect(artBitmap.width, artBitmap.height)
            canvas.drawBitmap(artBitmap, srcRect, artRect, Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    artLeft, artTop, artLeft + artSize, artTop + artSize,
                    Color.parseColor("#EDE4DC"),
                    Color.parseColor("#DFD2C5"),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(artRect, placeholderPaint)
            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = terracotta
                textSize = 180f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            }
            canvas.drawText("♪", artRect.centerX(), artRect.centerY() + 62f, notePaint)
        }
        canvas.restore()

        // 5. Serif Song Title (wrapped up to 2 lines)
        var currentY = artTop + artSize + 105f
        val titleTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = charcoalColor
            textSize = 68f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val textMaxWidth = (STORY_WIDTH - 160)
        val titleLayout = StaticLayout.Builder.obtain(
            song.title, 0, song.title.length, titleTextPaint, textMaxWidth
        )
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .setLineSpacing(6f, 1.05f)
            .build()

        canvas.save()
        canvas.translate((STORY_WIDTH - textMaxWidth) / 2f, currentY)
        titleLayout.draw(canvas)
        canvas.restore()
        currentY += titleLayout.height + 24f

        // 6. Artist name
        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedGray
            textSize = 40f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val artistText = song.artist.ifBlank { "Unknown Artist" }
        canvas.drawText(
            truncateText(artistText, artistPaint, textMaxWidth.toFloat()),
            STORY_WIDTH / 2f,
            currentY + 34f,
            artistPaint
        )
        currentY += 86f

        // 7. Subtle quality pill (if enabled)
        if (showAudioQuality) {
            val badgeText = buildString {
                if (song.isHiRes) append("Hi-Res  ·  ")
                append(song.detailedQualityLabel)
            }
            val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (song.isHiRes) terracotta else mutedGray
                textSize = 26f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val badgeWidth = badgeTextPaint.measureText(badgeText) + 56f
            val badgeHeight = 54f
            val badgeRect = RectF(
                (STORY_WIDTH - badgeWidth) / 2f,
                currentY,
                (STORY_WIDTH + badgeWidth) / 2f,
                currentY + badgeHeight
            )
            val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (song.isHiRes) terracottaSoft else stone
            }
            canvas.drawRoundRect(badgeRect, 27f, 27f, badgeBgPaint)
            canvas.drawText(
                badgeText,
                STORY_WIDTH / 2f,
                badgeRect.centerY() + 9f,
                badgeTextPaint
            )
            currentY += badgeHeight + 66f
        } else {
            currentY += 36f
        }

        // 8. Minimal decorative scrubber line
        val lineLeft = 180f
        val lineRight = STORY_WIDTH - 180f
        val lineY = currentY.coerceAtMost(1560f)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = hairline
            strokeWidth = 6f
            strokeCap = Paint.Cap.ROUND
        }
        val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = terracotta
            strokeWidth = 6f
            strokeCap = Paint.Cap.ROUND
        }
        val thumbX = lineLeft + (lineRight - lineLeft) * 0.38f
        canvas.drawLine(lineLeft, lineY, lineRight, lineY, trackPaint)
        canvas.drawLine(lineLeft, lineY, thumbX, lineY, activePaint)
        canvas.drawCircle(thumbX, lineY, 13f, activePaint)

        // 9. Bottom Hello Music brand mark
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = charcoalColor
            textSize = 34f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        canvas.drawText("Hello Music", STORY_WIDTH / 2f, 1740f, brandPaint)

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = softGray
            textSize = 22f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText("PERSONAL OFFLINE PLAYER", STORY_WIDTH / 2f, 1784f, footerPaint)

        return bitmap
    }

    private fun centerCropRect(width: Int, height: Int): Rect {
        return if (width >= height) {
            val left = (width - height) / 2
            Rect(left, 0, left + height, height)
        } else {
            val top = (height - width) / 2
            Rect(0, top, width, top + width)
        }
    }

    private fun blendColors(color1: Int, color2: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(color1) * inv + Color.red(color2) * ratio).toInt()
        val g = (Color.green(color1) * inv + Color.green(color2) * ratio).toInt()
        val b = (Color.blue(color1) * inv + Color.blue(color2) * ratio).toInt()
        return Color.rgb(r, g, b)
    }

    private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 3 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end).trimEnd() + "…"
    }
}
