package com.chinamahjong.app.engine

import com.chinamahjong.app.model.GameTableState
import com.chinamahjong.app.model.HorseResult
import com.chinamahjong.app.model.OpeningSpecial
import com.chinamahjong.app.model.PlayerState
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.Seat
import com.chinamahjong.app.model.TileInstance
import com.chinamahjong.app.model.TileSuit
import com.chinamahjong.app.model.TileType

object ChangshaOpeningChecker {

    fun checkOpeningSpecials(players: Map<Seat, PlayerState>, baseStake: Int): List<OpeningSpecial> {
        val specials = mutableListOf<OpeningSpecial>()
        for (seat in Seat.entries) {
            val hand = players.getValue(seat).allConcealedTiles
            val counts = IntArray(27)
            val suitCounts = IntArray(3)
            var count258 = 0
            for (t in hand) {
                if (t.type.isSuited) {
                    counts[t.type.ordinal]++
                    suitCounts[t.type.suit.ordinal]++
                    if (t.type.is258) count258++
                }
            }
            if (counts.any { it == 4 }) {
                specials.add(OpeningSpecial(seat, "起手大四喜", baseStake * 2))
            }
            if (count258 == 0) {
                specials.add(OpeningSpecial(seat, "起手板板胡", baseStake * 2))
            }
            if (suitCounts.any { it == 0 }) {
                specials.add(OpeningSpecial(seat, "起手缺一色", baseStake * 2))
            }
            if (counts.count { it >= 3 } >= 2) {
                specials.add(OpeningSpecial(seat, "起手六六顺", baseStake * 2))
            }
        }
        return specials
    }
}

object HorseAndBirdEvaluator {

    fun evaluateHorses(
        ruleSetId: RuleSetId,
        winnerSeat: Seat,
        dealerSeat: Seat,
        wall: List<TileInstance>
    ): Pair<List<HorseResult>, Int> {
        val count = when (ruleSetId) {
            RuleSetId.GUANGDONG_TUIDAOHU -> 4
            RuleSetId.HONGZHONG_LAIZI -> 4
            RuleSetId.CHANGSHA_MAHJONG -> 2
            else -> 0
        }
        if (count == 0 || wall.isEmpty()) return emptyList<HorseResult>() to 0

        val drawn = wall.takeLast(minOf(count, wall.size))
        val results = mutableListOf<HorseResult>()
        var hits = 0
        val winnerOffset = winnerSeat.offsetFrom(dealerSeat)

        for (tile in drawn) {
            val hit = when (ruleSetId) {
                RuleSetId.GUANGDONG_TUIDAOHU -> {
                    val idx = guangdongSeatIndex(tile.type)
                    idx == winnerOffset
                }
                RuleSetId.CHANGSHA_MAHJONG -> {
                    tile.type.isSuited && tile.type.rank in intArrayOf(1, 5, 9)
                }
                RuleSetId.HONGZHONG_LAIZI -> {
                    tile.type == TileType.DRAGON_RED ||
                        (tile.type.isSuited && tile.type.rank in intArrayOf(1, 5, 9))
                }
                else -> false
            }
            if (hit) hits++
            results.add(HorseResult(tile = tile, isHit = hit, ownerSeat = if (hit) winnerSeat else null))
        }
        return results to hits
    }

    private fun guangdongSeatIndex(type: TileType): Int {
        return when (type.suit) {
            TileSuit.WAN, TileSuit.TIAO, TileSuit.TONG -> (type.rank - 1) % 4
            TileSuit.WIND -> type.rank - 1
            TileSuit.DRAGON -> when (type) {
                TileType.DRAGON_RED -> 0
                TileType.DRAGON_GREEN -> 1
                TileType.DRAGON_WHITE -> 2
                else -> -1
            }
            TileSuit.FLOWER -> -1
        }
    }
}

object SichuanEndgameEvaluator {

    data class EndgameResult(
        val deltaBySeat: Map<Seat, Int>,
        val logs: List<String>
    )

    fun evaluateDraw(state: GameTableState): EndgameResult {
        val activeSeats = Seat.entries.filter { !state.player(it).hasWon }
        if (activeSeats.size <= 1) {
            return EndgameResult(Seat.entries.associateWith { 0 }, emptyList())
        }

        val deltas = Seat.entries.associateWith { 0 }.toMutableMap()
        val logs = mutableListOf<String>()

        val flowerPigs = mutableListOf<Seat>()
        val waitingMaxPoints = mutableMapOf<Seat, Int>()
        val nonWaitingNonPigs = mutableListOf<Seat>()

        for (seat in activeSeats) {
            val player = state.player(seat)
            val voidSuit = player.voidSuit
            val hasVoid = voidSuit != null && (
                player.allConcealedTiles.any { it.type.suit == voidSuit } ||
                    player.melds.any { m -> m.tiles.any { it.type.suit == voidSuit } }
                )
            if (hasVoid) {
                flowerPigs.add(seat)
            } else {
                val waits = TingCalculator.getWaitingTiles(state, seat)
                if (waits.isNotEmpty()) {
                    val maxFan = waits.maxOf { it.maxFan }
                    val pts = state.baseStake * (1 shl minOf(maxFan, 6))
                    waitingMaxPoints[seat] = pts
                } else {
                    nonWaitingNonPigs.add(seat)
                }
            }
        }

        // 1. 查花猪 (each 花猪 pays max cap = baseStake * 8 to each non-pig active seat)
        val nonPigs = activeSeats.filter { it !in flowerPigs }
        val pigPenalty = state.baseStake * 8
        for (pig in flowerPigs) {
            if (nonPigs.isNotEmpty()) {
                logs.add("${state.player(pig).name} 未打完缺牌（花猪），赔付未花猪各 $pigPenalty 分")
                for (other in nonPigs) {
                    deltas[pig] = deltas.getValue(pig) - pigPenalty
                    deltas[other] = deltas.getValue(other) + pigPenalty
                }
            }
        }

        // 2. 查大叫 (non-waiting non-pig pays waiting players their max Ting points)
        for (loser in nonWaitingNonPigs) {
            for ((winner, pts) in waitingMaxPoints) {
                deltas[loser] = deltas.getValue(loser) - pts
                deltas[winner] = deltas.getValue(winner) + pts
                logs.add("${state.player(loser).name} 未听牌（查大叫），赔付 ${state.player(winner).name} $pts 分")
            }
        }

        // 3. 退税 (non-waiting players refund Kong earnings from this round)
        for (loser in nonWaitingNonPigs + flowerPigs) {
            val kongIncome = state.kongSettlements
                .sumOf { it.deltaBySeat[loser] ?: 0 }
            if (kongIncome > 0) {
                // Refund proportionally to the active payers or previous payers
                val payers = state.kongSettlements
                    .flatMap { rec -> rec.deltaBySeat.filter { it.value < 0 && it.key != loser }.entries }
                val totalNegative = payers.sumOf { -it.value }
                if (totalNegative > 0) {
                    var refunded = 0
                    for (entry in payers) {
                        val share = (kongIncome * (-entry.value)) / totalNegative
                        if (share > 0) {
                            deltas[loser] = deltas.getValue(loser) - share
                            deltas[entry.key] = deltas.getValue(entry.key) + share
                            refunded += share
                        }
                    }
                    if (refunded > 0) {
                        logs.add("${state.player(loser).name} 未听牌退杠税 $refunded 分")
                    }
                }
            }
        }

        return EndgameResult(deltas, logs)
    }
}
