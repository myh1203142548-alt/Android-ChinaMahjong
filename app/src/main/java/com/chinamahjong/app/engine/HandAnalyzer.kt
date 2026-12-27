package com.chinamahjong.app.engine

import com.chinamahjong.app.model.TileInstance
import com.chinamahjong.app.model.TileSuit
import com.chinamahjong.app.model.TileType

enum class ParsedMeldKind {
    TRIPLET,
    SEQUENCE
}

data class ParsedMeld(
    val kind: ParsedMeldKind,
    val tiles: List<TileType>,
    val wildcardsUsed: Int = 0
)

data class WinDecomposition(
    val pair: TileType,
    val pairWildcardsUsed: Int = 0,
    val pairIsPureWild: Boolean = false,
    val concealedMelds: List<ParsedMeld> = emptyList(),
    val isSevenPairs: Boolean = false,
    val isThirteenOrphans: Boolean = false,
    val isAllUnrelated: Boolean = false,
    val isSevenStars: Boolean = false,
    val sevenPairLuxuryCount: Int = 0,
    val totalWildcardsUsed: Int = 0
)

object HandAnalyzer {

    private val orphanIndices = intArrayOf(0, 8, 9, 17, 18, 26, 27, 28, 29, 30, 31, 32, 33)

    private val knittedProgressions = listOf(
        intArrayOf(1, 4, 7),
        intArrayOf(2, 5, 8),
        intArrayOf(3, 6, 9)
    )

    fun extractCountsAndWilds(
        tiles: List<TileInstance>,
        wildcardType: TileType?
    ): Pair<IntArray, Int> {
        val counts = IntArray(TileType.PLAYABLE_COUNT)
        var wilds = 0
        for (tile in tiles) {
            if (tile.type.isFlower) continue
            if (wildcardType != null && tile.type == wildcardType) {
                wilds++
            } else {
                counts[tile.type.ordinal]++
            }
        }
        return counts to wilds
    }

    fun extractRawCounts(tiles: List<TileInstance>): IntArray {
        val counts = IntArray(TileType.PLAYABLE_COUNT)
        for (tile in tiles) {
            if (!tile.type.isFlower) {
                counts[tile.type.ordinal]++
            }
        }
        return counts
    }

    fun findDecompositions(
        counts: IntArray,
        wildCount: Int,
        expectedConcealedMelds: Int,
        allowSevenPairs: Boolean = true,
        allowThirteenOrphans: Boolean = false,
        allowAllUnrelated: Boolean = false,
        wildcardType: TileType? = null
    ): List<WinDecomposition> {
        val naturalTotal = counts.sum()
        val total = naturalTotal + wildCount
        if (total != expectedConcealedMelds * 3 + 2) return emptyList()

        val results = mutableListOf<WinDecomposition>()

        if (expectedConcealedMelds == 4) {
            if (allowThirteenOrphans) {
                checkThirteenOrphans(counts, wildCount)?.let { results.add(it) }
            }
            if (allowAllUnrelated && wildCount == 0) {
                checkAllUnrelated(counts)?.let { results.add(it) }
            }
            if (allowSevenPairs) {
                checkSevenPairs(counts, wildCount, wildcardType)?.let { results.add(it) }
            }
        }

        findStandardDecompositions(counts, wildCount, expectedConcealedMelds, wildcardType, results)
        return results
    }

    fun canWinFast(
        counts: IntArray,
        wildCount: Int,
        expectedConcealedMelds: Int,
        allowSevenPairs: Boolean = true,
        allowThirteenOrphans: Boolean = false,
        allowAllUnrelated: Boolean = false
    ): Boolean {
        val total = counts.sum() + wildCount
        if (total != expectedConcealedMelds * 3 + 2) return false

        if (expectedConcealedMelds == 4) {
            if (allowThirteenOrphans && checkThirteenOrphans(counts, wildCount) != null) return true
            if (allowAllUnrelated && wildCount == 0 && checkAllUnrelated(counts) != null) return true
            if (allowSevenPairs && canSevenPairsFast(counts, wildCount)) return true
        }

        for (p in 0 until TileType.PLAYABLE_COUNT) {
            if (counts[p] >= 2) {
                counts[p] -= 2
                val ok = canCompleteMeldsFast(counts, wildCount)
                counts[p] += 2
                if (ok) return true
            } else if (counts[p] == 1 && wildCount >= 1) {
                counts[p] -= 1
                val ok = canCompleteMeldsFast(counts, wildCount - 1)
                counts[p] += 1
                if (ok) return true
            }
        }
        if (wildCount >= 2) {
            if (canCompleteMeldsFast(counts, wildCount - 2)) return true
        }
        return false
    }

