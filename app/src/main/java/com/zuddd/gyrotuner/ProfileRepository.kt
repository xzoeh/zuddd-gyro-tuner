package com.zuddd.gyrotuner

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class ScopeSet(
    val tppNoScope: Int = 100,
    val redDot: Int = 60,
    val scope2x: Int = 55,
    val scope3x: Int = 45,
    val scope4x: Int = 35,
    val scope6x: Int = 25,
    val scope8x: Int = 15
)

data class TunerProfile(
    val deviceName: String,
    val mode: String = "PUBG Flash (5 Jari)",
    val ads: ScopeSet = ScopeSet(),
    val gyro: ScopeSet = ScopeSet(
        tppNoScope = 300,
        redDot = 280,
        scope2x = 260,
        scope3x = 240,
        scope4x = 200,
        scope6x = 120,
        scope8x = 80
    ),
    val adsGyro: ScopeSet = ScopeSet(
        tppNoScope = 300,
        redDot = 280,
        scope2x = 260,
        scope3x = 240,
        scope4x = 200,
        scope6x = 120,
        scope8x = 80
    )
)

class ProfileRepository(context: Context) {
    private val prefs = context.getSharedPreferences("zuddd_gyro_tuner_prefs", Context.MODE_PRIVATE)

    companion object {
        const val DEFAULT_DEVICE = "Samsung Galaxy A35 5G"
        const val STEP_PERCENT = 1
        private const val KEY_ACTIVE_DEVICE = "active_device"
        private const val KEY_PROFILES_JSON = "profiles_json"
    }

    fun getActiveDevice(): String {
        val saved = prefs.getString(KEY_ACTIVE_DEVICE, null)
        if (!saved.isNullOrBlank()) return saved
        ensureDefaultProfiles()
        return DEFAULT_DEVICE
    }

    fun setActiveDevice(deviceName: String) {
        prefs.edit().putString(KEY_ACTIVE_DEVICE, deviceName).apply()
    }

    fun getProfiles(): MutableList<TunerProfile> {
        val raw = prefs.getString(KEY_PROFILES_JSON, null) ?: return ensureDefaultProfiles()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<TunerProfile>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    TunerProfile(
                        deviceName = obj.optString("deviceName", DEFAULT_DEVICE),
                        mode = obj.optString("mode", "PUBG Flash (5 Jari)"),
                        ads = obj.optJSONObject("ads").toScopeSet(ScopeSet()),
                        gyro = obj.optJSONObject("gyro").toScopeSet(ScopeSet()),
                        adsGyro = obj.optJSONObject("adsGyro").toScopeSet(ScopeSet())
                    )
                )
            }
            if (list.isEmpty()) ensureDefaultProfiles() else list
        } catch (_: Exception) {
            ensureDefaultProfiles()
        }
    }

    fun saveProfile(profile: TunerProfile) {
        val list = getProfiles()
        val idx = list.indexOfFirst { it.deviceName.equals(profile.deviceName, ignoreCase = true) }
        if (idx >= 0) list[idx] = profile else list.add(profile)
        persist(list)
    }

    fun adjustValue(
        deviceName: String,
        section: String,
        scopeKey: String,
        delta: Int = STEP_PERCENT
    ): TunerProfile {
        val current = getProfiles().firstOrNull { it.deviceName == deviceName }
            ?: TunerProfile(deviceName = deviceName)

        fun updateSet(set: ScopeSet): ScopeSet {
            fun clamp(v: Int) = (v + delta).coerceIn(0, 400)
            return when (scopeKey) {
                "tppNoScope" -> set.copy(tppNoScope = clamp(set.tppNoScope))
                "redDot" -> set.copy(redDot = clamp(set.redDot))
                "scope2x" -> set.copy(scope2x = clamp(set.scope2x))
                "scope3x" -> set.copy(scope3x = clamp(set.scope3x))
                "scope4x" -> set.copy(scope4x = clamp(set.scope4x))
                "scope6x" -> set.copy(scope6x = clamp(set.scope6x))
                "scope8x" -> set.copy(scope8x = clamp(set.scope8x))
                else -> set
            }
        }

        val updated = when (section) {
            "ads" -> current.copy(ads = updateSet(current.ads))
            "gyro" -> current.copy(gyro = updateSet(current.gyro))
            else -> current.copy(adsGyro = updateSet(current.adsGyro))
        }
        saveProfile(updated)
        return updated
    }

    fun buildSummaryText(profile: TunerProfile): String = buildString {
        appendLine("=== ZUDDD GYRO TUNER (STEP 1%) ===")
        appendLine("Device : ${profile.deviceName}")
        appendLine("Mode   : ${profile.mode}")
        appendLine()
        appendLine("[ADS]")
        appendLine(formatSet(profile.ads))
        appendLine()
        appendLine("[GYROSCOPE]")
        appendLine(formatSet(profile.gyro))
        appendLine()
        appendLine("[ADS GYROSCOPE]")
        appendLine(formatSet(profile.adsGyro))
    }.trim()

    private fun formatSet(s: ScopeSet): String =
        "TPP:${s.tppNoScope}% | RD:${s.redDot}% | 2x:${s.scope2x}% | 3x:${s.scope3x}% | 4x:${s.scope4x}% | 6x:${s.scope6x}% | 8x:${s.scope8x}%"

    private fun ensureDefaultProfiles(): MutableList<TunerProfile> {
        val defaults = mutableListOf(
            TunerProfile(deviceName = DEFAULT_DEVICE, mode = "PUBG Flash (5 Jari)"),
            TunerProfile(deviceName = "PUBG Mobile Baseline", mode = "PUBG Mobile (5 Jari)")
        )
        persist(defaults)
        return defaults
    }

    private fun persist(list: List<TunerProfile>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("deviceName", p.deviceName)
                    put("mode", p.mode)
                    put("ads", p.ads.toJson())
                    put("gyro", p.gyro.toJson())
                    put("adsGyro", p.adsGyro.toJson())
                }
            )
        }
        prefs.edit().putString(KEY_PROFILES_JSON, arr.toString()).apply()
    }

    private fun ScopeSet.toJson() = JSONObject().apply {
        put("tppNoScope", tppNoScope)
        put("redDot", redDot)
        put("scope2x", scope2x)
        put("scope3x", scope3x)
        put("scope4x", scope4x)
        put("scope6x", scope6x)
        put("scope8x", scope8x)
    }

    private fun JSONObject?.toScopeSet(fallback: ScopeSet): ScopeSet {
        if (this == null) return fallback
        return ScopeSet(
            tppNoScope = optInt("tppNoScope", fallback.tppNoScope),
            redDot = optInt("redDot", fallback.redDot),
            scope2x = optInt("scope2x", fallback.scope2x),
            scope3x = optInt("scope3x", fallback.scope3x),
            scope4x = optInt("scope4x", fallback.scope4x),
            scope6x = optInt("scope6x", fallback.scope6x),
            scope8x = optInt("scope8x", fallback.scope8x)
        )
    }
}
