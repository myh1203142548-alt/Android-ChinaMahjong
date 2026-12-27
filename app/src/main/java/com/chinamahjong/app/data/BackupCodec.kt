package com.chinamahjong.app.data

import com.chinamahjong.app.model.AiDifficulty
import com.chinamahjong.app.model.AppSettings
import com.chinamahjong.app.model.GameSpeed
import com.chinamahjong.app.model.PlayerProfile
import com.chinamahjong.app.model.RoundHistoryRecord
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.RuleStats
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class BackupPayload(
    val schemaVersion: Int,
    val exportedAtMs: Long,
    val profile: PlayerProfile,
    val settings: AppSettings
)

sealed class BackupParseResult {
    data class Success(val payload: BackupPayload) : BackupParseResult()
    data class Error(val message: String) : BackupParseResult()
}

enum class RestoreMode {
    REPLACE,
    MERGE
}

object BackupCodec {
    const val APP_ID = "com.chinamahjong.app"
    const val SCHEMA_VERSION = 1
    const val BACKUP_CODE_PREFIX = "ZHMJ1:"
    const val MAX_HISTORY_RECORDS = 50
    private const val MAX_DECOMPRESSED_BYTES = 1_048_576

    fun exportToJson(
        profile: PlayerProfile,
        settings: AppSettings,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val canonicalPayload = buildCanonicalPayloadJson(profile, settings)
        val checksum = sha256Hex(canonicalPayload)
        return buildString {
            append('{')
            append("\"appId\":")
            appendJsonString(this, APP_ID)
            append(",\"schemaVersion\":")
            append(SCHEMA_VERSION)
            append(",\"exportedAtMs\":")
            append(exportedAtMs)
            append(",\"checksum\":")
            appendJsonString(this, checksum)
            append(",\"payload\":")
            append(canonicalPayload)
            append('}')
        }
    }

    fun encodeToBackupCode(
        profile: PlayerProfile,
        settings: AppSettings,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val jsonBytes = exportToJson(profile, settings, exportedAtMs).toByteArray(Charsets.UTF_8)
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { gzip ->
            gzip.write(jsonBytes)
        }
        return BACKUP_CODE_PREFIX + Base64Url.encode(bos.toByteArray())
    }

