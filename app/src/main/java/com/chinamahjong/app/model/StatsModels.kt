package com.chinamahjong.app.model

enum class AiDifficulty(val chineseName: String, val description: String) {
    CASUAL("休闲", "出牌较随意，适合轻松体验各地规则"),
    STANDARD("标准", "注重进张与听牌速度，攻守均衡"),
    MASTER("大师", "精算向听与大牌番型，会防听防点炮")
}

enum class GameSpeed(val chineseName: String, val aiDelayMs: Long) {
    NORMAL("舒适", 700L),
    FAST("畅快", 340L)
}

data class AppSettings(
    val aiDifficulty: AiDifficulty = AiDifficulty.STANDARD,
    val gameSpeed: GameSpeed = GameSpeed.NORMAL,
    val baseStakeMultiplier: Int = 1,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val showTingHints: Boolean = true,
    val playerNickname: String = "雀友",
    val lastLanHostIp: String = ""
)

data class RuleStats(
    val ruleSetId: RuleSetId,
    val gamesPlayed: Int = 0,
    val wins: Int = 0,
    val ziMoWins: Int = 0,
    val highestFan: Int = 0,
    val netScore: Int = 0
) {
    val winRatePercent: Int
        get() = if (gamesPlayed == 0) 0 else (wins * 100) / gamesPlayed
}

data class RoundHistoryRecord(
    val timestampMs: Long,
    val ruleSetId: RuleSetId,
    val outcomeLabel: String,
    val topFanName: String,
    val totalFan: Int,
    val scoreDelta: Int,
    val remainingBankroll: Int
)

data class PlayerProfile(
    val bankroll: Int = 10000,
    val statsByRule: Map<RuleSetId, RuleStats> = RuleSetId.entries.associateWith { RuleStats(it) },
    val recentHistory: List<RoundHistoryRecord> = emptyList(),
    val rescueCount: Int = 0
) {
    val totalGames: Int
        get() = statsByRule.values.sumOf { it.gamesPlayed }

    val totalWins: Int
        get() = statsByRule.values.sumOf { it.wins }

    val overallWinRatePercent: Int
        get() = if (totalGames == 0) 0 else (totalWins * 100) / totalGames
}
