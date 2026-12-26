package com.trizon.mibby.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import com.trizon.mibby.data.MibbySettings

data class EffectApplyResult(
    val activeEffects: List<String>,
    val unavailableEffects: List<String>,
    val unavailableReasons: Map<String, String>,
    val error: String?,
)

data class EqInfo(
    val centerFreqsHz: List<Int>,
    val minLevelMb: Int,
    val maxLevelMb: Int,
)

class AudioEffectManager {

    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var equalizer: Equalizer? = null
    private var dynamicsProcessing: DynamicsProcessing? = null

    private val _unavailableReasons = linkedMapOf<String, String>()
    private var eqCenterFreqsHz: List<Int> = emptyList()
    private var eqMinLevelMb: Int = -1500
    private var eqMaxLevelMb: Int = 1500
    private var lastError: String? = null

    init {
        initBassBoost()
        initLoudnessEnhancer()
        initEqualizer()
        initDynamicsProcessing()
    }

    val equalizerInfo: EqInfo?
        get() = if (eqCenterFreqsHz.isEmpty()) null else EqInfo(
            centerFreqsHz = eqCenterFreqsHz,
            minLevelMb = eqMinLevelMb,
            maxLevelMb = eqMaxLevelMb,
        )

    val unavailableEffects: List<String>
        get() = _unavailableReasons.keys.toList()

    val unavailableReasons: Map<String, String>
        get() = _unavailableReasons.toMap()

    fun apply(settings: MibbySettings): EffectApplyResult {
        lastError = null
        val active = mutableListOf<String>()

        bassBoost?.let { effect ->
            if (settings.bassEnabled) {
                val ok = runEffect {
                    effect.setStrength(settings.bassStrength.coerceIn(0, 1000).toShort())
                    effect.setEnabled(true)
                }
                if (ok) active.add(EFFECT_BASS)
            } else {
                runEffect { effect.setEnabled(false) }
            }
        }

        loudnessEnhancer?.let { effect ->
            if (settings.loudnessEnabled) {
                val ok = runEffect {
                    effect.setTargetGain(settings.loudnessGainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB))
                    effect.setEnabled(true)
                }
                if (ok) active.add(EFFECT_LOUDNESS)
            } else {
                runEffect { effect.setEnabled(false) }
            }
        }

        equalizer?.let { effect ->
            val applied = applyEqualizer(effect, settings)
            if (applied) active.add(EFFECT_EQUALIZER)
        }

        dynamicsProcessing?.let { effect ->
            val ok = runEffect {
                effect.setInputGainAllChannelsTo(
                    settings.dynamicsInputGainDb.coerceIn(0f, MAX_DYNAMICS_INPUT_GAIN_DB)
                )
                effect.setEnabled(settings.dynamicsEnabled)
            }
            if (ok && settings.dynamicsEnabled) active.add(EFFECT_DYNAMICS)
        }

