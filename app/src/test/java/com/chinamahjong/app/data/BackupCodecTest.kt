package com.chinamahjong.app.data

import com.chinamahjong.app.model.AiDifficulty
import com.chinamahjong.app.model.AppSettings
import com.chinamahjong.app.model.GameSpeed
import com.chinamahjong.app.model.PlayerProfile
import com.chinamahjong.app.model.RoundHistoryRecord
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.RuleStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    private fun sampleProfile(): PlayerProfile {
        val stats = RuleSetId.entries.associateWith { rule ->
            RuleStats(
                ruleSetId = rule,
                gamesPlayed = rule.ordinal + 2,
                wins = rule.ordinal + 1,
                ziMoWins = 1,
                highestFan = (rule.ordinal + 1) * 3,
                netScore = (rule.ordinal - 3) * 450
            )
        }
        val history = (1..50).map { i ->
            val rule = RuleSetId.entries[i % RuleSetId.entries.size]
            RoundHistoryRecord(
                timestampMs = 1766000000000L + i * 60_000L,
                ruleSetId = rule,
                outcomeLabel = if (i % 2 == 0) "自摸胡" else "接炮胡 \"测试\"",
                topFanName = "清一色/龙七对",
                totalFan = 4 + (i % 6),
                scoreDelta = if (i % 2 == 0) 800 else -200,
                remainingBankroll = 10000 + i * 100
            )
        }.reversed()

        return PlayerProfile(
            bankroll = 18650,
            statsByRule = stats,
            recentHistory = history,
            rescueCount = 2
        )
    }

    private fun sampleSettings(): AppSettings = AppSettings(
        aiDifficulty = AiDifficulty.MASTER,
        gameSpeed = GameSpeed.FAST,
        baseStakeMultiplier = 3,
        soundEnabled = false,
        hapticsEnabled = true,
        showTingHints = false
    )

    @Test
    fun jsonRoundTrip_preservesAllRulesetsHistoryAndSettings() {
        val profile = sampleProfile()
        val settings = sampleSettings()
        val exportedAt = 1766211600000L

        val json = BackupCodec.exportToJson(profile, settings, exportedAt)
        val result = BackupCodec.parseFromJson(json)
        assertTrue("Expected Success, got $result", result is BackupParseResult.Success)
        val payload = (result as BackupParseResult.Success).payload

        assertEquals(BackupCodec.SCHEMA_VERSION, payload.schemaVersion)
        assertEquals(exportedAt, payload.exportedAtMs)
        assertEquals(profile, payload.profile)
        assertEquals(settings, payload.settings)
    }

    @Test
    fun backupCodeRoundTrip_toleratesWhitespaceAndNewlines() {
        val profile = sampleProfile()
        val settings = sampleSettings()
        val code = BackupCodec.encodeToBackupCode(profile, settings, 1766211600000L)
        assertTrue(code.startsWith(BackupCodec.BACKUP_CODE_PREFIX))

        // Simulate chat app wrapping lines
        val wrapped = code.chunked(40).joinToString("\n  ")
        val result = BackupCodec.decodeFromBackupCode("  $wrapped \n")
        assertTrue("Expected Success, got $result", result is BackupParseResult.Success)
        val payload = (result as BackupParseResult.Success).payload
        assertEquals(profile, payload.profile)
        assertEquals(settings, payload.settings)
    }

    @Test
    fun tamperedChecksumAndCorruptedInput_rejectedCleanly() {
        val json = BackupCodec.exportToJson(sampleProfile(), sampleSettings(), 1766211600000L)
        val tampered = json.replace("\"bankroll\":18650", "\"bankroll\":999999")
        val tamperedResult = BackupCodec.parseFromJson(tampered)
        assertTrue(tamperedResult is BackupParseResult.Error)

        val wrongApp = json.replace(BackupCodec.APP_ID, "com.other.app")
        assertTrue(BackupCodec.parseFromJson(wrongApp) is BackupParseResult.Error)

        val futureVer = json.replace("\"schemaVersion\":1", "\"schemaVersion\":99")
        assertTrue(BackupCodec.parseFromJson(futureVer) is BackupParseResult.Error)

        assertTrue(BackupCodec.decodeFromBackupCode("   ") is BackupParseResult.Error)
        assertTrue(BackupCodec.decodeFromBackupCode("NOT_A_BACKUP") is BackupParseResult.Error)
        assertTrue(BackupCodec.decodeFromBackupCode("ZHMJ1:!!!broken!!!") is BackupParseResult.Error)
    }

    @Test
    fun mergeProfiles_sumsStatsDeduplicatesHistoryAndCapsAt50() {
        val sharedRec = RoundHistoryRecord(
            timestampMs = 5000L,
            ruleSetId = RuleSetId.SICHUAN_XUEZHAN,
            outcomeLabel = "自摸胡",
            topFanName = "清一色",
            totalFan = 4,
            scoreDelta = 800,
            remainingBankroll = 10800
        )
        val curHist = listOf(sharedRec) + (1..30).map { i ->
            RoundHistoryRecord(1000L + i, RuleSetId.GUOBIAO, "胡", "清龙", 16, 300, 10000 + i)
        }
        val incHist = listOf(sharedRec) + (31..60).map { i ->
            RoundHistoryRecord(2000L + i, RuleSetId.BEIJING_MAHJONG, "自摸胡", "捉五魁", 3, 200, 12000 + i)
        }

        val current = PlayerProfile(
            bankroll = 12000,
            statsByRule = mapOf(
                RuleSetId.SICHUAN_XUEZHAN to RuleStats(RuleSetId.SICHUAN_XUEZHAN, 5, 2, 1, 3, 400)
            ),
            recentHistory = curHist,
            rescueCount = 1
        )
        val incoming = PlayerProfile(
            bankroll = 15500,
            statsByRule = mapOf(
                RuleSetId.SICHUAN_XUEZHAN to RuleStats(RuleSetId.SICHUAN_XUEZHAN, 4, 3, 2, 6, 900)
            ),
            recentHistory = incHist,
            rescueCount = 2
        )

        val merged = BackupCodec.mergeProfiles(current, incoming)
        assertEquals(15500, merged.bankroll)
        assertEquals(3, merged.rescueCount)
        val sc = merged.statsByRule.getValue(RuleSetId.SICHUAN_XUEZHAN)
        assertEquals(9, sc.gamesPlayed)
        assertEquals(5, sc.wins)
        assertEquals(3, sc.ziMoWins)
        assertEquals(6, sc.highestFan)
        assertEquals(1300, sc.netScore)

        assertEquals(BackupCodec.MAX_HISTORY_RECORDS, merged.recentHistory.size)
        // Shared record should appear only once and be first (timestamp 5000L is highest)
        assertEquals(1, merged.recentHistory.count { it.timestampMs == 5000L })
        assertEquals(5000L, merged.recentHistory.first().timestampMs)
    }
}