    private fun checkSevenPairs(
        counts: IntArray,
        wildCount: Int,
        wildcardType: TileType?
    ): WinDecomposition? {
        var oddCount = 0
        var existingPairs = 0
        var threeCount = 0
        var fourCount = 0
        for (i in 0 until TileType.PLAYABLE_COUNT) {
            when (counts[i]) {
                1 -> oddCount++
                2 -> existingPairs++
                3 -> {
                    oddCount++
                    threeCount++
                }
                4 -> fourCount++
            }
        }
        if (oddCount > wildCount) return null
        val remWilds = wildCount - oddCount
        if (remWilds % 2 != 0) return null

        // Count how many 4-of-a-kind groups exist after optimal pairing
        var luxury = fourCount + threeCount
        val extraWildPairs = remWilds / 2
        val pairedWithExisting = minOf(extraWildPairs, existingPairs)
        luxury += pairedWithExisting
        val leftoverWildPairs = extraWildPairs - pairedWithExisting
        luxury += leftoverWildPairs / 2

        val repPair = (0 until TileType.PLAYABLE_COUNT)
            .firstOrNull { counts[it] > 0 }
            ?.let { TileType.entries[it] }
            ?: wildcardType
            ?: TileType.WAN_1

        return WinDecomposition(
            pair = repPair,
            pairWildcardsUsed = 0,
            isSevenPairs = true,
            sevenPairLuxuryCount = luxury,
            totalWildcardsUsed = wildCount
        )
    }

    private fun canSevenPairsFast(counts: IntArray, wildCount: Int): Boolean {
        var oddCount = 0
        for (i in 0 until TileType.PLAYABLE_COUNT) {
            if (counts[i] % 2 == 1) oddCount++
        }
        return oddCount <= wildCount && (wildCount - oddCount) % 2 == 0
    }

    private fun checkThirteenOrphans(counts: IntArray, wildCount: Int): WinDecomposition? {
        val isOrphan = BooleanArray(TileType.PLAYABLE_COUNT)
        for (idx in orphanIndices) isOrphan[idx] = true
        for (i in 0 until TileType.PLAYABLE_COUNT) {
            if (!isOrphan[i] && counts[i] > 0) return null
        }
        var missing = 0
        var pairTile: TileType? = null
        for (idx in orphanIndices) {
            when (counts[idx]) {
                0 -> missing++
                1 -> {}
                2 -> {
                    if (pairTile != null) return null
                    pairTile = TileType.entries[idx]
                }
                else -> return null
            }
        }
        if (missing > wildCount) return null
        val rem = wildCount - missing
        val ok = (pairTile != null && rem == 0) || (pairTile == null && rem == 1)
        if (!ok) return null
        return WinDecomposition(
            pair = pairTile ?: TileType.WAN_1,
            pairWildcardsUsed = if (pairTile == null) 1 else 0,
            isThirteenOrphans = true,
            totalWildcardsUsed = wildCount
        )
    }

    private fun checkAllUnrelated(counts: IntArray): WinDecomposition? {
        for (i in 0 until TileType.PLAYABLE_COUNT) {
            if (counts[i] > 1) return null
        }
        var honorCount = 0
        for (i in 27 until TileType.PLAYABLE_COUNT) {
            if (counts[i] == 1) honorCount++
        }

        val suitIndicesList = listOf(
            (0..8).filter { counts[it] == 1 }.map { (it % 9) + 1 },
            (9..17).filter { counts[it] == 1 }.map { (it % 9) + 1 },
            (18..26).filter { counts[it] == 1 }.map { (it % 9) + 1 }
        )

        val perm = arrayOf(
            intArrayOf(0, 1, 2), intArrayOf(0, 2, 1),
            intArrayOf(1, 0, 2), intArrayOf(1, 2, 0),
            intArrayOf(2, 0, 1), intArrayOf(2, 1, 0)
        )
        val matched = perm.any { p ->
            (0..2).all { sIdx ->
                val allowed = knittedProgressions[p[sIdx]]
                suitIndicesList[sIdx].all { rank -> rank in allowed }
            }
        }
        if (!matched) return null

        val isSevenStars = honorCount == 7
        return WinDecomposition(
            pair = TileType.WIND_EAST,
            isAllUnrelated = true,
            isSevenStars = isSevenStars,
            totalWildcardsUsed = 0
        )
    }

