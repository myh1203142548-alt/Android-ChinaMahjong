package com.chinamahjong.app.engine

import com.chinamahjong.app.model.GameTableState
import com.chinamahjong.app.model.PlayerState
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.Seat
import com.chinamahjong.app.model.TileInstance
import com.chinamahjong.app.model.TileType
import com.chinamahjong.app.model.TingTileInfo

object TingCalculator {

    fun playableTypesForRule(ruleSetId: RuleSetId): List<TileType> {
        return when (ruleSetId) {
            RuleSetId.SICHUAN_XUEZHAN,
            RuleSetId.CHANGSHA_MAHJONG -> TileType.entries.take(27)
            RuleSetId.HONGZHONG_LAIZI -> TileType.entries.take(27) + TileType.DRAGON_RED
            else -> TileType.allPlayable
        }
    }

    fun getWaitingTiles(
        tableState: GameTableState,
        seat: Seat,
        ignoreKnockRequirement: Boolean = true
    ): List<TingTileInfo> {
        val player = tableState.player(seat)
        if (player.hand.size % 3 != 1) return emptyList()

        val ruleId = tableState.ruleSetId
        if (ruleId == RuleSetId.SICHUAN_XUEZHAN) {
            val voidSuit = player.voidSuit ?: return emptyList()
            if (player.allConcealedTiles.any { it.type.suit == voidSuit } ||
                player.melds.any { m -> m.tiles.any { it.type.suit == voidSuit } }
            ) {
                return emptyList()
            }
        }

        val visibleCounts = countVisibleTiles(tableState, seat)
        val roundWind = TileType.WIND_EAST
        val seatWind = when (seat) {
            Seat.EAST -> TileType.WIND_EAST
            Seat.SOUTH -> TileType.WIND_SOUTH
            Seat.WEST -> TileType.WIND_WEST
            Seat.NORTH -> TileType.WIND_NORTH
        }

        val waits = mutableListOf<TingTileInfo>()
        for (candidate in playableTypesForRule(ruleId)) {
            if (ruleId == RuleSetId.SICHUAN_XUEZHAN && candidate.suit == player.voidSuit) continue

            val discardCtx = WinContext(
                isZiMo = false,
                seatWind = seatWind,
                roundWind = roundWind,
                isDealer = seat == tableState.dealerSeat,
                wildcardType = tableState.wildcardType,
                baseStake = tableState.baseStake,
                ignoreKnockRequirement = ignoreKnockRequirement
            )
            val ziMoCtx = discardCtx.copy(isZiMo = true)

            val eval = if (ruleId == RuleSetId.HONGZHONG_LAIZI) {
                FanEvaluator.evaluateWin(ruleId, player, candidate, ziMoCtx)
            } else {
                FanEvaluator.evaluateWin(ruleId, player, candidate, discardCtx)
                    ?: FanEvaluator.evaluateWin(ruleId, player, candidate, ziMoCtx)
            }

            if (eval != null) {
                val rem = (4 - visibleCounts[candidate.ordinal]).coerceAtLeast(0)
                waits.add(
                    TingTileInfo(
                        tileType = candidate,
                        maxFan = eval.totalFan,
                        remainingCount = rem
                    )
                )
            }
        }
        return waits
    }

    fun getDiscardToTingMap(
        tableState: GameTableState,
        seat: Seat,
        ignoreKnockRequirement: Boolean = true
    ): Map<TileType, List<TingTileInfo>> {
        val player = tableState.player(seat)
        val allTiles = player.allConcealedTiles
        if (allTiles.size % 3 != 2) return emptyMap()

        val result = LinkedHashMap<TileType, List<TingTileInfo>>()
        val checkedTypes = HashSet<TileType>()
        for (tile in allTiles) {
            if (!checkedTypes.add(tile.type)) continue
            if (tableState.wildcardType != null && tile.type == tableState.wildcardType) continue

            val reducedHand = allTiles.toMutableList().apply { remove(tile) }
            val tempPlayer = player.copy(hand = reducedHand, drawnTile = null)
            val tempState = tableState.copy(
                players = tableState.players + (seat to tempPlayer)
            )
            val waits = getWaitingTiles(tempState, seat, ignoreKnockRequirement)
            if (waits.isNotEmpty()) {
                result[tile.type] = waits
            }
        }
        return result
    }

    fun countVisibleTiles(tableState: GameTableState, perspectiveSeat: Seat): IntArray {
        val counts = IntArray(TileType.PLAYABLE_COUNT)
        val self = tableState.player(perspectiveSeat)
        for (t in self.allConcealedTiles) {
            if (!t.type.isFlower) counts[t.type.ordinal]++
        }
        for (p in tableState.players.values) {
            for (m in p.melds) {
                for (t in m.tiles) {
                    if (!t.type.isFlower) counts[t.type.ordinal]++
                }
            }
            for (t in p.discards) {
                if (!t.type.isFlower) counts[t.type.ordinal]++
            }
        }
        tableState.indicatorTile?.let { ind ->
            if (!ind.type.isFlower) counts[ind.type.ordinal]++
        }
        return counts
    }

    fun estimateShanten(
        tiles: List<TileInstance>,
        openMeldCount: Int,
        wildcardType: TileType? = null,
        allowSevenPairs: Boolean = true
    ): Int {
        val (counts, wilds) = HandAnalyzer.extractCountsAndWilds(tiles, wildcardType)
        return estimateShantenFromCounts(counts, wilds, openMeldCount, allowSevenPairs)
    }

