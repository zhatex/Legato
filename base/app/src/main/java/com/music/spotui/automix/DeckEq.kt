/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.automix

import android.media.audiofx.DynamicsProcessing
import android.os.Build
import androidx.annotation.RequiresApi
import app.myspoti.automix.Features

/**
 * A player's three-band EQ for the mixes (low under 180 Hz, mid, high over 2.5 kHz), as Android's
 * DynamicsProcessing on its audio session: it acts on what is heard now, not after the player's
 * buffer (an AudioProcessor would be late by the whole buffer). Neutral (0 dB) outside a mix. Null
 * when the phone refuses the effect or runs Android below 9 (DynamicsProcessing needs API 28): the
 * mixes then use the gains alone.
 */
interface DeckEq {
    /** Band levels in dB (0 = untouched, down to −30). */
    fun set(lowDb: Double, highDb: Double)
    fun neutral()
    fun release()

    companion object {
        fun attach(sessionId: Int): DeckEq? {
            if (sessionId <= 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
            return DeckEqApi28.attach(sessionId)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.P)
private object DeckEqApi28 {
    fun attach(sessionId: Int): DeckEq? {
        return try {
            // The only variant Android creates: the other was refused on every session, so no mix ever had its EQ.
            val cfg = DynamicsProcessing.Config.Builder(DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
                true, 3, false, 0, false, 0, false)
                .setPreferredFrameDuration(10f)
                .build()
            val eq = DynamicsProcessing.Eq(true, true, 3)
            eq.setBand(0, DynamicsProcessing.EqBand(true, Features.LOW_HZ.toFloat(), 0f))
            eq.setBand(1, DynamicsProcessing.EqBand(true, Features.HIGH_HZ.toFloat(), 0f))
            eq.setBand(2, DynamicsProcessing.EqBand(true, 20_000f, 0f))
            cfg.setPreEqAllChannelsTo(eq)
            val dp = DynamicsProcessing(0, sessionId, cfg)
            dp.enabled = true
            DynamicsDeckEq(dp)
        } catch (e: Throwable) {
            AutoMix.journal("EQ unavailable on session $sessionId: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }
}

@RequiresApi(Build.VERSION_CODES.P)
private class DynamicsDeckEq(private val dp: DynamicsProcessing) : DeckEq {
    private var low = 0f; private var high = 0f

    override fun set(lowDb: Double, highDb: Double) {
        val l = lowDb.toFloat().coerceIn(-40f, 0f); val h = highDb.toFloat().coerceIn(-40f, 0f)
        if (kotlin.math.abs(l - low) < 0.25f && kotlin.math.abs(h - high) < 0.25f) return
        runCatching {
            if (kotlin.math.abs(l - low) >= 0.25f) dp.setPreEqBandAllChannelsTo(0, DynamicsProcessing.EqBand(true, Features.LOW_HZ.toFloat(), l))
            if (kotlin.math.abs(h - high) >= 0.25f) dp.setPreEqBandAllChannelsTo(2, DynamicsProcessing.EqBand(true, 20_000f, h))
            low = l; high = h
        }
    }

    override fun neutral() = set(0.0, 0.0)

    override fun release() { runCatching { dp.release() } }
}