        return EffectApplyResult(
            activeEffects = active,
            unavailableEffects = _unavailableReasons.keys.toList(),
            unavailableReasons = _unavailableReasons.toMap(),
            error = lastError,
        )
    }

    fun disableAll() {
        runEffect { bassBoost?.setEnabled(false) }
        runEffect { loudnessEnhancer?.setEnabled(false) }
        runEffect { equalizer?.setEnabled(false) }
        runEffect { dynamicsProcessing?.setEnabled(false) }
    }

    fun release() {
        releaseQuietly(bassBoost)
        releaseQuietly(loudnessEnhancer)
        releaseQuietly(equalizer)
        releaseQuietly(dynamicsProcessing)
        bassBoost = null
        loudnessEnhancer = null
        equalizer = null
        dynamicsProcessing = null
    }

    private fun applyEqualizer(effect: Equalizer, settings: MibbySettings): Boolean {
        val bandCount = eqCenterFreqsHz.size
        if (bandCount == 0) return false

        val gains = resolveEqGains(settings, bandCount)
        var ok = true
        for (band in 0 until bandCount) {
            val level = gains.getOrElse(band) { 0 }.coerceIn(eqMinLevelMb, eqMaxLevelMb)
            val bandOk = runEffect {
                effect.setBandLevel(band.toShort(), level.toShort())
            }
            if (!bandOk) ok = false
        }
        val enabledOk = runEffect { effect.setEnabled(settings.eqEnabled) }
        return ok && enabledOk && settings.eqEnabled
    }

    private fun resolveEqGains(settings: MibbySettings, bandCount: Int): List<Int> {
        if (settings.eqBandLevels.isNotEmpty()) {
            return (0 until bandCount).map { band -> settings.eqBandLevels[band] ?: 0 }
        }
        val preset = EqPreset.fromName(settings.eqPreset)
        return EqualizerPresets.gainsMb(preset, eqCenterFreqsHz)
    }

    private fun initBassBoost() {
        try {
            val effect = BassBoost(0, 0)
            if (!effect.getStrengthSupported()) {
                releaseQuietly(effect)
                _unavailableReasons[EFFECT_BASS] = "Bass boost is not supported on this device"
            } else {
                effect.setEnabled(false)
                bassBoost = effect
            }
        } catch (error: Throwable) {
            _unavailableReasons[EFFECT_BASS] = errorReason(error)
        }
    }

    private fun initLoudnessEnhancer() {
        try {
            val effect = LoudnessEnhancer(0)
            effect.setEnabled(false)
            loudnessEnhancer = effect
        } catch (error: Throwable) {
            _unavailableReasons[EFFECT_LOUDNESS] = errorReason(error)
        }
    }

    private fun initEqualizer() {
        try {
            val effect = Equalizer(0, 0)
            val bandCount = effect.getNumberOfBands().toInt()
            if (bandCount <= 0) {
                releaseQuietly(effect)
                _unavailableReasons[EFFECT_EQUALIZER] = "Equalizer reports no bands"
                return
            }
            val range = effect.getBandLevelRange()
            eqMinLevelMb = range[0].toInt()
            eqMaxLevelMb = range[1].toInt()
            eqCenterFreqsHz = (0 until bandCount).map { band ->
                effect.getCenterFreq(band.toShort()) / 1000
            }
            effect.setEnabled(false)
            equalizer = effect
        } catch (error: Throwable) {
            _unavailableReasons[EFFECT_EQUALIZER] = errorReason(error)
        }
    }

    private fun initDynamicsProcessing() {
        try {
            val config = buildDynamicsConfig(0f)
            val effect = DynamicsProcessing(0, 0, config)
            effect.setEnabled(false)
            dynamicsProcessing = effect
        } catch (error: Throwable) {
            _unavailableReasons[EFFECT_DYNAMICS] = errorReason(error)
        }
    }

    private fun buildDynamicsConfig(inputGainDb: Float): DynamicsProcessing.Config {
        val preEq = DynamicsProcessing.Eq(true, true, PRE_EQ_BANDS).apply {
            setBand(0, DynamicsProcessing.EqBand(true, 120f, 0f))
            setBand(1, DynamicsProcessing.EqBand(true, 4000f, 0f))
        }
        val postEq = DynamicsProcessing.Eq(true, true, POST_EQ_BANDS).apply {
            setBand(0, DynamicsProcessing.EqBand(true, 120f, 0f))
            setBand(1, DynamicsProcessing.EqBand(true, 8000f, 0f))
        }
        val mbc = DynamicsProcessing.Mbc(true, true, MBC_BANDS).apply {
            setBand(0, DynamicsProcessing.MbcBand(true, 120f, 10f, 120f, 3f, -24f, 6f, -60f, 1f, 0f, 0f))
            setBand(1, DynamicsProcessing.MbcBand(true, 1000f, 10f, 100f, 3f, -24f, 6f, -60f, 1f, 0f, 0f))
            setBand(2, DynamicsProcessing.MbcBand(true, 8000f, 5f, 80f, 3f, -24f, 6f, -60f, 1f, 0f, 0f))
        }
        val limiter = DynamicsProcessing.Limiter(
            true,
            true,
            0,
            1f,
            60f,
            20f,
            -1f,
            0f,
        )

        return DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_TIME_RESOLUTION,
            CHANNEL_COUNT,
            true,
            PRE_EQ_BANDS,
            true,
            MBC_BANDS,
            true,
            POST_EQ_BANDS,
            true,
        )
            .setPreEqAllChannelsTo(preEq)
            .setMbcAllChannelsTo(mbc)
            .setPostEqAllChannelsTo(postEq)
            .setLimiterAllChannelsTo(limiter)
            .setInputGainAllChannelsTo(inputGainDb)
            .build()
    }

    private inline fun runEffect(block: () -> Unit): Boolean {
        return try {
            block()
            true
        } catch (error: Throwable) {
            lastError = errorReason(error)
            false
        }
    }

    private fun releaseQuietly(effect: android.media.audiofx.AudioEffect?) {
        if (effect == null) return
        try {
            effect.release()
        } catch (_: Exception) {
            // Nothing else to release.
        }
    }

    private fun errorReason(error: Throwable): String =
        error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName

    companion object {
        const val EFFECT_BASS = "Bass Boost"
        const val EFFECT_LOUDNESS = "Loudness"
        const val EFFECT_EQUALIZER = "Equalizer"
        const val EFFECT_DYNAMICS = "Dynamics"

        const val MAX_LOUDNESS_GAIN_MB = 1500
        const val MAX_DYNAMICS_INPUT_GAIN_DB = 12f

        private const val CHANNEL_COUNT = 2
        private const val PRE_EQ_BANDS = 2
        private const val POST_EQ_BANDS = 2
        private const val MBC_BANDS = 3
    }
}
