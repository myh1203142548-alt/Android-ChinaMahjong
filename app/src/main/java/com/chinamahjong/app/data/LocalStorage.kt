package com.chinamahjong.app.data

import android.content.Context
import com.chinamahjong.app.model.AiDifficulty
import com.chinamahjong.app.model.AppSettings
import com.chinamahjong.app.model.GameSpeed
import com.chinamahjong.app.model.PlayerProfile
import com.chinamahjong.app.model.RoundHistoryRecord
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.RuleStats
import org.json.JSONArray
import org.json.JSONObject

class LocalStorage(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        "china_mahjong_prefs",
        Context.MODE_PRIVATE
    )

    fun loadSettings(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return try {
            val obj = JSONObject(raw)
            AppSettings(
                aiDifficulty = AiDifficulty.entries.firstOrNull {
                    it.name == obj.optString("aiDifficulty")
                } ?: AiDifficulty.STANDARD,
                gameSpeed = GameSpeed.entries.firstOrNull {
                    it.name == obj.optString("gameSpeed")
                } ?: GameSpeed.NORMAL,
                baseStakeMultiplier = obj.optInt("baseStakeMultiplier", 1).coerceIn(1, 5),
                soundEnabled = obj.optBoolean("soundEnabled", true),
                hapticsEnabled = obj.optBoolean("hapticsEnabled", true),
                showTingHints = obj.optBoolean("showTingHints", true),
                playerNickname = obj.optString("playerNickname", "雀友").ifBlank { "雀友" }.take(10),
                lastLanHostIp = obj.optString("lastLanHostIp", "").trim()
            )
        } catch (_: Throwable) {
            AppSettings()
        }
    }

    fun saveSettings(settings: AppSettings) {
        val obj = JSONObject().apply {
            put("aiDifficulty", settings.aiDifficulty.name)
            put("gameSpeed", settings.gameSpeed.name)
            put("baseStakeMultiplier", settings.baseStakeMultiplier)
            put("soundEnabled", settings.soundEnabled)
            put("hapticsEnabled", settings.hapticsEnabled)
            put("showTingHints", settings.showTingHints)
            put("playerNickname", settings.playerNickname)
            put("lastLanHostIp", settings.lastLanHostIp)
        }
        prefs.edit().putString(KEY_SETTINGS, obj.toString()).apply()
    }

    fun loadProfile(): PlayerProfile {
        val raw = prefs.getString(KEY_PROFILE, null) ?: return PlayerProfile()
        return try {
            val obj = JSONObject(raw)
            val bankroll = obj.optInt("bankroll", 10000)
            val rescueCount = obj.optInt("rescueCount", 0)

            val statsMap = RuleSetId.entries.associateWith { RuleStats(it) }.toMutableMap()
            val statsObj = obj.optJSONObject("statsByRule")
            if (statsObj != null) {
                for (rule in RuleSetId.entries) {
                    val rObj = statsObj.optJSONObject(rule.id) ?: continue
                    statsMap[rule] = RuleStats(
                        ruleSetId = rule,
                        gamesPlayed = rObj.optInt("gamesPlayed", 0),
                        wins = rObj.optInt("wins", 0),
                        ziMoWins = rObj.optInt("ziMoWins", 0),
                        highestFan = rObj.optInt("highestFan", 0),
                        netScore = rObj.optInt("netScore", 0)
                    )
                }
            }

            val historyList = mutableListOf<RoundHistoryRecord>()
            val arr = obj.optJSONArray("recentHistory")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val rule = RuleSetId.entries.firstOrNull {
                        it.id == item.optString("ruleSetId")
                    } ?: continue
                    historyList.add(
                        RoundHistoryRecord(
                            timestampMs = item.optLong("timestampMs", 0L),
                            ruleSetId = rule,
                            outcomeLabel = item.optString("outcomeLabel", ""),
                            topFanName = item.optString("topFanName", ""),
                            totalFan = item.optInt("totalFan", 0),
                            scoreDelta = item.optInt("scoreDelta", 0),
                            remainingBankroll = item.optInt("remainingBankroll", bankroll)
                        )
                    )
                }
            }

            PlayerProfile(
                bankroll = bankroll,
                statsByRule = statsMap,
                recentHistory = historyList,
                rescueCount = rescueCount
            )
        } catch (_: Throwable) {
            PlayerProfile()
        }
    }

    fun saveProfile(profile: PlayerProfile) {
        val statsObj = JSONObject()
        for ((rule, st) in profile.statsByRule) {
            statsObj.put(
                rule.id,
                JSONObject().apply {
                    put("gamesPlayed", st.gamesPlayed)
                    put("wins", st.wins)
                    put("ziMoWins", st.ziMoWins)
                    put("highestFan", st.highestFan)
                    put("netScore", st.netScore)
                }
            )
        }

        val histArr = JSONArray()
        for (rec in profile.recentHistory.take(BackupCodec.MAX_HISTORY_RECORDS)) {
            histArr.put(
                JSONObject().apply {
                    put("timestampMs", rec.timestampMs)
                    put("ruleSetId", rec.ruleSetId.id)
                    put("outcomeLabel", rec.outcomeLabel)
                    put("topFanName", rec.topFanName)
                    put("totalFan", rec.totalFan)
                    put("scoreDelta", rec.scoreDelta)
                    put("remainingBankroll", rec.remainingBankroll)
                }
            )
        }

        val obj = JSONObject().apply {
            put("bankroll", profile.bankroll)
            put("rescueCount", profile.rescueCount)
            put("statsByRule", statsObj)
            put("recentHistory", histArr)
        }
        prefs.edit().putString(KEY_PROFILE, obj.toString()).apply()
    }

    fun clearStats() {
        val empty = PlayerProfile()
        saveProfile(empty)
    }

    fun loadSavedGame(): SavedGameSnapshot? {
        val raw = prefs.getString(KEY_SAVED_GAME, null) ?: return null
        return SavedGameCodec.decode(raw)
    }

    fun saveSavedGame(snapshot: SavedGameSnapshot) {
        val encoded = SavedGameCodec.encode(snapshot) ?: return
        prefs.edit().putString(KEY_SAVED_GAME, encoded).apply()
    }

    fun clearSavedGame() {
        prefs.edit().remove(KEY_SAVED_GAME).apply()
    }

    companion object {
        private const val KEY_SETTINGS = "settings_json"
        private const val KEY_PROFILE = "profile_json"
        private const val KEY_SAVED_GAME = "saved_game_json"
    }
}
