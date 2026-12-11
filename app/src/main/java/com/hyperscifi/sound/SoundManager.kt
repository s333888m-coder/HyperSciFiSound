package com.hyperscifi.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.sin

enum class SoundEvent(
    val fileName: String,
    val startHz: Double,
    val endHz: Double,
    val durationMs: Int,
    val defaultVolumePercent: Int
) {
    BACK("back.wav", 920.0, 340.0, 95, 90),
    RECENTS("recents.wav", 420.0, 1180.0, 130, 85),
    CONTROL_CENTER("control_center.wav", 580.0, 1480.0, 150, 90),
    NOTIF_SHADE("notif_shade.wav", 1250.0, 620.0, 140, 85),
    APP_DRAWER("app_drawer.wav", 320.0, 960.0, 125, 85),
    SCROLL("scroll.wav", 1600.0, 1100.0, 22, 35),
    NOTIF_POPUP("notif_popup.wav", 880.0, 1760.0, 170, 95)
}

object SoundManager {
    private const val PREFS_NAME = "scifi_prefs"

    private var soundPool: SoundPool? = null
    private val soundIds = mutableMapOf<SoundEvent, Int>()
    private var initialized = false
    private var autoPlaySampleId: Int = -1
    private var autoPlayVolume: Float = 1.0f

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build().apply {
                setOnLoadCompleteListener { pool, sampleId, status ->
                    if (status == 0 && sampleId == autoPlaySampleId) {
                        pool.play(sampleId, autoPlayVolume, autoPlayVolume, 1, 0, 1.0f)
                        autoPlaySampleId = -1
                    }
                }
            }

