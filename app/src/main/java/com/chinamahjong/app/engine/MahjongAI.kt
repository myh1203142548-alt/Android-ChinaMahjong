package com.chinamahjong.app.engine

import com.chinamahjong.app.model.ActionOption
import com.chinamahjong.app.model.ActionType
import com.chinamahjong.app.model.AiDifficulty
import com.chinamahjong.app.model.ChiCombination
import com.chinamahjong.app.model.GameTableState
import com.chinamahjong.app.model.Meld
import com.chinamahjong.app.model.MeldType
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.Seat
import com.chinamahjong.app.model.TileInstance
import com.chinamahjong.app.model.TileSuit
import com.chinamahjong.app.model.TileType
import kotlin.random.Random

object MahjongAI {

    fun chooseSwapThree(hand: List<TileInstance>): List<Int> {
        val bySuit = listOf(TileSuit.WAN, TileSuit.TIAO, TileSuit.TONG)
            .map { suit -> suit to hand.filter { it.type.suit == suit } }
            .filter { it.second.size >= 3 }
            .sortedBy { it.second.size }

        val targetList = bySuit.firstOrNull()?.second ?: return hand.take(3).map { it.id }
        val ranked = targetList.sortedBy { tileIsolationScore(it.type, targetList) }
        return ranked.take(3).map { it.id }
    }

    fun chooseVoidSuit(hand: List<TileInstance>): TileSuit {
        return listOf(TileSuit.WAN, TileSuit.TIAO, TileSuit.TONG)
            .minBy { suit ->
                val tiles = hand.filter { it.type.suit == suit }
                tiles.size * 10 + tiles.groupBy { it.type }.count { it.value.size >= 2 } * 4
            }
    }

    fun chooseDiscard(
        state: GameTableState,
        seat: Seat,
        difficulty: AiDifficulty
    ): TileInstance {
        val player = state.player(seat)
        val allTiles = player.allConcealedTiles
        if (player.hasKnocked && player.drawnTile != null) {
            return player.drawnTile
        }

        val wildType = state.wildcardType
        val nonWilds = allTiles.filter { it.type != wildType }
        val pool = nonWilds.ifEmpty { allTiles }

        // 1. Sichuan must discard void suit first
        if (state.ruleSetId == RuleSetId.SICHUAN_XUEZHAN && player.voidSuit != null) {
            val voidTiles = pool.filter { it.type.suit == player.voidSuit }
            if (voidTiles.isNotEmpty()) {
                return voidTiles.minBy { tileIsolationScore(it.type, voidTiles) }
            }
        }

        // Casual AI occasionally makes a loose discard
        if (difficulty == AiDifficulty.CASUAL && Random.nextFloat() < 0.30f) {
            val isolated = pool.sortedBy { tileIsolationScore(it.type, pool) }
            val pickIdx = minOf(Random.nextInt(minOf(3, isolated.size)), isolated.lastIndex)
            return isolated[pickIdx]
        }

        val allowSevenPairs = state.ruleSetId != RuleSetId.GUOBIAO || player.melds.isEmpty()
        val dangerousTiles = if (difficulty == AiDifficulty.MASTER) {
            estimateDangerousTiles(state, seat)
        } else {
            emptySet()
        }

        var bestTile = pool.last()
        var bestScore = Int.MIN_VALUE
        val evaluatedTypes = HashSet<TileType>()

        for (candidate in pool) {
            if (!evaluatedTypes.add(candidate.type)) continue
            val remaining = allTiles.toMutableList().apply { remove(candidate) }
            val (counts, wilds) = HandAnalyzer.extractCountsAndWilds(remaining, wildType)
            val shanten = TingCalculator.estimateShantenFromCounts(
                counts = counts,
                wildCount = wilds,
                openMeldCount = player.melds.size,
                allowSevenPairs = allowSevenPairs
            )

            var score = -shanten * 1000
            score -= tileIsolationScore(candidate.type, allTiles) * 4

            // Ruleset-specific tactical biases
            when (state.ruleSetId) {
                RuleSetId.CHANGSHA_MAHJONG -> {
                    val rem258Pairs = (0 until 27).count {
                        TileType.entries[it].is258 && counts[it] >= 2
                    }
                    if (rem258Pairs > 0) score += 120
                }
                RuleSetId.DONGBEI_MAHJONG -> {
                    val status = FanEvaluator.inspectDongbeiStatus(player.copy(hand = remaining, drawnTile = null))
                    if (status.hasThreeSuits) score += 180
                    if (status.hasYaoJiu) score += 180
                    if (status.hasCha) score += 140
                }
                RuleSetId.GUOBIAO -> {
                    // Encourage keeping honors/pairs or suited concentration for 8-fan
                    if (candidate.type.isHonor && counts[candidate.type.ordinal] == 0) {
                        score += 20 // discarding singleton honor is ok if not building honor hand
                    } else if (candidate.type.isHonor) {
                        score -= 90
                    }
                }
                else -> {}
            }

            if (shanten == 0) {
                val tempPlayer = player.copy(hand = remaining, drawnTile = null)
                val tempState = state.copy(players = state.players + (seat to tempPlayer))
                val waits = TingCalculator.getWaitingTiles(tempState, seat, ignoreKnockRequirement = true)
                if (waits.isNotEmpty()) {
                    val totalWaitCount = waits.sumOf { it.remainingCount }
                    val maxFan = waits.maxOf { it.maxFan }
                    score += 450 + totalWaitCount * 45 + maxFan * 35
                } else if (state.ruleSetId == RuleSetId.GUOBIAO || state.ruleSetId == RuleSetId.CHANGSHA_MAHJONG || state.ruleSetId == RuleSetId.DONGBEI_MAHJONG) {
                    // Shanten is 0 structurally, but illegal under ruleset! Slightly penalize so AI adjusts
                    score -= 220
                }
            }

            if (difficulty == AiDifficulty.MASTER) {
                val visible = TingCalculator.countVisibleTiles(state, seat)
                score += visible[candidate.type.ordinal] * 18
                if (candidate.type in dangerousTiles) {
                    score -= 380
                }
            }

            if (score > bestScore) {
                bestScore = score
                bestTile = candidate
            }
        }
        return bestTile
    }