    fun estimateShantenFromCounts(
        counts: IntArray,
        wildCount: Int,
        openMeldCount: Int,
        allowSevenPairs: Boolean = true
    ): Int {
        val needMelds = 4 - openMeldCount
        var best = estimateStandardShanten(counts, wildCount, needMelds)
        if (allowSevenPairs && openMeldCount == 0) {
            val sp = estimateSevenPairsShanten(counts, wildCount)
            if (sp < best) best = sp
        }
        return best
    }

    private fun estimateSevenPairsShanten(counts: IntArray, wildCount: Int): Int {
        var pairs = 0
        var singles = 0
        for (i in 0 until TileType.PLAYABLE_COUNT) {
            val c = counts[i]
            pairs += c / 2
            if (c % 2 == 1) singles++
        }
        val effectivePairs = minOf(7, pairs + minOf(singles, wildCount) + maxOf(0, wildCount - singles) / 2)
        val missingPairs = 7 - effectivePairs
        // Note: if pairs > 7? impossible with 14 tiles
        val totalTiles = counts.sum() + wildCount
        return if (totalTiles >= 14) {
            missingPairs - 1
        } else {
            missingPairs - 1
        }
    }

    private fun estimateStandardShanten(
        counts: IntArray,
        wildCount: Int,
        needMelds: Int
    ): Int {
        val work = counts.copyOf()
        var best = 8

        fun evaluateLeaf(melds: Int, pairs: Int, taatsu: Int) {
            val remMelds = maxOf(0, needMelds - melds)
            val usableTaatsu = minOf(taatsu, remMelds)
            val hasPair = if (pairs > 0) 1 else 0
            val totalNatural = counts.sum()
            val singletons = maxOf(0, totalNatural - 3 * melds - 2 * pairs - 2 * usableTaatsu)

            // Greedily apply wildcards to reduce missing tiles
            var w = wildCount
            var curRemMelds = remMelds
            var curTaatsu = usableTaatsu
            var curHasPair = hasPair
            var curSingles = singletons

            // 1. Complete existing taatsu into melds (1 wild each)
            val finishTaatsu = minOf(w, curTaatsu)
            curTaatsu -= finishTaatsu
            curRemMelds -= finishTaatsu
            w -= finishTaatsu

            // 2. Make pair if missing (1 wild if singleton available, else 2 wilds)
            if (curHasPair == 0) {
                if (curSingles > 0 && w >= 1) {
                    curSingles--
                    curHasPair = 1
                    w -= 1
                } else if (w >= 2) {
                    curHasPair = 1
                    w -= 2
                }
            }

            // 3. Upgrade singletons into melds (2 wilds each) or taatsu (1 wild each)
            while (curRemMelds > 0 && curSingles > 0 && w >= 2) {
                curSingles--
                curRemMelds--
                w -= 2
            }
            while (curRemMelds > 0 && curSingles > 0 && w >= 1) {
                curSingles--
                curTaatsu++
                w -= 1
            }

            // 4. Form full melds from 3 pure wilds, or taatsu from 2 pure wilds
            val pureMelds = minOf(curRemMelds, w / 3)
            curRemMelds -= pureMelds
            w -= pureMelds * 3

            if (curRemMelds > 0 && w >= 2) {
                curTaatsu++
                w -= 2
            }

            val usableT = minOf(curTaatsu, curRemMelds)
            val shanten = 2 * curRemMelds - usableT - curHasPair - minOf(w, if (curRemMelds > 0) 1 else 0)
            if (shanten < best) best = shanten
        }

        // Extract melds then taatsu cleanly across suits & honors
        fun dfsTaatsu(idx: Int, melds: Int, pairs: Int, taatsu: Int) {
            var i = idx
            while (i < TileType.PLAYABLE_COUNT && work[i] == 0) i++
            if (i >= TileType.PLAYABLE_COUNT) {
                evaluateLeaf(melds, pairs, taatsu)
                return
            }

            // Pair
            if (work[i] >= 2) {
                work[i] -= 2
                if (pairs == 0) {
                    dfsTaatsu(i, melds, 1, taatsu)
                } else if (melds + taatsu < needMelds) {
                    dfsTaatsu(i, melds, pairs, taatsu + 1)
                }
                work[i] += 2
            }

            // Suited taatsu (i, i+1) and (i, i+2)
            if (i < 27 && melds + taatsu < needMelds) {
                val rank = i % 9
                if (rank <= 7 && work[i + 1] > 0) {
                    work[i]--
                    work[i + 1]--
                    dfsTaatsu(i, melds, pairs, taatsu + 1)
                    work[i]++
                    work[i + 1]++
                }
                if (rank <= 6 && work[i + 2] > 0) {
                    work[i]--
                    work[i + 2]--
                    dfsTaatsu(i, melds, pairs, taatsu + 1)
                    work[i]++
                    work[i + 2]++
                }
            }

            // Skip one copy of i as singleton
            work[i]--
            dfsTaatsu(i, melds, pairs, taatsu)
            work[i]++
        }

        fun dfsMelds(idx: Int, melds: Int) {
            var i = idx
            while (i < TileType.PLAYABLE_COUNT && work[i] == 0) i++
            if (i >= TileType.PLAYABLE_COUNT) {
                dfsTaatsu(0, melds, 0, 0)
                return
            }

            // Triplet
            if (work[i] >= 3 && melds < needMelds) {
                work[i] -= 3
                dfsMelds(i, melds + 1)
                work[i] += 3
            }

            // Sequence
            if (i < 27 && (i % 9) <= 6 && work[i + 1] > 0 && work[i + 2] > 0 && melds < needMelds) {
                work[i]--
                work[i + 1]--
                work[i + 2]--
                dfsMelds(i, melds + 1)
                work[i]++
                work[i + 1]++
                work[i + 2]++
            }

            // Move forward without consuming all of i as complete meld
            dfsMelds(i + 1, melds)
        }

        dfsMelds(0, 0)
        return best
    }
}
