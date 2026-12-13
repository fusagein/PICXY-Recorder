package com.picxy.recorder.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class AudioFormatOption(val label: String, val ext: String, val mime: String) {
    M4A("M4A (AAC)", "m4a", "audio/mp4"),
    WAV("WAV (PCM)", "wav", "audio/wav")
}

data class RecorderSettings(
    val format: AudioFormatOption = AudioFormatOption.M4A,
    val sampleRate: Int = 44100,
    val bitrateKbps: Int = 192,
    val namePrefix: String = "Recording",
    val keepScreenOn: Boolean = true,
    val defaultSpeed: Float = 1.0f,
    val hapticsEnabled: Boolean = true
)

data class RecordingBookmark(
    val timeMs: Long,
    val label: String
)

data class RecordingItem(
    val id: String,
    val title: String,
    val filePath: String,
    val format: AudioFormatOption,
    val sampleRate: Int,
    val bitrateKbps: Int,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val createdAt: Long,
    val isFavorite: Boolean = false,
    val waveform: List<Float> = emptyList(),
    val bookmarks: List<RecordingBookmark> = emptyList()
)

class RecorderStorage(private val context: Context) {
    private val prefs = context.getSharedPreferences("picxy_recorder_prefs", Context.MODE_PRIVATE)

    fun recordingsDir(): File {
        return File(context.filesDir, "recordings").apply { mkdirs() }
    }

    fun loadSettings(): RecorderSettings {
        return RecorderSettings(
            format = runCatching {
                AudioFormatOption.valueOf(prefs.getString("format", AudioFormatOption.M4A.name)!!)
            }.getOrDefault(AudioFormatOption.M4A),
            sampleRate = prefs.getInt("sample_rate", 44100),
            bitrateKbps = prefs.getInt("bitrate_kbps", 192),
            namePrefix = prefs.getString("name_prefix", "Recording") ?: "Recording",
            keepScreenOn = prefs.getBoolean("keep_screen_on", true),
            defaultSpeed = prefs.getFloat("default_speed", 1.0f),
            hapticsEnabled = prefs.getBoolean("haptics", true)
        )
    }

    fun saveSettings(s: RecorderSettings) {
        prefs.edit()
            .putString("format", s.format.name)
            .putInt("sample_rate", s.sampleRate)
            .putInt("bitrate_kbps", s.bitrateKbps)
            .putString("name_prefix", s.namePrefix)
            .putBoolean("keep_screen_on", s.keepScreenOn)
            .putFloat("default_speed", s.defaultSpeed)
            .putBoolean("haptics", s.hapticsEnabled)
            .apply()
    }

    fun loadRecordings(): List<RecordingItem> {
        val raw = prefs.getString("recordings_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val path = o.getString("filePath")
                    val f = File(path)
                    if (!f.exists()) continue
                    val wfArr = o.optJSONArray("waveform") ?: JSONArray()
                    val wf = buildList {
                        for (j in 0 until wfArr.length()) add(wfArr.getDouble(j).toFloat())
                    }
                    val bmArr = o.optJSONArray("bookmarks") ?: JSONArray()
                    val bms = buildList {
                        for (j in 0 until bmArr.length()) {
                            val b = bmArr.getJSONObject(j)
                            add(RecordingBookmark(b.getLong("timeMs"), b.optString("label", "Mark")))
                        }
                    }
                    add(
                        RecordingItem(
                            id = o.getString("id"),
                            title = o.getString("title"),
                            filePath = path,
                            format = runCatching { AudioFormatOption.valueOf(o.getString("format")) }
                                .getOrDefault(AudioFormatOption.M4A),
                            sampleRate = o.optInt("sampleRate", 44100),
                            bitrateKbps = o.optInt("bitrateKbps", 192),
                            durationMs = o.optLong("durationMs", 0L),
                            fileSizeBytes = f.length(),
                            createdAt = o.optLong("createdAt", f.lastModified()),
                            isFavorite = o.optBoolean("isFavorite", false),
                            waveform = wf,
                            bookmarks = bms
                        )
                    )
                }
            }.sortedByDescending { it.createdAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveRecordings(items: List<RecordingItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            val wfArr = JSONArray()
            item.waveform.forEach { wfArr.put(it.toDouble()) }
            val bmArr = JSONArray()
            item.bookmarks.forEach { bm ->
                bmArr.put(JSONObject().apply {
                    put("timeMs", bm.timeMs)
                    put("label", bm.label)
                })
            }
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("filePath", item.filePath)
                    put("format", item.format.name)
                    put("sampleRate", item.sampleRate)
                    put("bitrateKbps", item.bitrateKbps)
                    put("durationMs", item.durationMs)
                    put("fileSizeBytes", item.fileSizeBytes)
                    put("createdAt", item.createdAt)
                    put("isFavorite", item.isFavorite)
                    put("waveform", wfArr)
                    put("bookmarks", bmArr)
                }
            )
        }
        prefs.edit().putString("recordings_json", arr.toString()).apply()
    }

    fun nextAutoTitle(prefix: String, existing: List<RecordingItem>): String {
        val num = existing.size + 1
        return String.format(java.util.Locale.US, "%s %02d", prefix.ifBlank { "Recording" }, num)
    }
}