    fun decodeFromBackupCode(rawInput: String): BackupParseResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return BackupParseResult.Error("备份内容为空，请先粘贴备份码或选择备份文件")
        }
        if (trimmed.startsWith("{")) {
            return parseFromJson(trimmed)
        }
        if (!trimmed.startsWith(BACKUP_CODE_PREFIX)) {
            return BackupParseResult.Error("无法识别备份格式：应以 $BACKUP_CODE_PREFIX 开头或为有效 JSON 文件")
        }
        val compactBody = trimmed.removePrefix(BACKUP_CODE_PREFIX)
            .filterNot { it.isWhitespace() }
        val compressed = try {
            Base64Url.decode(compactBody)
        } catch (_: IllegalArgumentException) {
            return BackupParseResult.Error("备份码字符已损坏或被截断，请重新完整复制")
        }
        val decompressedBytes = try {
            val out = ByteArrayOutputStream()
            GZIPInputStream(ByteArrayInputStream(compressed)).use { gzip ->
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val n = gzip.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_DECOMPRESSED_BYTES) {
                        return BackupParseResult.Error("备份数据体积异常，已拒绝导入")
                    }
                    out.write(buf, 0, n)
                }
            }
            out.toByteArray()
        } catch (_: Throwable) {
            return BackupParseResult.Error("备份码解压失败，请确认未遗漏开头或结尾字符")
        }
        return parseFromJson(String(decompressedBytes, Charsets.UTF_8))
    }

    @Suppress("UNCHECKED_CAST")
    fun parseFromJson(raw: String): BackupParseResult {
        val root = try {
            MiniJson.parse(raw) as? Map<String, Any?>
                ?: return BackupParseResult.Error("备份文件格式错误：根节点必须是 JSON 对象")
        } catch (_: Throwable) {
            return BackupParseResult.Error("备份文件不是合法的 JSON 格式")
        }

        val appId = root["appId"] as? String
        if (appId != APP_ID) {
            return BackupParseResult.Error("该文件不是《中华麻将馆》的备份文件")
        }

        val version = (root["schemaVersion"] as? Number)?.toInt()
            ?: return BackupParseResult.Error("备份文件缺少版本号")
        if (version !in 1..SCHEMA_VERSION) {
            return BackupParseResult.Error("备份版本（v$version）高于当前应用支持的版本，请先更新应用")
        }

        val exportedAtMs = (root["exportedAtMs"] as? Number)?.toLong() ?: 0L
        val expectedChecksum = root["checksum"] as? String
            ?: return BackupParseResult.Error("备份文件缺少校验码")

        val payloadMap = root["payload"] as? Map<String, Any?>
            ?: return BackupParseResult.Error("备份文件缺少对局数据内容")
        val profileMap = payloadMap["profile"] as? Map<String, Any?>
            ?: return BackupParseResult.Error("备份文件缺少玩家战绩数据")
        val settingsMap = payloadMap["settings"] as? Map<String, Any?>
            ?: return BackupParseResult.Error("备份文件缺少设置数据")

        val profile = parseProfile(profileMap)
        val settings = parseSettings(settingsMap)

        val actualChecksum = sha256Hex(buildCanonicalPayloadJson(profile, settings))
        if (!actualChecksum.equals(expectedChecksum, ignoreCase = true)) {
            return BackupParseResult.Error("校验失败：备份数据可能已损坏或被修改")
        }

        return BackupParseResult.Success(
            BackupPayload(
                schemaVersion = version,
                exportedAtMs = exportedAtMs,
                profile = profile,
                settings = settings
            )
        )
    }

    fun mergeProfiles(current: PlayerProfile, incoming: PlayerProfile): PlayerProfile {
        val mergedStats = RuleSetId.entries.associateWith { ruleId ->
            val cur = current.statsByRule[ruleId] ?: RuleStats(ruleId)
            val inc = incoming.statsByRule[ruleId] ?: RuleStats(ruleId)
            RuleStats(
                ruleSetId = ruleId,
                gamesPlayed = cur.gamesPlayed + inc.gamesPlayed,
                wins = cur.wins + inc.wins,
                ziMoWins = cur.ziMoWins + inc.ziMoWins,
                highestFan = maxOf(cur.highestFan, inc.highestFan),
                netScore = cur.netScore + inc.netScore
            )
        }

        val mergedHistory = (current.recentHistory + incoming.recentHistory)
            .distinctBy { Triple(it.timestampMs, it.ruleSetId, it.scoreDelta) }
            .sortedByDescending { it.timestampMs }
            .take(MAX_HISTORY_RECORDS)

        return PlayerProfile(
            bankroll = maxOf(current.bankroll, incoming.bankroll),
            statsByRule = mergedStats,
            recentHistory = mergedHistory,
            rescueCount = current.rescueCount + incoming.rescueCount
        )
    }

    fun suggestBackupFileName(nowMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
        return "zhonghua_mahjong_backup_${fmt.format(Date(nowMs))}.json"
    }

    fun formatExportTime(timestampMs: Long): String {
        if (timestampMs <= 0L) return "未知时间"
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        return fmt.format(Date(timestampMs))
    }

    private fun buildCanonicalPayloadJson(profile: PlayerProfile, settings: AppSettings): String {
        return buildString {
            append("{\"profile\":{\"bankroll\":")
            append(profile.bankroll)
            append(",\"rescueCount\":")
            append(profile.rescueCount)
            append(",\"statsByRule\":{")
            RuleSetId.entries.forEachIndexed { idx, rule ->
                if (idx > 0) append(',')
                val st = profile.statsByRule[rule] ?: RuleStats(rule)
                appendJsonString(this, rule.id)
                append(":{\"gamesPlayed\":")
                append(st.gamesPlayed)
                append(",\"wins\":")
                append(st.wins)
                append(",\"ziMoWins\":")
                append(st.ziMoWins)
                append(",\"highestFan\":")
                append(st.highestFan)
                append(",\"netScore\":")
                append(st.netScore)
                append('}')
            }
            append("},\"recentHistory\":[")
            val hist = profile.recentHistory.take(MAX_HISTORY_RECORDS)
            hist.forEachIndexed { idx, rec ->
                if (idx > 0) append(',')
                append("{\"timestampMs\":")
                append(rec.timestampMs)
                append(",\"ruleSetId\":")
                appendJsonString(this, rec.ruleSetId.id)
                append(",\"outcomeLabel\":")
                appendJsonString(this, rec.outcomeLabel)
                append(",\"topFanName\":")
                appendJsonString(this, rec.topFanName)
                append(",\"totalFan\":")
                append(rec.totalFan)
                append(",\"scoreDelta\":")
                append(rec.scoreDelta)
                append(",\"remainingBankroll\":")
                append(rec.remainingBankroll)
                append('}')
            }
            append("]},\"settings\":{\"aiDifficulty\":")
            appendJsonString(this, settings.aiDifficulty.name)
            append(",\"gameSpeed\":")
            appendJsonString(this, settings.gameSpeed.name)
            append(",\"baseStakeMultiplier\":")
            append(settings.baseStakeMultiplier)
            append(",\"soundEnabled\":")
            append(settings.soundEnabled)
            append(",\"hapticsEnabled\":")
            append(settings.hapticsEnabled)
            append(",\"showTingHints\":")
            append(settings.showTingHints)
            append("}}")
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseProfile(map: Map<String, Any?>): PlayerProfile {
        val bankroll = ((map["bankroll"] as? Number)?.toInt() ?: 10000).coerceAtLeast(0)
        val rescueCount = ((map["rescueCount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)

        val statsObj = map["statsByRule"] as? Map<String, Any?>
        val statsMap = RuleSetId.entries.associateWith { rule ->
            val rObj = statsObj?.get(rule.id) as? Map<String, Any?>
            if (rObj == null) {
                RuleStats(rule)
            } else {
                RuleStats(
                    ruleSetId = rule,
                    gamesPlayed = ((rObj["gamesPlayed"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    wins = ((rObj["wins"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    ziMoWins = ((rObj["ziMoWins"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    highestFan = ((rObj["highestFan"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    netScore = (rObj["netScore"] as? Number)?.toInt() ?: 0
                )
            }
        }

        val histArr = map["recentHistory"] as? List<Any?> ?: emptyList()
        val history = histArr.mapNotNull { entry ->
            val item = entry as? Map<String, Any?> ?: return@mapNotNull null
            val ruleIdStr = item["ruleSetId"] as? String ?: return@mapNotNull null
            val rule = RuleSetId.entries.firstOrNull { it.id == ruleIdStr } ?: return@mapNotNull null
            RoundHistoryRecord(
                timestampMs = (item["timestampMs"] as? Number)?.toLong() ?: 0L,
                ruleSetId = rule,
                outcomeLabel = item["outcomeLabel"] as? String ?: "",
                topFanName = item["topFanName"] as? String ?: "",
                totalFan = (item["totalFan"] as? Number)?.toInt() ?: 0,
                scoreDelta = (item["scoreDelta"] as? Number)?.toInt() ?: 0,
                remainingBankroll = ((item["remainingBankroll"] as? Number)?.toInt() ?: bankroll).coerceAtLeast(0)
            )
        }.take(MAX_HISTORY_RECORDS)

        return PlayerProfile(
            bankroll = bankroll,
            statsByRule = statsMap,
            recentHistory = history,
            rescueCount = rescueCount
        )
    }

    private fun parseSettings(map: Map<String, Any?>): AppSettings {
        val diffName = map["aiDifficulty"] as? String
        val speedName = map["gameSpeed"] as? String
        return AppSettings(
            aiDifficulty = AiDifficulty.entries.firstOrNull { it.name == diffName } ?: AiDifficulty.STANDARD,
            gameSpeed = GameSpeed.entries.firstOrNull { it.name == speedName } ?: GameSpeed.NORMAL,
            baseStakeMultiplier = ((map["baseStakeMultiplier"] as? Number)?.toInt() ?: 1).coerceIn(1, 5),
            soundEnabled = map["soundEnabled"] as? Boolean ?: true,
            hapticsEnabled = map["hapticsEnabled"] as? Boolean ?: true,
            showTingHints = map["showTingHints"] as? Boolean ?: true
        )
    }

    private fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        val hex = CharArray(digest.size * 2)
        val digits = "0123456789abcdef"
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            hex[i * 2] = digits[v ushr 4]
            hex[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(hex)
    }

    private fun appendJsonString(out: StringBuilder, value: String) {
        out.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch.code < 0x20) {
                    out.append("\\u")
                    out.append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    out.append(ch)
                }
            }
        }
        out.append('"')
    }
}

/** Pure-Kotlin RFC 4648 Base64URL encoder/decoder (compatible with Android API 24+ and JVM tests). */
private object Base64Url {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    private val DECODE_TABLE = IntArray(128) { -1 }.apply {
        for (i in ALPHABET.indices) this[ALPHABET[i].code] = i
        this['+'.code] = 62
        this['/'.code] = 63
    }

    fun encode(bytes: ByteArray): String {
        val out = StringBuilder((bytes.size * 4 + 2) / 3)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(ALPHABET[(triple ushr 18) and 0x3F])
            out.append(ALPHABET[(triple ushr 12) and 0x3F])
            if (i + 1 < bytes.size) out.append(ALPHABET[(triple ushr 6) and 0x3F])
            if (i + 2 < bytes.size) out.append(ALPHABET[triple and 0x3F])
            i += 3
        }
        return out.toString()
    }

    fun decode(input: String): ByteArray {
        val clean = input.trimEnd('=')
        if (clean.isEmpty()) return ByteArray(0)
        val out = ByteArrayOutputStream((clean.length * 3) / 4)
        var buffer = 0
        var bits = 0
        for (ch in clean) {
            val code = ch.code
            if (code >= 128 || DECODE_TABLE[code] == -1) {
                throw IllegalArgumentException("Invalid Base64URL character: $ch")
            }
            buffer = (buffer shl 6) or DECODE_TABLE[code]
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buffer ushr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }
}

/** Minimal strict pure-Kotlin JSON parser so BackupCodec stays free of Android framework classes. */
private object MiniJson {
    fun parse(input: String): Any? {
        val parser = Parser(input)
        val value = parser.parseValue()
        parser.skipWhitespace()
        if (!parser.isAtEnd()) throw IllegalArgumentException("Unexpected trailing JSON content")
        return value
    }

    private class Parser(private val s: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= s.length

        fun skipWhitespace() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        fun parseValue(): Any? {
            skipWhitespace()
            if (isAtEnd()) throw IllegalArgumentException("Unexpected end of JSON")
            return when (val ch = s[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected char '$ch' at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (!isAtEnd() && s[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (isAtEnd() || s[pos] != '"') throw IllegalArgumentException("Expected object key")
                val key = parseString()
                skipWhitespace()
                if (isAtEnd() || s[pos] != ':') throw IllegalArgumentException("Expected ':'")
                pos++
                map[key] = parseValue()
                skipWhitespace()
                if (isAtEnd()) throw IllegalArgumentException("Unterminated object")
                when (s[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (!isAtEnd() && s[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (isAtEnd()) throw IllegalArgumentException("Unterminated array")
                when (s[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (!isAtEnd()) {
                val ch = s[pos++]
                if (ch == '"') return sb.toString()
                if (ch == '\\') {
                    if (isAtEnd()) throw IllegalArgumentException("Unterminated escape")
                    when (val esc = s[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > s.length) throw IllegalArgumentException("Incomplete unicode escape")
                            val hex = s.substring(pos, pos + 4)
                            pos += 4
                            sb.append(hex.toInt(16).toChar())
                        }
                        else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                    }
                } else {
                    sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseLiteral(literal: String, value: Any?): Any? {
            if (!s.startsWith(literal, pos)) throw IllegalArgumentException("Expected $literal at $pos")
            pos += literal.length
            return value
        }

        private fun parseNumber(): Number {
            val start = pos
            if (s[pos] == '-') pos++
            while (pos < s.length && s[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < s.length && s[pos] == '.') {
                isFloat = true
                pos++
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            val token = s.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLong()
        }
    }
}