    private fun findStandardDecompositions(
        counts: IntArray,
        wildCount: Int,
        expectedConcealedMelds: Int,
        wildcardType: TileType?,
        results: MutableList<WinDecomposition>
    ) {
        val seenKeys = HashSet<String>()

        fun collectWithPair(
            pairType: TileType,
            pairWild: Int,
            pairIsPureWild: Boolean,
            remCounts: IntArray,
            remWild: Int
        ) {
            val allMeldSets = solveAllMelds(remCounts, remWild, expectedConcealedMelds, wildcardType)
            for (melds in allMeldSets) {
                val canonical = melds.joinToString(";") {
                    "${it.kind.ordinal}:${it.tiles.joinToString(",") { t -> t.ordinal.toString() }}:${it.wildcardsUsed}"
                }
                val key = "${pairType.ordinal}:$pairIsPureWild:$canonical"
                if (seenKeys.add(key)) {
                    results.add(
                        WinDecomposition(
                            pair = pairType,
                            pairWildcardsUsed = pairWild,
                            pairIsPureWild = pairIsPureWild,
                            concealedMelds = melds,
                            totalWildcardsUsed = wildCount
                        )
                    )
                    if (results.size >= 64) return
                }
            }
        }

        val work = counts.copyOf()
        for (p in 0 until TileType.PLAYABLE_COUNT) {
            if (results.size >= 64) return
            if (work[p] >= 2) {
                work[p] -= 2
                collectWithPair(TileType.entries[p], 0, false, work, wildCount)
                work[p] += 2
            }
            if (work[p] >= 1 && wildCount >= 1) {
                work[p] -= 1
                collectWithPair(TileType.entries[p], 1, false, work, wildCount - 1)
                work[p] += 1
            }
        }
        if (wildCount >= 2 && results.size < 64) {
            val repPair = wildcardType ?: TileType.WAN_2
            collectWithPair(repPair, 2, true, work, wildCount - 2)
        }
    }

    private fun solveAllMelds(
        counts: IntArray,
        wild: Int,
        expectedMelds: Int,
        wildcardType: TileType?
    ): List<List<ParsedMeld>> {
        val wanSol = solveSuitMelds(counts, 0, wild)
        val tiaoSol = solveSuitMelds(counts, 9, wild)
        val tongSol = solveSuitMelds(counts, 18, wild)
        val honorSol = solveHonorMelds(counts, wild) ?: return emptyList()

        val (honorWildUsed, honorMelds) = honorSol
        if (honorWildUsed > wild) return emptyList()

        val combined = mutableListOf<List<ParsedMeld>>()
        for ((w1, m1) in wanSol) {
            if (w1 + honorWildUsed > wild) continue
            for ((w2, m2) in tiaoSol) {
                if (w1 + w2 + honorWildUsed > wild) continue
                for ((w3, m3) in tongSol) {
                    val totalUsed = w1 + w2 + w3 + honorWildUsed
                    if (totalUsed > wild) continue
                    val remWild = wild - totalUsed
                    if (remWild % 3 != 0) continue
                    val extraWildMelds = remWild / 3
                    val allMelds = ArrayList<ParsedMeld>(expectedMelds)
                    allMelds.addAll(m1)
                    allMelds.addAll(m2)
                    allMelds.addAll(m3)
                    allMelds.addAll(honorMelds)
                    val wildTile = wildcardType ?: TileType.DRAGON_RED
                    repeat(extraWildMelds) {
                        allMelds.add(
                            ParsedMeld(
                                kind = ParsedMeldKind.TRIPLET,
                                tiles = listOf(wildTile, wildTile, wildTile),
                                wildcardsUsed = 3
                            )
                        )
                    }
                    if (allMelds.size == expectedMelds) {
                        val sorted = allMelds.sortedWith(
                            compareBy<ParsedMeld>({ it.kind.ordinal }, { it.tiles.first().ordinal }, { it.wildcardsUsed })
                        )
                        combined.add(sorted)
                        if (combined.size >= 32) return combined
                    }
                }
            }
        }
        return combined
    }

