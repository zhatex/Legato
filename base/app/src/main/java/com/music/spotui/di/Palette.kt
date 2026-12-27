package com.music.spotui.di

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.palette.graphics.Palette
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Side of the cover decode for colours and the mesh gradient. Glide keys its decodes on the size,
 * so one size means the cover is decoded once for both.
 */
const val COVER_DECODE_PX = 128

class Palette {
    companion object {
        /** The tint when a cover gives none (none loaded). */
        val NEUTRAL = Color(0xFF2A2A2A)
        // Cover colours already computed (process-wide): a screen opening on a known
        // cover gets its colour in the first frame instead of popping in afterwards.
        private val colors = java.util.Collections.synchronizedMap(object : java.util.LinkedHashMap<String, Color>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Color>?) = size > 200
        })
        fun cachedSecond(imageUrl: String): Color? = colors["2|$imageUrl"]
        fun cachedFirst(imageUrl: String): Color? = colors["1|$imageUrl"]

        /**
         * The first colour carries white text and icons (the mini player, the player's gradient). A
         * cover with no dark swatch gave its dominant colour, a pale yellow or pink the white text
         * vanished on: darkened, same hue, until white reads on it.
         */
        internal fun readableUnderWhite(c: Color): Color {
            var out = c
            var t = 0f
            while (out.luminance() > MAX_TINT_LUMINANCE && t < 0.8f) {
                t += 0.05f
                out = androidx.compose.ui.graphics.lerp(c, Color.Black, t)
            }
            return out
        }

        /** White on a colour of this luminance has a contrast ratio of about 5.5:1. */
        private const val MAX_TINT_LUMINANCE = 0.14f
    }

    /**
     * The first colour of a cover (dark, readable under white). Suspends until it is known, so a
     * caller in a LaunchedEffect whose cover changed is cancelled with its request and cannot
     * paint the song before's colour over the new one.
     */
    suspend fun firstColor(context: Context, imageUrl: String): Color {
        val key = "1|$imageUrl"
        colors[key]?.let { return it }
        return coverPalette(context, imageUrl) { palette ->
            // Not every cover has a dark vibrant swatch: fall back through the others so the tint
            // "doesn't change" between some songs.
            palette?.let { it.darkVibrantSwatch ?: it.darkMutedSwatch ?: it.dominantSwatch ?: it.vibrantSwatch }?.rgb
                ?.let { readableUnderWhite(Color(it or (0xFF shl 24))) }
        }.also { if (it != NEUTRAL) colors[key] = it }
    }

    /** The second colour of a cover (muted wash behind a playlist or the player). */
    suspend fun secondColor(context: Context, imageUrl: String): Color {
        val key = "2|$imageUrl"
        colors[key]?.let { return it }
        return coverPalette(context, imageUrl, scalePx = 50) { palette ->
            palette?.let { it.mutedSwatch ?: it.darkMutedSwatch ?: it.dominantSwatch ?: it.vibrantSwatch }?.rgb
                ?.let { Color(it or (0xFF shl 24)) }
        }.also { if (it != NEUTRAL) colors[key] = it }
    }

    /**
     * Loads the cover and runs [pick] on its palette. Cancellation clears the Glide target, and
     * late palette callbacks after cancellation are ignored.
     */
    private suspend fun coverPalette(
        context: Context,
        imageUrl: String,
        scalePx: Int? = null,
        pick: (androidx.palette.graphics.Palette?) -> Color?,
    ): Color = suspendCancellableCoroutine { cont ->
        val target = object : CustomTarget<Bitmap>() {
            override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                val bitmap = if (scalePx == null) resource else Bitmap.createScaledBitmap(resource, scalePx, scalePx, true)
                Palette.from(bitmap).generate { palette ->
                    if (cont.isActive) cont.resume(pick(palette) ?: NEUTRAL)
                }
            }
            override fun onLoadCleared(placeholder: Drawable?) {}
            // No cover (failed load): a neutral tint, never the song before's.
            override fun onLoadFailed(errorDrawable: Drawable?) {
                if (cont.isActive) cont.resume(NEUTRAL)
            }
        }
        cont.invokeOnCancellation { Glide.with(context.applicationContext).clear(target) }
        Glide.with(context)
            .asBitmap()
            .load(imageUrl)
            .override(COVER_DECODE_PX, COVER_DECODE_PX)
            .disallowHardwareConfig()
            .into(target)
    }
}