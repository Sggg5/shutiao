package com.friescraft.spatial.game

import android.content.Context

class ScoreStore(context: Context) {
    private val prefs = context.getSharedPreferences("friescraft_spatial_prefs", Context.MODE_PRIVATE)

    fun loadLang(): Lang {
        val raw = prefs.getString("lang", null)
        return if (raw == "EN") Lang.EN else Lang.ZH
    }

    fun saveLang(lang: Lang) {
        prefs.edit().putString("lang", lang.name).apply()
    }

    fun loadBestRecords(): Map<Int, BestRecord> {
        val map = mutableMapOf<Int, BestRecord>()
        for (i in DIFFICULTY_LEVELS.indices) {
            val fries = prefs.getInt("best_fries_$i", -1)
            val height = prefs.getFloat("best_height_$i", -1f)
            if (fries > 0 && height > 0f) {
                map[i] = BestRecord(fries = fries, height = height)
            }
        }
        return map
    }

    fun saveBestRecord(levelIndex: Int, record: BestRecord) {
        prefs.edit()
            .putInt("best_fries_$levelIndex", record.fries)
            .putFloat("best_height_$levelIndex", record.height)
            .apply()
    }
}