    private fun solveSuitMelds(
        fullCounts: IntArray,
        offset: Int,
        maxWild: Int
    ): List<Pair<Int, List<ParsedMeld>>> {
        val suitArr = IntArray(9) { fullCounts[offset + it] }
        val solutions = mutableListOf<Pair<Int, List<ParsedMeld>>>()
        val seen = HashSet<String>()

        fun dfs(wildUsed: Int, acc: MutableList<ParsedMeld>) {
            if (solutions.size >= 24) return
            var first = -1
            for (i in 0 until 9) {
                if (suitArr[i] > 0) {
                    first = i
                    break
                }
            }
            if (first == -1) {
                val sorted = acc.sortedWith(
                    compareBy<ParsedMeld>({ it.kind.ordinal }, { it.tiles.first().ordinal }, { it.wildcardsUsed })
                )
                val key = "$wildUsed:" + sorted.joinToString("|") {
                    "${it.kind.ordinal},${it.tiles.first().ordinal},${it.wildcardsUsed}"
                }
                if (seen.add(key)) {
                    solutions.add(wildUsed to sorted)
                }
                return
            }

            // 1. Triplet (first, first, first)
            run {
                val take = minOf(3, suitArr[first])
                val wNeed = 3 - take
                if (wildUsed + wNeed <= maxWild) {
                    suitArr[first] -= take
                    val tile = TileType.entries[offset + first]
                    acc.add(ParsedMeld(ParsedMeldKind.TRIPLET, listOf(tile, tile, tile), wNeed))
                    dfs(wildUsed + wNeed, acc)
                    acc.removeAt(acc.lastIndex)
                    suitArr[first] += take
                }
            }

            // 2. Sequence (first, first+1, first+2)
            if (first <= 6) {
                val take1 = if (suitArr[first + 1] > 0) 1 else 0
                val take2 = if (suitArr[first + 2] > 0) 1 else 0
                val wNeed = (1 - take1) + (1 - take2)
                if (wildUsed + wNeed <= maxWild) {
                    suitArr[first]--
                    suitArr[first + 1] -= take1
                    suitArr[first + 2] -= take2
                    acc.add(
                        ParsedMeld(
                            ParsedMeldKind.SEQUENCE,
                            listOf(
                                TileType.entries[offset + first],
                                TileType.entries[offset + first + 1],
                                TileType.entries[offset + first + 2]
                            ),
                            wNeed
                        )
                    )
                    dfs(wildUsed + wNeed, acc)
                    acc.removeAt(acc.lastIndex)
                    suitArr[first]++
                    suitArr[first + 1] += take1
                    suitArr[first + 2] += take2
                }
            }

            // 3. Sequence (first-1, first, first+1) -- vital for e.g. [8,9] + 1 wild!
            if (first in 1..7) {
                val takeNext = if (suitArr[first + 1] > 0) 1 else 0
                val wNeed = 1 + (1 - takeNext) // first-1 is always 0 since first is earliest nonzero
                if (wildUsed + wNeed <= maxWild) {
                    suitArr[first]--
                    suitArr[first + 1] -= takeNext
                    acc.add(
                        ParsedMeld(
                            ParsedMeldKind.SEQUENCE,
                            listOf(
                                TileType.entries[offset + first - 1],
                                TileType.entries[offset + first],
                                TileType.entries[offset + first + 1]
                            ),
                            wNeed
                        )
                    )
                    dfs(wildUsed + wNeed, acc)
                    acc.removeAt(acc.lastIndex)
                    suitArr[first]++
                    suitArr[first + 1] += takeNext
                }
            }

            // 4. Sequence (first-2, first-1, first) -- uses 2 wilds
            if (first >= 2 && wildUsed + 2 <= maxWild) {
                suitArr[first]--
                acc.add(
                    ParsedMeld(
                        ParsedMeldKind.SEQUENCE,
                        listOf(
                            TileType.entries[offset + first - 2],
                            TileType.entries[offset + first - 1],
                            TileType.entries[offset + first]
                        ),
                        2
                    )
                )
                dfs(wildUsed + 2, acc)
                acc.removeAt(acc.lastIndex)
                suitArr[first]++
            }
        }

        dfs(0, mutableListOf())
        return solutions
    }