        SoundEvent.entries.forEach { event ->
            reloadEventSound(appContext, event, autoPlay = false)
        }
        initialized = true
    }

    fun getVolumePercent(context: Context, event: SoundEvent): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt("vol_${event.name}", event.defaultVolumePercent).coerceIn(0, 100)
    }

    fun setVolumePercent(context: Context, event: SoundEvent, percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt("vol_${event.name}", clamped)
            .apply()
    }

    fun isEnabled(context: Context, event: SoundEvent): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean("enabled_${event.name}", true)
    }

    fun setEnabled(context: Context, event: SoundEvent, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("enabled_${event.name}", enabled)
            .apply()
    }

    fun getCustomSoundLabel(context: Context, event: SoundEvent): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString("custom_name_${event.name}", null) ?: "डिफ़ॉल्ट (Sci-Fi)"
    }

    fun setCustomSound(
        context: Context,
        event: SoundEvent,
        uri: Uri,
        displayName: String
    ): Boolean {
        val appContext = context.applicationContext
        if (!initialized) init(appContext)

        return try {
            val customDir = File(appContext.filesDir, "custom_sounds").apply { mkdirs() }

            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.getString("custom_path_${event.name}", null)?.let { oldPath ->
                File(oldPath).delete()
            }

            val ext = displayName.substringAfterLast('.', "wav")
                .lowercase()
                .filter { it.isLetterOrDigit() }
                .ifEmpty { "wav" }

            val targetFile = File(customDir, "${event.name.lowercase()}_${System.currentTimeMillis()}.$ext")

            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return false

            prefs.edit()
                .putString("custom_path_${event.name}", targetFile.absolutePath)
                .putString("custom_name_${event.name}", displayName)
                .apply()

            reloadEventSound(appContext, event, autoPlay = true)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun resetCustomSound(context: Context, event: SoundEvent) {
        val appContext = context.applicationContext
        if (!initialized) init(appContext)

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.getString("custom_path_${event.name}", null)?.let { oldPath ->
            File(oldPath).delete()
        }

        prefs.edit()
            .remove("custom_path_${event.name}")
            .remove("custom_name_${event.name}")
            .putInt("vol_${event.name}", event.defaultVolumePercent)
            .apply()

        reloadEventSound(appContext, event, autoPlay = true)
    }

    @Synchronized
    private fun reloadEventSound(context: Context, event: SoundEvent, autoPlay: Boolean) {
        val pool = soundPool ?: return
        soundIds[event]?.let { oldId ->
            pool.unload(oldId)
            soundIds.remove(event)
        }

        val newId = loadFromCustomFile(context, event)
            ?: loadFromAssets(context, event)
            ?: loadSynthesizedFallback(context, event)

        if (newId != null) {
            soundIds[event] = newId
            if (autoPlay) {
                autoPlaySampleId = newId
                autoPlayVolume = getVolumePercent(context, event) / 100f
            }
        }
    }

    private fun loadFromCustomFile(context: Context, event: SoundEvent): Int? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val path = prefs.getString("custom_path_${event.name}", null) ?: return null
        val file = File(path)
        if (!file.exists()) return null
        return soundPool?.load(file.absolutePath, 1)
    }

    private fun loadFromAssets(context: Context, event: SoundEvent): Int? {
        val extensions = listOf("", ".ogg", ".mp3")
        val baseName = event.fileName.substringBeforeLast(".")
        for (ext in extensions) {
            val candidate = if (ext.isEmpty()) event.fileName else "$baseName$ext"
            try {
                val afd = context.assets.openFd("sounds/$candidate")
                return soundPool?.load(afd, 1)
            } catch (_: Exception) {
                // Fallback to next extension or synthesized audio
            }
        }
        return null
    }

    private fun loadSynthesizedFallback(context: Context, event: SoundEvent): Int? {
        val file = File(context.cacheDir, "synth_${event.fileName}")
        if (!file.exists()) {
            writeSciFiWav(file, event.startHz, event.endHz, event.durationMs)
        }
        return soundPool?.load(file.absolutePath, 1)
    }

    fun play(context: Context, event: SoundEvent, forcePlay: Boolean = false) {
        if (!initialized) init(context)
        if (!forcePlay && !isEnabled(context, event)) return

        val volume = getVolumePercent(context, event) / 100f
        if (volume <= 0f) return

        val id = soundIds[event] ?: return
        soundPool?.play(id, volume, volume, 1, 0, 1.0f)
    }

    private fun writeSciFiWav(file: File, startHz: Double, endHz: Double, durationMs: Int) {
        val sampleRate = 44100
        val numSamples = (sampleRate * durationMs) / 1000
        val pcmData = ByteArray(numSamples * 2)
        var phase = 0.0

        for (i in 0 until numSamples) {
            val progress = i.toDouble() / numSamples
            val freq = startHz + (endHz - startHz) * progress
            phase += 2.0 * PI * freq / sampleRate

            val fadeIn = (i / (numSamples * 0.12)).coerceAtMost(1.0)
            val fadeOut = ((numSamples - i) / (numSamples * 0.35)).coerceAtMost(1.0)
            val envelope = fadeIn * fadeOut

            val wave = (sin(phase) * 0.75 + sin(phase * 2.0) * 0.25) * envelope
            val sample = (wave * 24000).toInt().coerceIn(-32768, 32767)
            pcmData[i * 2] = (sample and 0xFF).toByte()
            pcmData[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
        }

        FileOutputStream(file).use { out ->
            val dataSize = pcmData.size
            val chunkSize = 36 + dataSize
            out.write("RIFF".toByteArray())
            out.writeIntLE(chunkSize)
            out.write("WAVE".toByteArray())
            out.write("fmt ".toByteArray())
            out.writeIntLE(16)
            out.writeShortLE(1)
            out.writeShortLE(1)
            out.writeIntLE(sampleRate)
            out.writeIntLE(sampleRate * 2)
            out.writeShortLE(2)
            out.writeShortLE(16)
            out.write("data".toByteArray())
            out.writeIntLE(dataSize)
            out.write(pcmData)
        }
    }

    private fun FileOutputStream.writeIntLE(v: Int) {
        write(
            byteArrayOf(
                (v and 0xFF).toByte(),
                ((v shr 8) and 0xFF).toByte(),
                ((v shr 16) and 0xFF).toByte(),
                ((v shr 24) and 0xFF).toByte()
            )
        )
    }

    private fun FileOutputStream.writeShortLE(v: Int) {
        write(byteArrayOf((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte()))
    }
}
