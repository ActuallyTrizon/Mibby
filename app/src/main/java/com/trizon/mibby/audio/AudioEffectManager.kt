package com.trizon.mibby.audio

import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import com.trizon.mibby.data.MibbySettings
import java.util.concurrent.ConcurrentHashMap

data class EffectApplyResult(
    val activeEffects: List<String>,
    val unavailableEffects: List<String>,
    val unavailableReasons: Map<String, String>,
    val effectErrors: Map<String, String>,
)

data class EqInfo(
    val centerFreqsHz: List<Int>,
    val minLevelMb: Int,
    val maxLevelMb: Int,
)

class AudioEffectManager(private val preferredChannelCount: Int = 2) {

    /**
     * Called when an effect loses or gains control, or the platform enables or
     * disables an effect. It can run on a binder thread.
     */
    @Volatile
    var onStatusChanged: (() -> Unit)? = null

    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var equalizer: Equalizer? = null
    private var dynamicsProcessing: DynamicsProcessing? = null

    private val _unavailableReasons = linkedMapOf<String, String>()
    private val _effectErrors = linkedMapOf<String, String>()
    private val controlLost = ConcurrentHashMap.newKeySet<String>()

    private var eqCenterFreqsHz: List<Int> = emptyList()
    private var eqMinLevelMb: Int = -1500
    private var eqMaxLevelMb: Int = 1500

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

    val effectErrors: Map<String, String>
        get() = _effectErrors.toMap()

    /**
     * Rebuilds the active effect list from the real effect state. Use this when
     * a listener reports a status change.
     */
    fun activeEffects(settings: MibbySettings): List<String> {
        val active = mutableListOf<String>()
        if (settings.bassEnabled && bassBoost.isActive(EFFECT_BASS)) active.add(EFFECT_BASS)
        if (settings.loudnessEnabled && loudnessEnhancer.isActive(EFFECT_LOUDNESS)) {
            active.add(EFFECT_LOUDNESS)
        }
        if (settings.eqEnabled && equalizer.isActive(EFFECT_EQUALIZER)) {
            active.add(EFFECT_EQUALIZER)
        }
        if (settings.dynamicsEnabled && dynamicsProcessing.isActive(EFFECT_DYNAMICS)) {
            active.add(EFFECT_DYNAMICS)
        }
        return active
    }