    private fun solveHonorMelds(
        fullCounts: IntArray,
        maxWild: Int
    ): Pair<Int, List<ParsedMeld>>? {
        var wUsed = 0
        val melds = mutableListOf<ParsedMeld>()
        for (i in 27 until TileType.PLAYABLE_COUNT) {
            val c = fullCounts[i]
            if (c == 0) continue
            val tile = TileType.entries[i]
            when (c) {
                1 -> {
                    wUsed += 2
                    melds.add(ParsedMeld(ParsedMeldKind.TRIPLET, listOf(tile, tile, tile), 2))
                }
                2 -> {
                    wUsed += 1
                    melds.add(ParsedMeld(ParsedMeldKind.TRIPLET, listOf(tile, tile, tile), 1))
                }
                3 -> {
                    melds.add(ParsedMeld(ParsedMeldKind.TRIPLET, listOf(tile, tile, tile), 0))
                }
                4 -> {
                    wUsed += 2
                    melds.add(ParsedMeld(ParsedMeldKind.TRIPLET, listOf(tile, tile, tile), 0))
                    melds.add(ParsedMeld(ParsedMeldKind.TRIPLET, listOf(tile, tile, tile), 2))
                }
                else -> return null
            }
            if (wUsed > maxWild) return null
        }
        return wUsed to melds
    }

    // Fast feasibility check for Shanten & Ting loops
    private fun canCompleteMeldsFast(counts: IntArray, wild: Int): Boolean {
        var honorWild = 0
        for (i in 27 until TileType.PLAYABLE_COUNT) {
            val c = counts[i]
            if (c == 0) continue
            honorWild += when (c) {
                1 -> 2
                2 -> 1
                3 -> 0
                4 -> 2
                else -> return false
            }
        }
        if (honorWild > wild) return false
        val remWildAfterHonor = wild - honorWild

        val wMin0 = minWildForSuit(counts, 0, remWildAfterHonor)
        if (wMin0 > remWildAfterHonor) return false
        val wMin1 = minWildForSuit(counts, 9, remWildAfterHonor - wMin0)
        if (wMin0 + wMin1 > remWildAfterHonor) return false
        val wMin2 = minWildForSuit(counts, 18, remWildAfterHonor - wMin0 - wMin1)
        if (wMin0 + wMin1 + wMin2 > remWildAfterHonor) return false

        // Note: any extra wilds beyond minimal sum must still total a multiple of 3 across the whole hand;
        // since total tiles in counts + wild is already a multiple of 3 (each meld = 3 tiles),
        // the leftover wilds are AUTOMATICALLY a multiple of 3!
        return true
    }

    private fun minWildForSuit(fullCounts: IntArray, offset: Int, cap: Int): Int {
        val arr = IntArray(9) { fullCounts[offset + it] }
        var best = cap + 1

        fun dfs(wildUsed: Int) {
            if (wildUsed >= best) return
            var first = -1
            for (i in 0 until 9) {
                if (arr[i] > 0) {
                    first = i
                    break
                }
            }
            if (first == -1) {
                best = wildUsed
                return
            }

            // Triplet
            val takeT = minOf(3, arr[first])
            val wT = 3 - takeT
            if (wildUsed + wT < best) {
                arr[first] -= takeT
                dfs(wildUsed + wT)
                arr[first] += takeT
            }

            // Seq (first, first+1, first+2)
            if (first <= 6) {
                val t1 = if (arr[first + 1] > 0) 1 else 0
                val t2 = if (arr[first + 2] > 0) 1 else 0
                val wS = (1 - t1) + (1 - t2)
                if (wildUsed + wS < best) {
                    arr[first]--
                    arr[first + 1] -= t1
                    arr[first + 2] -= t2
                    dfs(wildUsed + wS)
                    arr[first]++
                    arr[first + 1] += t1
                    arr[first + 2] += t2
                }
            }

            // Seq (first-1, first, first+1)
            if (first in 1..7) {
                val tNext = if (arr[first + 1] > 0) 1 else 0
                val wMid = 1 + (1 - tNext)
                if (wildUsed + wMid < best) {
                    arr[first]--
                    arr[first + 1] -= tNext
                    dfs(wildUsed + wMid)
                    arr[first]++
                    arr[first + 1] += tNext
                }
            }
        }

        dfs(0)
        return best
    }
}
