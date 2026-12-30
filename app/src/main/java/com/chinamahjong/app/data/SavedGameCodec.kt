package com.chinamahjong.app.data

import com.chinamahjong.app.model.GamePhase
import com.chinamahjong.app.model.GameTableState
import com.chinamahjong.app.model.Seat
import com.chinamahjong.app.network.LanProtocol
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SavedGameSnapshot(
    val savedAtMs: Long,
    val state: GameTableState
)

object SavedGameCodec {
    const val VERSION = 1

    fun isResumable(state: GameTableState): Boolean {
        val activePhase = state.phase == GamePhase.SWAP_THREE ||
            state.phase == GamePhase.VOID_SUIT ||
            state.phase == GamePhase.PLAYER_TURN ||
            state.phase == GamePhase.CLAIM_WINDOW ||
            state.phase == GamePhase.ROB_KONG_WINDOW
        if (!activePhase) return false
        if (!Seat.entries.all { it in state.players }) return false
        if (state.players[Seat.SOUTH]?.isHuman != true) return false
        if (Seat.entries.any { it != Seat.SOUTH && state.players[it]?.isHuman != false }) return false
        return Seat.entries.all { seat ->
            val p = state.players.getValue(seat)
            p.allConcealedTiles.isNotEmpty() || p.hasWon
        }
    }

    fun encode(snapshot: SavedGameSnapshot): String? {
        if (!isResumable(snapshot.state)) return null
        val wrapper = linkedMapOf<String, Any?>(
            "v" to VERSION,
            "savedAtMs" to snapshot.savedAtMs,
            "state" to LanProtocol.stateToMap(snapshot.state)
        )
        return LanProtocol.stringifyJson(wrapper)
    }

    @Suppress("UNCHECKED_CAST")
    fun decode(raw: String?): SavedGameSnapshot? {
        if (raw.isNullOrBlank()) return null
        return try {
            val root = LanProtocol.parseJson(raw) as? Map<String, Any?> ?: return null
            val version = (root["v"] as? Number)?.toInt() ?: return null
            if (version != VERSION) return null
            val savedAtMs = (root["savedAtMs"] as? Number)?.toLong() ?: 0L
            val stateMap = root["state"] as? Map<String, Any?> ?: return null
            val state = LanProtocol.mapToState(stateMap) ?: return null
            if (!isResumable(state)) return null
            SavedGameSnapshot(savedAtMs = savedAtMs, state = state)
        } catch (_: Throwable) {
            null
        }
    }

    fun phaseDisplayLabel(state: GameTableState): String = when (state.phase) {
        GamePhase.SWAP_THREE -> "换三张阶段"
        GamePhase.VOID_SUIT -> "定缺阶段"
        GamePhase.CLAIM_WINDOW, GamePhase.ROB_KONG_WINDOW -> {
            if (Seat.SOUTH in state.claimOptionsBySeat && Seat.SOUTH !in state.claimResponses) {
                "可吃/碰/杠/胡"
            } else {
                "等待结算"
            }
        }
        GamePhase.PLAYER_TURN -> {
            val seat = state.currentTurnSeat
            val p = state.player(seat)
            when {
                seat == Seat.SOUTH && p.hasKnocked -> "已听牌·自动摸打"
                seat == Seat.SOUTH -> "轮到你出牌"
                else -> "${p.name}思考中"
            }
        }
        GamePhase.LOBBY -> "大厅"
        GamePhase.ROUND_OVER -> "已结算"
    }

    fun formatSavedTime(savedAtMs: Long): String {
        if (savedAtMs <= 0L) return ""
        val sdf = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
        return sdf.format(Date(savedAtMs))
    }
}