    fun apply(settings: MibbySettings): EffectApplyResult {
        val active = mutableListOf<String>()

        bassBoost?.let { effect ->
            _effectErrors.remove(EFFECT_BASS)
            if (settings.bassEnabled) {
                val ok = runEffect(EFFECT_BASS) {
                    effect.setStrength(settings.bassStrength.coerceIn(0, 1000).toShort())
                    effect.setEnabled(true)
                }
                if (ok) active.add(EFFECT_BASS)
            } else {
                runEffect(EFFECT_BASS) { effect.setEnabled(false) }
            }
        }

        loudnessEnhancer?.let { effect ->
            _effectErrors.remove(EFFECT_LOUDNESS)
            if (settings.loudnessEnabled) {
                val ok = runEffect(EFFECT_LOUDNESS) {
                    effect.setTargetGain(settings.loudnessGainMb.coerceIn(0, MAX_LOUDNESS_GAIN_MB))
                    effect.setEnabled(true)
                }
                if (ok) active.add(EFFECT_LOUDNESS)
            } else {
                runEffect(EFFECT_LOUDNESS) { effect.setEnabled(false) }
            }
        }

        equalizer?.let { effect ->
            _effectErrors.remove(EFFECT_EQUALIZER)
            val applied = applyEqualizer(effect, settings)
            if (applied) active.add(EFFECT_EQUALIZER)
        }

        dynamicsProcessing?.let { effect ->
            _effectErrors.remove(EFFECT_DYNAMICS)
            val ok = runEffect(EFFECT_DYNAMICS) {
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
            effectErrors = _effectErrors.toMap(),
        )
    }

    fun disableAll() {
        runEffect(EFFECT_BASS) { bassBoost?.setEnabled(false) }
        runEffect(EFFECT_LOUDNESS) { loudnessEnhancer?.setEnabled(false) }
        runEffect(EFFECT_EQUALIZER) { equalizer?.setEnabled(false) }
        runEffect(EFFECT_DYNAMICS) { dynamicsProcessing?.setEnabled(false) }
        controlLost.clear()
        _effectErrors.clear()
    }

    /**
     * Tries to create the effects that failed before. Call this on engine start
     * and after an output device change.
     */
    fun retryUnavailable() {
        if (bassBoost == null) {
            _unavailableReasons.remove(EFFECT_BASS)
            initBassBoost()
        }
        if (loudnessEnhancer == null) {
            _unavailableReasons.remove(EFFECT_LOUDNESS)
            initLoudnessEnhancer()
        }
        if (equalizer == null) {
            _unavailableReasons.remove(EFFECT_EQUALIZER)
            initEqualizer()
        }
        if (dynamicsProcessing == null) {
            _unavailableReasons.remove(EFFECT_DYNAMICS)
            initDynamicsProcessing()
        }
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
        controlLost.clear()
        _effectErrors.clear()
        onStatusChanged = null
    }

    private fun applyEqualizer(effect: Equalizer, settings: MibbySettings): Boolean {
        if (!settings.eqEnabled) {
            runEffect(EFFECT_EQUALIZER) { effect.setEnabled(false) }
            return false
        }
        val bandCount = eqCenterFreqsHz.size
        if (bandCount == 0) return false

        val gains = resolveEqGains(settings, bandCount)
        var ok = true
        for (band in 0 until bandCount) {
            val level = gains.getOrElse(band) { 0 }.coerceIn(eqMinLevelMb, eqMaxLevelMb)
            val bandOk = runEffect(EFFECT_EQUALIZER) {
                effect.setBandLevel(band.toShort(), level.toShort())
            }
            if (!bandOk) ok = false
        }
        val enabledOk = runEffect(EFFECT_EQUALIZER) { effect.setEnabled(true) }
        return ok && enabledOk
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
                attachListeners(EFFECT_BASS, effect)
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
            attachListeners(EFFECT_LOUDNESS, effect)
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
            attachListeners(EFFECT_EQUALIZER, effect)
            equalizer = effect
        } catch (error: Throwable) {
            _unavailableReasons[EFFECT_EQUALIZER] = errorReason(error)
        }
    }

    private fun initDynamicsProcessing() {
        val candidates = listOf(preferredChannelCount, 2, 1)
            .filter { it > 0 }
            .distinct()
        var lastError: Throwable? = null
        for (channels in candidates) {
            try {
                val config = buildDynamicsConfig(0f, channels)
                val effect = DynamicsProcessing(0, 0, config)
                effect.setEnabled(false)
                attachListeners(EFFECT_DYNAMICS, effect)
                dynamicsProcessing = effect
                return
            } catch (error: Throwable) {
                lastError = error
            }
        }
        _unavailableReasons[EFFECT_DYNAMICS] = errorReason(
            lastError ?: IllegalStateException("Dynamics is not supported on this device")
        )
    }

    private fun buildDynamicsConfig(
        inputGainDb: Float,
        channelCount: Int,
    ): DynamicsProcessing.Config {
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
            channelCount,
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

    private fun attachListeners(key: String, effect: AudioEffect) {
        try {
            effect.setControlStatusListener { _, controlGranted ->
                if (controlGranted) {
                    controlLost.remove(key)
                } else {
                    controlLost.add(key)
                }
                onStatusChanged?.invoke()
            }
        } catch (_: Throwable) {
            // The platform does not report control status on this device.
        }
        try {
            effect.setEnableStatusListener { _, _ ->
                onStatusChanged?.invoke()
            }
        } catch (_: Throwable) {
            // The platform does not report enable status on this device.
        }
    }

    private fun AudioEffect?.isActive(key: String): Boolean {
        if (this == null) return false
        if (key in controlLost) return false
        return try {
            getEnabled()
        } catch (_: Throwable) {
            false
        }
    }

    private inline fun runEffect(key: String, block: () -> Unit): Boolean {
        return try {
            block()
            true
        } catch (error: Throwable) {
            _effectErrors[key] = errorReason(error)
            false
        }
    }

    private fun releaseQuietly(effect: AudioEffect?) {
        if (effect == null) return
        try {
            effect.release()
        } catch (_: Throwable) {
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

        private const val PRE_EQ_BANDS = 2
        private const val POST_EQ_BANDS = 2
        private const val MBC_BANDS = 3
    }
}