    fun shouldKnock(
        state: GameTableState,
        seat: Seat,
        discardTile: TileInstance,
        difficulty: AiDifficulty
    ): Boolean {
        val ruleId = state.ruleSetId
        if (ruleId != RuleSetId.SHANGHAI_QIAOMA && ruleId != RuleSetId.BEIJING_MAHJONG) return false
        val player = state.player(seat)
        if (player.hasKnocked) return false

        val reduced = player.allConcealedTiles.toMutableList().apply { remove(discardTile) }
        val tempPlayer = player.copy(hand = reduced, drawnTile = null)
        val tempState = state.copy(players = state.players + (seat to tempPlayer))
        val waits = TingCalculator.getWaitingTiles(tempState, seat, ignoreKnockRequirement = true)
        if (waits.isEmpty()) return false

        return if (ruleId == RuleSetId.SHANGHAI_QIAOMA) {
            true // Must knock to win in Shanghai!
        } else {
            val totalAvail = waits.sumOf { it.remainingCount }
            when (difficulty) {
                AiDifficulty.CASUAL -> true
                AiDifficulty.STANDARD -> totalAvail >= 2
                AiDifficulty.MASTER -> totalAvail >= 3
            }
        }
    }

    fun chooseSelfAction(
        state: GameTableState,
        seat: Seat,
        options: List<ActionOption>,
        difficulty: AiDifficulty
    ): ActionOption? {
        options.firstOrNull { it.type == ActionType.HU }?.let { return it }

        val player = state.player(seat)
        if (player.hasKnocked) return null

        val wildType = state.wildcardType
        val curShanten = TingCalculator.estimateShanten(
            player.allConcealedTiles,
            player.melds.size,
            wildType
        )

        val kongOpt = options.firstOrNull {
            it.type == ActionType.CONCEALED_KONG || it.type == ActionType.ADDED_KONG
        }
        if (kongOpt != null && kongOpt.kongTiles.isNotEmpty()) {
            val targetType = kongOpt.kongTiles.first()
            if (state.ruleSetId == RuleSetId.SICHUAN_XUEZHAN && targetType.suit == player.voidSuit) {
                return null
            }
            if (difficulty == AiDifficulty.CASUAL) {
                return ActionOption(type = kongOpt.type, kongTiles = listOf(targetType))
            }
            val afterTiles = player.allConcealedTiles.filterNot { it.type == targetType }
            val afterShanten = TingCalculator.estimateShanten(
                afterTiles,
                player.melds.size + if (kongOpt.type == ActionType.CONCEALED_KONG) 1 else 0,
                wildType
            )
            if (afterShanten <= curShanten) {
                return ActionOption(type = kongOpt.type, kongTiles = listOf(targetType))
            }
        }
        return null
    }

    fun chooseClaim(
        state: GameTableState,
        seat: Seat,
        options: List<ActionOption>,
        difficulty: AiDifficulty
    ): ActionOption {
        options.firstOrNull { it.type == ActionType.HU }?.let { return it }

        val player = state.player(seat)
        if (player.hasKnocked || player.hasWon) {
            return ActionOption(ActionType.PASS)
        }

        val wildType = state.wildcardType
        val curShanten = TingCalculator.estimateShanten(player.hand, player.melds.size, wildType)

        // Exposed Kong
        options.firstOrNull { it.type == ActionType.EXPOSED_KONG }?.let { kongOpt ->
            val t = kongOpt.targetTile?.type
            if (t != null) {
                val after = player.hand.filterNot { it.type == t }
                val afterShanten = TingCalculator.estimateShanten(after, player.melds.size + 1, wildType)
                if (afterShanten <= curShanten) return kongOpt
            }
        }

        // Pong
        options.firstOrNull { it.type == ActionType.PONG }?.let { pongOpt ->
            val t = pongOpt.targetTile?.type
            if (t != null) {
                val after = player.hand.toMutableList()
                var removed = 0
                val it = after.iterator()
                while (it.hasNext() && removed < 2) {
                    if (it.next().type == t) {
                        it.remove()
                        removed++
                    }
                }
                val afterShanten = TingCalculator.estimateShanten(after, player.melds.size + 1, wildType)
                val mustOpenDongbei = state.ruleSetId == RuleSetId.DONGBEI_MAHJONG &&
                    player.melds.none { m -> m.type.isOpen }
                if (afterShanten < curShanten || (mustOpenDongbei && afterShanten <= curShanten)) {
                    return pongOpt
                }
            }
        }

        // Chi
        options.firstOrNull { it.type == ActionType.CHI }?.let { chiOpt ->
            var bestCombo: ChiCombination? = null
            var bestAfterShanten = curShanten
            val mustOpenDongbei = state.ruleSetId == RuleSetId.DONGBEI_MAHJONG &&
                player.melds.none { m -> m.type.isOpen }

            for (combo in chiOpt.chiCombinations) {
                val after = player.hand.toMutableList().apply {
                    for (t in combo.tilesInHand) remove(t)
                }
                val afterShanten = TingCalculator.estimateShanten(after, player.melds.size + 1, wildType)
                val acceptable = afterShanten < bestAfterShanten ||
                    (mustOpenDongbei && afterShanten <= curShanten && bestCombo == null)
                if (acceptable) {
                    bestAfterShanten = afterShanten
                    bestCombo = combo
                }
            }
            if (bestCombo != null) {
                // Guobiao avoids opening cheaply when hand is small unless it drops to <= 1 shanten
                if (state.ruleSetId == RuleSetId.GUOBIAO && bestAfterShanten > 1 && difficulty != AiDifficulty.CASUAL) {
                    return ActionOption(ActionType.PASS)
                }
                return ActionOption(
                    type = ActionType.CHI,
                    targetTile = chiOpt.targetTile,
                    chiCombinations = listOf(bestCombo)
                )
            }
        }

        return ActionOption(ActionType.PASS)
    }

    private fun tileIsolationScore(type: TileType, hand: List<TileInstance>): Int {
        var score = 0
        val sameCount = hand.count { it.type == type }
        score += (sameCount - 1) * 14
        if (type.isSuited) {
            val prev1 = type.prevInSuit()
            val prev2 = prev1?.prevInSuit()
            val next1 = type.nextInSuit()
            val next2 = next1?.nextInSuit()
            if (prev1 != null && hand.any { it.type == prev1 }) score += 10
            if (next1 != null && hand.any { it.type == next1 }) score += 10
            if (prev2 != null && hand.any { it.type == prev2 }) score += 5
            if (next2 != null && hand.any { it.type == next2 }) score += 5
            if (type.rank in 3..7) score += 4
        } else {
            // Isolated honors are preferred discards unless paired
            score -= 4
        }
        return score
    }

    private fun estimateDangerousTiles(state: GameTableState, selfSeat: Seat): Set<TileType> {
        val danger = HashSet<TileType>()
        for (seat in Seat.entries) {
            if (seat == selfSeat) continue
            val other = state.player(seat)
            if (other.hasKnocked || other.melds.size >= 2) {
                val safeInDiscards = other.discards.map { it.type }.toSet()
                for (t in TileType.allPlayable) {
                    if (t !in safeInDiscards) danger.add(t)
                }
            }
        }
        return danger
    }
}
