package com.chinamahjong.app.engine

import com.chinamahjong.app.model.DongbeiConditionStatus
import com.chinamahjong.app.model.FanItem
import com.chinamahjong.app.model.Meld
import com.chinamahjong.app.model.MeldType
import com.chinamahjong.app.model.PlayerState
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.Seat
import com.chinamahjong.app.model.TileInstance
import com.chinamahjong.app.model.TileSuit
import com.chinamahjong.app.model.TileType

data class WinContext(
    val isZiMo: Boolean,
    val fromSeat: Seat? = null,
    val isTianHu: Boolean = false,
    val isDiHu: Boolean = false,
    val isKongFlower: Boolean = false,
    val isRobKong: Boolean = false,
    val isLastTile: Boolean = false,
    val isKongDiscard: Boolean = false,
    val seatWind: TileType = TileType.WIND_EAST,
    val roundWind: TileType = TileType.WIND_EAST,
    val isDealer: Boolean = false,
    val wildcardType: TileType? = null,
    val baseStake: Int = 50,
    val ignoreKnockRequirement: Boolean = false
)

data class WinEvaluation(
    val totalFan: Int,
    val rawPoints: Int,
    val fans: List<FanItem>,
    val isBigHand: Boolean = false,
    val isPureNoWild: Boolean = false,
    val decomposition: WinDecomposition? = null
)

private data class UnifiedMeld(
    val isTripletOrKong: Boolean,
    val isKong: Boolean,
    val isConcealed: Boolean,
    val tiles: List<TileType>,
    val wildcardsUsed: Int
) {
    val first: TileType get() = tiles.first()
}

object FanEvaluator {

    fun evaluateWin(
        ruleSetId: RuleSetId,
        player: PlayerState,
        winningTile: TileType,
        context: WinContext
    ): WinEvaluation? {
        val concealedTypes = player.hand.map { it.type } + winningTile
        val expectedConcealed = 4 - player.melds.size
        if (concealedTypes.size != expectedConcealed * 3 + 2) return null

        return when (ruleSetId) {
            RuleSetId.SICHUAN_XUEZHAN -> evaluateSichuan(player, concealedTypes, winningTile, context)
            RuleSetId.GUOBIAO -> evaluateGuobiao(player, concealedTypes, winningTile, context)
            RuleSetId.GUANGDONG_TUIDAOHU -> evaluateGuangdong(player, concealedTypes, winningTile, context)
            RuleSetId.SHANGHAI_QIAOMA -> evaluateShanghai(player, concealedTypes, winningTile, context)
            RuleSetId.CHANGSHA_MAHJONG -> evaluateChangsha(player, concealedTypes, winningTile, context)
            RuleSetId.HONGZHONG_LAIZI -> evaluateHongzhong(player, concealedTypes, winningTile, context)
            RuleSetId.DONGBEI_MAHJONG -> evaluateDongbei(player, concealedTypes, winningTile, context)
            RuleSetId.BEIJING_MAHJONG -> evaluateBeijing(player, concealedTypes, winningTile, context)
        }
    }

    fun inspectDongbeiStatus(player: PlayerState): DongbeiConditionStatus {
        val allTypes = player.allConcealedTiles.map { it.type } + player.melds.flatMap { m -> m.tiles.map { it.type } }
        val hasOpened = player.melds.any { it.type.isOpen }
        val suits = allTypes.filter { it.isSuited }.map { it.suit }.toSet()
        val hasThreeSuits = suits.contains(TileSuit.WAN) && suits.contains(TileSuit.TIAO) && suits.contains(TileSuit.TONG)
        val hasYaoJiu = allTypes.any { it.isTerminalOrHonor }
        val hasMeldCha = player.melds.any { it.type == MeldType.PONG || it.type.isKong }
        val counts = IntArray(TileType.PLAYABLE_COUNT)
        for (t in player.allConcealedTiles) {
            if (!t.type.isFlower) counts[t.type.ordinal]++
        }
        val hasHandTriplet = (0 until TileType.PLAYABLE_COUNT).any { counts[it] >= 3 }
        val hasDragonPair = counts[TileType.DRAGON_RED.ordinal] >= 2 ||
            counts[TileType.DRAGON_GREEN.ordinal] >= 2 ||
            counts[TileType.DRAGON_WHITE.ordinal] >= 2
        return DongbeiConditionStatus(
            hasOpened = hasOpened,
            hasThreeSuits = hasThreeSuits,
            hasYaoJiu = hasYaoJiu,
            hasCha = hasMeldCha || hasHandTriplet || hasDragonPair
        )
    }

    private fun toCounts(types: List<TileType>, wildcardType: TileType? = null): Pair<IntArray, Int> {
        val counts = IntArray(TileType.PLAYABLE_COUNT)
        var wilds = 0
        for (t in types) {
            if (t.isFlower) continue
            if (wildcardType != null && t == wildcardType) {
                wilds++
            } else {
                counts[t.ordinal]++
            }
        }
        return counts to wilds
    }

    private fun unifyMelds(openMelds: List<Meld>, decomp: WinDecomposition): List<UnifiedMeld> {
        val list = ArrayList<UnifiedMeld>(4)
        for (m in openMelds) {
            val isTriplet = m.type == MeldType.PONG || m.type.isKong
            val tiles = if (m.type.isKong) m.tiles.take(3).map { it.type } else m.tiles.map { it.type }.sortedBy { it.ordinal }
            list.add(
                UnifiedMeld(
                    isTripletOrKong = isTriplet,
                    isKong = m.type.isKong,
                    isConcealed = m.type == MeldType.CONCEALED_KONG,
                    tiles = tiles,
                    wildcardsUsed = 0
                )
            )
        }
        for (pm in decomp.concealedMelds) {
            list.add(
                UnifiedMeld(
                    isTripletOrKong = pm.kind == ParsedMeldKind.TRIPLET,
                    isKong = false,
                    isConcealed = true,
                    tiles = pm.tiles,
                    wildcardsUsed = pm.wildcardsUsed
                )
            )
        }
        return list
    }

    private fun isSingleSuit(allTileTypes: List<TileType>): Boolean {
        val suits = allTileTypes.map { it.suit }.toSet()
        return suits.size == 1 && suits.first().isNumericSuit
    }

    private fun isMixedSuit(allTileTypes: List<TileType>): Boolean {
        val numericSuits = allTileTypes.filter { it.isSuited }.map { it.suit }.toSet()
        val hasHonors = allTileTypes.any { it.isHonor }
        return numericSuits.size == 1 && hasHonors
    }

    private fun isAllHonors(allTileTypes: List<TileType>): Boolean {
        return allTileTypes.isNotEmpty() && allTileTypes.all { it.isHonor }
    }

    private fun countFourOfAKind(concealedTypes: List<TileType>, openMelds: List<Meld>): Int {
        val totalCounts = IntArray(TileType.PLAYABLE_COUNT)
        for (t in concealedTypes) {
            if (!t.isFlower) totalCounts[t.ordinal]++
        }
        for (m in openMelds) {
            if (m.type.isKong) {
                totalCounts[m.tiles.first().type.ordinal] += 4
            } else {
                for (t in m.tiles) {
                    if (!t.type.isFlower) totalCounts[t.type.ordinal]++
                }
            }
        }
        return totalCounts.count { it >= 4 }
    }

    private fun isWaitEdgeOrMiddle(
        decomp: WinDecomposition,
        winningTile: TileType
    ): Boolean {
        if (decomp.isSevenPairs || decomp.isThirteenOrphans || decomp.isAllUnrelated) return false
        for (pm in decomp.concealedMelds) {
            if (pm.kind == ParsedMeldKind.SEQUENCE && pm.wildcardsUsed == 0) {
                val a = pm.tiles[0]
                val b = pm.tiles[1]
                val c = pm.tiles[2]
                if (winningTile == b) return true
                if (a.rank == 1 && b.rank == 2 && winningTile == c) return true
                if (b.rank == 8 && c.rank == 9 && winningTile == a) return true
            }
        }
        return false
    }

    // ==================== 1. 四川血战到底 ====================
    private fun evaluateSichuan(
        player: PlayerState,
        concealedTypes: List<TileType>,
        winningTile: TileType,
        context: WinContext
    ): WinEvaluation? {
        val voidSuit = player.voidSuit ?: return null
        val allTypes = concealedTypes + player.melds.flatMap { m -> m.tiles.map { it.type } }
        if (allTypes.any { it.suit == voidSuit || !it.isSuited }) return null

        val (counts, wilds) = toCounts(concealedTypes)
        val decomps = HandAnalyzer.findDecompositions(
            counts = counts,
            wildCount = wilds,
            expectedConcealedMelds = 4 - player.melds.size,
            allowSevenPairs = true,
            allowThirteenOrphans = false,
            allowAllUnrelated = false
        )
        if (decomps.isEmpty()) return null

        val isSingleSuit = isSingleSuit(allTypes)
        val roots = countFourOfAKind(concealedTypes, player.melds)
        val isJinGouDiao = player.melds.size == 4 && concealedTypes.size == 2

        var best: WinEvaluation? = null
        for (decomp in decomps) {
            val fans = mutableListOf<FanItem>()
            if (decomp.isSevenPairs) {
                if (decomp.sevenPairLuxuryCount >= 1) {
                    fans.add(FanItem("龙七对", 3))
                    if (decomp.sevenPairLuxuryCount > 1) {
                        fans.add(FanItem("双龙七对加成", decomp.sevenPairLuxuryCount - 1))
                    }
                } else {
                    fans.add(FanItem("七对", 2))
                }
            } else {
                val melds = unifyMelds(player.melds, decomp)
                val allTriplets = melds.all { it.isTripletOrKong }
                val allYaoJiu = melds.all { m -> m.tiles.any { it.isTerminal } } && decomp.pair.isTerminal
                val all258 = melds.all { m -> m.tiles.all { it.is258 } } && decomp.pair.is258

                if (allTriplets && all258) {
                    fans.add(FanItem("将对", 3))
                } else if (allTriplets) {
                    fans.add(FanItem("对对胡", 1))
                }
                if (allYaoJiu) {
                    fans.add(FanItem("带幺九", 2))
                }
                if (isJinGouDiao) {
                    fans.add(FanItem("金钩钓", 1))
                }
            }

            if (isSingleSuit) fans.add(FanItem("清一色", 2))

            val extraRoots = if (decomp.isSevenPairs && decomp.sevenPairLuxuryCount >= 1) {
                maxOf(0, roots - decomp.sevenPairLuxuryCount)
            } else {
                roots
            }
            if (extraRoots > 0) fans.add(FanItem("根 ×$extraRoots", extraRoots))

            if (context.isZiMo) fans.add(FanItem("自摸", 1))
            if (context.isKongFlower) fans.add(FanItem("杠上开花", 1))
            if (context.isKongDiscard) fans.add(FanItem("杠上炮", 1))
            if (context.isRobKong) fans.add(FanItem("抢杠胡", 1))
            if (context.isLastTile) fans.add(FanItem("海底捞月", 1))
            if (context.isTianHu) fans.add(FanItem("天胡", 3))
            else if (context.isDiHu) fans.add(FanItem("地胡", 3))

            if (fans.isEmpty()) fans.add(FanItem("平胡", 0))

            val totalFan = fans.sumOf { it.fan }
            val cappedFan = minOf(totalFan, 6)
            val points = context.baseStake * (1 shl cappedFan)
            val cand = WinEvaluation(
                totalFan = totalFan,
                rawPoints = points,
                fans = fans,
                isBigHand = totalFan >= 2,
                isPureNoWild = true,
                decomposition = decomp
            )
            if (best == null || cand.rawPoints > best.rawPoints || (cand.rawPoints == best.rawPoints && cand.totalFan > best.totalFan)) {
                best = cand
            }
        }
        return best
    }

    // ==================== 2. 国标麻将 (MCR) ====================
    private fun evaluateGuobiao(
        player: PlayerState,
        concealedTypes: List<TileType>,
        winningTile: TileType,
        context: WinContext
    ): WinEvaluation? {
        val (counts, wilds) = toCounts(concealedTypes)
        val decomps = HandAnalyzer.findDecompositions(
            counts = counts,
            wildCount = wilds,
            expectedConcealedMelds = 4 - player.melds.size,
            allowSevenPairs = true,
            allowThirteenOrphans = true,
            allowAllUnrelated = true
        )
        if (decomps.isEmpty()) return null

        val allTypes = concealedTypes + player.melds.flatMap { m -> m.tiles.map { it.type } }
        val isMenQing = player.melds.none { it.type.isOpen }
        val flowerCount = player.flowers.size

        var best: WinEvaluation? = null
        for (decomp in decomps) {
            val fans = scoreGuobiaoDecomposition(
                player = player,
                concealedTypes = concealedTypes,
                allTypes = allTypes,
                winningTile = winningTile,
                decomp = decomp,
                isMenQing = isMenQing,
                context = context
            )
            val coreFan = fans.sumOf { it.fan }
            if (coreFan < 8) continue

            val finalFans = if (flowerCount > 0) {
                fans + FanItem("花牌 ×$flowerCount (不计起胡)", flowerCount)
            } else {
                fans
            }
            val totalFan = coreFan + flowerCount
            val points = (8 + totalFan) * context.baseStake
            val cand = WinEvaluation(
                totalFan = totalFan,
                rawPoints = points,
                fans = finalFans,
                isBigHand = coreFan >= 16,
                isPureNoWild = true,
                decomposition = decomp
            )
            if (best == null || cand.totalFan > best.totalFan) {
                best = cand
            }
        }
        return best
    }

    private fun scoreGuobiaoDecomposition(
        player: PlayerState,
        concealedTypes: List<TileType>,
        allTypes: List<TileType>,
        winningTile: TileType,
        decomp: WinDecomposition,
        isMenQing: Boolean,
        context: WinContext
    ): List<FanItem> {
        val fans = mutableListOf<FanItem>()

        if (decomp.isThirteenOrphans) {
            fans.add(FanItem("十三幺", 88))
            if (context.isKongFlower) fans.add(FanItem("杠上开花", 8))
            if (context.isRobKong) fans.add(FanItem("抢杠和", 8))
            if (context.isLastTile) fans.add(FanItem(if (context.isZiMo) "妙手回春" else "海底捞月", 8))
            if (context.isZiMo) fans.add(FanItem("自摸", 1))
            return fans
        }

        if (decomp.isAllUnrelated) {
            if (decomp.isSevenStars) {
                fans.add(FanItem("七星不靠", 24))
            } else {
                fans.add(FanItem("全不靠", 12))
            }
            if (isMenQing && context.isZiMo) fans.add(FanItem("不求人", 4))
            else if (isMenQing) fans.add(FanItem("门前清", 2))
            else if (context.isZiMo) fans.add(FanItem("自摸", 1))
            return fans
        }

        if (decomp.isSevenPairs) {
            val isSingle = isSingleSuit(allTypes)
            val isAllH = isAllHonors(allTypes)
            val isMixed = isMixedSuit(allTypes)
            val sortedDistinct = allTypes.distinct().sortedBy { it.ordinal }
            val isLianQiDui = isSingle && sortedDistinct.size == 7 &&
                (0..5).all { sortedDistinct[it + 1].ordinal == sortedDistinct[it].ordinal + 1 }

            when {
                isLianQiDui -> fans.add(FanItem("连七对", 88))
                isAllH -> fans.add(FanItem("字一色", 64))
                else -> {
                    fans.add(FanItem("七对", 24))
                    if (isSingle) fans.add(FanItem("清一色", 24))
                    else if (isMixed) fans.add(FanItem("混一色", 6))
                }
            }
            if (allTypes.all { !it.isTerminalOrHonor }) fans.add(FanItem("断幺", 2))
            if (allTypes.none { it.isHonor } && !isSingle) fans.add(FanItem("无字", 1))
            if (decomp.sevenPairLuxuryCount > 0) fans.add(FanItem("四归一", 2 * decomp.sevenPairLuxuryCount))
            if (context.isLastTile) fans.add(FanItem(if (context.isZiMo) "妙手回春" else "海底捞月", 8))
            if (context.isZiMo) fans.add(FanItem("自摸", 1))
            return fans
        }

        val melds = unifyMelds(player.melds, decomp)
        val triplets = melds.filter { it.isTripletOrKong }
        val sequences = melds.filter { !it.isTripletOrKong }
        val kongsCount = player.melds.count { it.type.isKong }
        val concealedKongs = player.melds.count { it.type == MeldType.CONCEALED_KONG }
        val openKongs = player.melds.count { it.type == MeldType.EXPOSED_KONG || it.type == MeldType.ADDED_KONG }
        val concealedTripletsCount = triplets.count { m ->
            if (m.isConcealed) {
                // On discard win, a concealed triplet completed by winningTile is NOT concealed unless it already existed
                true
            } else false
        } - if (!context.isZiMo && decomp.concealedMelds.any { it.kind == ParsedMeldKind.TRIPLET && it.tiles.first() == winningTile } &&
            decomp.pair != winningTile
        ) 1 else 0

        val windTriplets = triplets.count { it.first.suit == TileSuit.WIND }
        val dragonTriplets = triplets.count { it.first.suit == TileSuit.DRAGON }
        val isSingle = isSingleSuit(allTypes)
        val isMixed = isMixedSuit(allTypes)
        val isAllH = isAllHonors(allTypes)
        val greenSet = setOf(
            TileType.TIAO_2, TileType.TIAO_3, TileType.TIAO_4,
            TileType.TIAO_6, TileType.TIAO_8, TileType.DRAGON_GREEN
        )
        val isGreenOneColor = allTypes.all { it in greenSet }

        var blockPingHe = false
        var blockDuanYao = false
        var blockNoHonors = false
        var blockMissingSuit = false
        var blockPengPeng = false
        var blockDragonTriplet = false
        var blockWindTriplets = false
        var blockMenQing = false

        // 88番
        if (windTriplets == 4) {
            fans.add(FanItem("大四喜", 88))
            blockWindTriplets = true
            blockPengPeng = true
        }
        if (dragonTriplets == 3) {
            fans.add(FanItem("大三元", 88))
            blockDragonTriplet = true
        }
        if (isGreenOneColor) fans.add(FanItem("绿一色", 88))
        if (kongsCount == 4) {
            fans.add(FanItem("四杠", 88))
            blockPengPeng = true
        }
        if (isSingle && isMenQing && checkNineGates(concealedTypes)) {
            fans.add(FanItem("九莲宝灯", 88))
            blockNoHonors = true
            blockMissingSuit = true
            blockMenQing = true
        }

        // 64番
        if (allTypes.all { it.isTerminal }) {
            fans.add(FanItem("清幺九", 64))
            blockPengPeng = true
            blockNoHonors = true
        }
        if (windTriplets == 3 && decomp.pair.suit == TileSuit.WIND) {
            fans.add(FanItem("小四喜", 64))
            blockWindTriplets = true
        }
        if (dragonTriplets == 2 && decomp.pair.suit == TileSuit.DRAGON) {
            fans.add(FanItem("小三元", 64))
            blockDragonTriplet = true
        }
        if (isAllH) {
            fans.add(FanItem("字一色", 64))
            blockPengPeng = true
        }
        if (concealedTripletsCount == 4) {
            fans.add(FanItem("四暗刻", 64))
            blockPengPeng = true
            blockMenQing = true
        }

        // 32番
        if (kongsCount == 3) fans.add(FanItem("三杠", 32))
        if (!isAllH && !allTypes.all { it.isTerminal } && allTypes.all { it.isTerminalOrHonor }) {
            fans.add(FanItem("混幺九", 32))
            blockPengPeng = true
        }

        // 24番
        if (isSingle && fans.none { it.name == "九莲宝灯" }) {
            fans.add(FanItem("清一色", 24))
            blockNoHonors = true
            blockMissingSuit = true
        }
        if (allTypes.all { it.isSuited && it.rank % 2 == 0 } && triplets.size == 4) {
            fans.add(FanItem("全双刻", 24))
            blockPengPeng = true
            blockDuanYao = true
        }
        if (allTypes.all { it.isSuited && it.rank >= 7 }) fans.add(FanItem("全大", 24))
        if (allTypes.all { it.isSuited && it.rank in 4..6 }) {
            fans.add(FanItem("全中", 24))
            blockDuanYao = true
        }
        if (allTypes.all { it.isSuited && it.rank <= 3 }) fans.add(FanItem("全小", 24))

        // Sequence cluster checks (同顺 / 步高 / 清龙)
        val seqGroups = sequences.groupBy { it.first }
        val maxSameSeq = seqGroups.values.maxOfOrNull { it.size } ?: 0
        when (maxSameSeq) {
            4 -> fans.add(FanItem("一色四同顺", 48))
            3 -> fans.add(FanItem("一色三同顺", 24))
        }
        val tripGroups = triplets.filter { it.first.isSuited }.groupBy { it.first.rank }
        val sameRankTriplets = tripGroups.values.maxOfOrNull { it.size } ?: 0
        if (sameRankTriplets == 3) fans.add(FanItem("三同刻", 16))

        // 一色三节高 / 四节高
        for (suit in listOf(TileSuit.WAN, TileSuit.TIAO, TileSuit.TONG)) {
            val ranks = triplets.filter { it.first.suit == suit }.map { it.first.rank }.toSet()
            if (ranks.size >= 4 && (1..6).any { r -> (r..r + 3).all { it in ranks } }) {
                fans.add(FanItem("一色四节高", 48))
            } else if (ranks.size >= 3 && (1..7).any { r -> (r..r + 2).all { it in ranks } }) {
                fans.add(FanItem("一色三节高", 24))
            }
            val seqRanks = sequences.filter { it.first.suit == suit }.map { it.first.rank }.toSet()
            if (1 in seqRanks && 4 in seqRanks && 7 in seqRanks) {
                fans.add(FanItem("清龙", 16))
            }
        }

        // 16番
        if (melds.all { m -> m.tiles.any { it.isSuited && it.rank == 5 } } && decomp.pair.isSuited && decomp.pair.rank == 5) {
            fans.add(FanItem("全带五", 16))
            blockDuanYao = true
        }
        if (concealedTripletsCount == 3) fans.add(FanItem("三暗刻", 16))

        // 12番
        if (allTypes.all { it.isSuited && it.rank > 5 }) fans.add(FanItem("大于五", 12))
        if (allTypes.all { it.isSuited && it.rank < 5 }) fans.add(FanItem("小于五", 12))
        if (!blockWindTriplets && windTriplets == 3) {
            fans.add(FanItem("三风刻", 12))
            blockWindTriplets = true
        }

        // 8番
        // 三色三同顺 / 三色三节高
        for (r in 1..7) {
            val hasAll3Seq = listOf(TileSuit.WAN, TileSuit.TIAO, TileSuit.TONG).all { s ->
                sequences.any { it.first.suit == s && it.first.rank == r }
            }
            if (hasAll3Seq) {
                fans.add(FanItem("三色三同顺", 8))
                break
            }
        }
        for (r in 1..9) {
            val hasAll3Trip = listOf(TileSuit.WAN, TileSuit.TIAO, TileSuit.TONG).all { s ->
                triplets.any { it.first.suit == s && it.first.rank == r }
            }
            if (hasAll3Trip && fans.none { it.name == "三同刻" }) {
                fans.add(FanItem("三色三节高", 8))
                break
            }
        }
        if (context.isLastTile) fans.add(FanItem(if (context.isZiMo) "妙手回春" else "海底捞月", 8))
        if (context.isKongFlower) fans.add(FanItem("杠上开花", 8))
        if (context.isRobKong) fans.add(FanItem("抢杠和", 8))

        // 6番
        if (!blockPengPeng && triplets.size == 4) {
            fans.add(FanItem("碰碰和", 6))
            blockPingHe = true
        }
        if (isMixed) {
            fans.add(FanItem("混一色", 6))
            blockMissingSuit = true
        }
        val fiveTypes = setOf(
            allTypes.any { it.suit == TileSuit.WAN },
            allTypes.any { it.suit == TileSuit.TIAO },
            allTypes.any { it.suit == TileSuit.TONG },
            allTypes.any { it.suit == TileSuit.WIND },
            allTypes.any { it.suit == TileSuit.DRAGON }
        )
        if (fiveTypes.all { it }) fans.add(FanItem("五门齐", 6))
        if (player.melds.size == 4 && player.melds.all { it.type.isOpen } && !context.isZiMo) {
            fans.add(FanItem("全求人", 6))
        }
        if (concealedKongs == 2) fans.add(FanItem("双暗杠", 6))
        if (!blockDragonTriplet && dragonTriplets == 2) {
            fans.add(FanItem("双箭刻", 6))
            blockDragonTriplet = true
        }

        // 4番
        if (melds.all { m -> m.tiles.any { it.isTerminalOrHonor } } && decomp.pair.isTerminalOrHonor &&
            fans.none { it.name in setOf("清幺九", "混幺九", "字一色") }
        ) {
            fans.add(FanItem("全带幺", 4))
        }
        if (isMenQing && context.isZiMo && !blockMenQing) {
            fans.add(FanItem("不求人", 4))
            blockMenQing = true
        }
        if (openKongs == 2) fans.add(FanItem("双明杠", 4))

        // 2番
        if (!blockDragonTriplet && dragonTriplets == 1) fans.add(FanItem("箭刻", 2))
        if (!blockWindTriplets) {
            if (triplets.any { it.first == context.roundWind }) fans.add(FanItem("圈风刻", 2))
            if (triplets.any { it.first == context.seatWind }) fans.add(FanItem("门风刻", 2))
        }
        if (isMenQing && !blockMenQing) fans.add(FanItem("门前清", 2))
        if (!blockPingHe && sequences.size == 4 && !decomp.pair.isHonor) {
            fans.add(FanItem("平和", 2))
            blockNoHonors = true
        }
        val fourOfAKindNonKong = countFourOfAKind(concealedTypes, player.melds) - kongsCount
        if (fourOfAKindNonKong > 0) fans.add(FanItem("四归一", 2 * fourOfAKindNonKong))
        if (concealedTripletsCount == 2) fans.add(FanItem("双暗刻", 2))
        if (concealedKongs == 1) fans.add(FanItem("暗杠", 2))
        if (!blockDuanYao && allTypes.none { it.isTerminalOrHonor }) {
            fans.add(FanItem("断幺", 2))
            blockNoHonors = true
        }

        // 1番
        val yiBanGaoCount = seqGroups.values.count { it.size == 2 }
        if (yiBanGaoCount > 0 && maxSameSeq < 3) fans.add(FanItem("一般高", yiBanGaoCount))
        val lianLiu = listOf(TileSuit.WAN, TileSuit.TIAO, TileSuit.TONG).any { s ->
            val sr = sequences.filter { it.first.suit == s }.map { it.first.rank }.toSet()
            (1..4).any { r -> r in sr && (r + 3) in sr }
        }
        if (lianLiu && fans.none { it.name == "清龙" }) fans.add(FanItem("连六", 1))
        val laoShao = listOf(TileSuit.WAN, TileSuit.TIAO, TileSuit.TONG).any { s ->
            val sr = sequences.filter { it.first.suit == s }.map { it.first.rank }.toSet()
            1 in sr && 7 in sr
        }
        if (laoShao && fans.none { it.name == "清龙" }) fans.add(FanItem("老少副", 1))
        if (!blockWindTriplets) {
            val yaoJiuTrip = triplets.count { it.first.isTerminal || (it.first.suit == TileSuit.WIND && it.first != context.roundWind && it.first != context.seatWind) }
            if (yaoJiuTrip > 0 && fans.none { it.name in setOf("清幺九", "混幺九", "字一色") }) {
                fans.add(FanItem("幺九刻", yaoJiuTrip))
            }
        }
        if (openKongs == 1) fans.add(FanItem("明杠", 1))
        val suitedPresent = allTypes.filter { it.isSuited }.map { it.suit }.toSet()
        if (!blockMissingSuit && suitedPresent.size == 2) fans.add(FanItem("缺一门", 1))
        if (!blockNoHonors && allTypes.none { it.isHonor }) fans.add(FanItem("无字", 1))
        if (isWaitEdgeOrMiddle(decomp, winningTile)) {
            val seq = decomp.concealedMelds.firstOrNull {
                it.kind == ParsedMeldKind.SEQUENCE && winningTile in it.tiles
            }
            if (seq != null && seq.tiles[1] == winningTile) fans.add(FanItem("嵌张", 1))
            else fans.add(FanItem("边张", 1))
        } else if (decomp.pair == winningTile && decomp.concealedMelds.none { winningTile in it.tiles }) {
            fans.add(FanItem("单钓将", 1))
        }
        if (context.isZiMo && fans.none { it.name == "不求人" }) fans.add(FanItem("自摸", 1))

        if (fans.isEmpty()) {
            fans.add(FanItem("无番和", 8))
        }
        return fans
    }

    private fun checkNineGates(concealedTypes: List<TileType>): Boolean {
        if (concealedTypes.size != 14) return false
        val suit = concealedTypes.first().suit
        if (!suit.isNumericSuit || concealedTypes.any { it.suit != suit }) return false
        val rankCounts = IntArray(10)
        for (t in concealedTypes) rankCounts[t.rank]++
        if (rankCounts[1] < 3 || rankCounts[9] < 3) return false
        return (2..8).all { rankCounts[it] >= 1 }
    }

    // ==================== 3. 广东推倒胡 ====================
    private fun evaluateGuangdong(
        player: PlayerState,
        concealedTypes: List<TileType>,
        winningTile: TileType,
        context: WinContext
    ): WinEvaluation? {
        val (counts, wilds) = toCounts(concealedTypes)
        val decomps = HandAnalyzer.findDecompositions(
            counts = counts,
            wildCount = wilds,
            expectedConcealedMelds = 4 - player.melds.size,
            allowSevenPairs = true,
            allowThirteenOrphans = true,
            allowAllUnrelated = false
        )
        if (decomps.isEmpty()) return null

        val allTypes = concealedTypes + player.melds.flatMap { m -> m.tiles.map { it.type } }
        val isSingle = isSingleSuit(allTypes)
        val isMixed = isMixedSuit(allTypes)
        val isAllH = isAllHonors(allTypes)

        var best: WinEvaluation? = null
        for (decomp in decomps) {
            val fans = mutableListOf<FanItem>()
            when {
                decomp.isThirteenOrphans -> fans.add(FanItem("十三幺", 8))
                decomp.isSevenPairs -> {
                    when {
                        decomp.sevenPairLuxuryCount > 0 -> fans.add(FanItem("豪华七对", 5))
                        isSingle -> fans.add(FanItem("清七对", 6))
                        else -> fans.add(FanItem("七小对", 4))
                    }
                }
                else -> {
                    val melds = unifyMelds(player.melds, decomp)
                    val allTrip = melds.all { it.isTripletOrKong }
                    when {
                        isAllH -> fans.add(FanItem("字一色", 6))
                        isSingle && allTrip -> fans.add(FanItem("清碰", 6))
                        isSingle -> fans.add(FanItem("清一色", 4))
                        isMixed && allTrip -> fans.add(FanItem("混碰", 4))
                        isMixed -> fans.add(FanItem("混一色", 2))
                        allTrip -> fans.add(FanItem("碰碰胡", 2))
                        else -> fans.add(FanItem("鸡胡", 1))
                    }
                }
            }
            if (context.isZiMo) fans.add(FanItem("自摸", 1))
            if (context.isKongFlower) fans.add(FanItem("杠上开花", 2))
            if (context.isRobKong) fans.add(FanItem("抢杠胡 (包三家)", 1))
            if (context.isTianHu) fans.add(FanItem("天胡", 8))
            else if (context.isDiHu) fans.add(FanItem("地胡", 8))

            val totalFan = fans.sumOf { it.fan }
            val points = context.baseStake * (1 shl minOf(maxOf(0, totalFan - 1), 5))
            val cand = WinEvaluation(
                totalFan = totalFan,
                rawPoints = points,
                fans = fans,
                isBigHand = totalFan >= 3,
                isPureNoWild = true,
                decomposition = decomp
            )
            if (best == null || cand.rawPoints > best.rawPoints) best = cand
        }
        return best
    }

    // ==================== 4. 上海敲麻 ====================
    private fun evaluateShanghai(
        player: PlayerState,
        concealedTypes: List<TileType>,
        winningTile: TileType,
        context: WinContext
    ): WinEvaluation? {
        if (!context.ignoreKnockRequirement && !player.hasKnocked && !context.isTianHu) return null

        val (counts, wilds) = toCounts(concealedTypes)
        val decomps = HandAnalyzer.findDecompositions(
            counts = counts,
            wildCount = wilds,
            expectedConcealedMelds = 4 - player.melds.size,
            allowSevenPairs = true,
            allowThirteenOrphans = false,
            allowAllUnrelated = false
        )
        if (decomps.isEmpty()) return null

        val allTypes = concealedTypes + player.melds.flatMap { m -> m.tiles.map { it.type } }
        val isMenQing = player.melds.none { it.type.isOpen }
        val isSingle = isSingleSuit(allTypes)
        val isMixed = isMixedSuit(allTypes)
        val isAllH = isAllHonors(allTypes)
        val isDaDiaoChe = player.melds.size == 4 && concealedTypes.size == 2

        var best: WinEvaluation? = null
        for (decomp in decomps) {
            val fans = mutableListOf<FanItem>()
            var flowersScore = 1 + player.flowers.size
            fans.add(FanItem("底花", 1))
            if (player.flowers.isNotEmpty()) {
                fans.add(FanItem("花牌 ×${player.flowers.size}", player.flowers.size))
            }

            for (m in player.melds) {
                when (m.type) {
                    MeldType.CONCEALED_KONG -> {
                        flowersScore += 2
                        fans.add(FanItem("暗杠 +2花", 2))
                    }
                    MeldType.EXPOSED_KONG, MeldType.ADDED_KONG -> {
                        flowersScore += 1
                        fans.add(FanItem("明杠 +1花", 1))
                    }
                    else -> {}
                }
            }

            val melds = unifyMelds(player.melds, decomp)
            val honorTripCount = melds.count { it.isTripletOrKong && it.first.isHonor }
            if (honorTripCount > 0) {
                flowersScore += honorTripCount
                fans.add(FanItem("风箭刻 ×$honorTripCount", honorTripCount))
            }

            var mult = 1
            if (decomp.isSevenPairs) {
                mult *= 4
                fans.add(FanItem("七对 (×4)", 4))
            } else {
                val allTrip = melds.all { it.isTripletOrKong }
                if (allTrip) {
                    mult *= 2
                    fans.add(FanItem("碰碰胡 (×2)", 2))
                }
            }
            if (isAllH) {
                mult *= 4
                fans.add(FanItem("字一色 (×4)", 4))
            } else if (isSingle) {
                mult *= 4
                fans.add(FanItem("清一色 (×4)", 4))
            } else if (isMixed) {
                mult *= 2
                fans.add(FanItem("混一色 (×2)", 2))
            }
            if (isMenQing && !decomp.isSevenPairs) {
                mult *= 2
                fans.add(FanItem("门清 (×2)", 2))
            }
            if (isDaDiaoChe) {
                mult *= 2
                fans.add(FanItem("大吊车 (×2)", 2))
            }
            if (context.isKongFlower) {
                mult *= 2
                fans.add(FanItem("杠上开花 (×2)", 2))
            }
            if (context.isLastTile) {
                mult *= 2
                fans.add(FanItem("海底捞月 (×2)", 2))
            }
            if (context.isTianHu) {
                mult *= 4
                fans.add(FanItem("天胡 (×4)", 4))
            }

            val leziCap = if (isSingle || decomp.isSevenPairs || context.isTianHu) 40 else 20
            val rawHua = flowersScore * mult
            val finalHua = minOf(rawHua, leziCap)
            if (rawHua > leziCap) {
                fans.add(FanItem("勒子封顶 ($leziCap 花)", 0))
            }
            val points = finalHua * context.baseStake
            val cand = WinEvaluation(
                totalFan = finalHua,
                rawPoints = points,
                fans = fans,
                isBigHand = mult >= 4 || rawHua >= leziCap,
                isPureNoWild = true,
                decomposition = decomp
            )
            if (best == null || cand.rawPoints > best.rawPoints) best = cand
        }
        return best
    }

    // ==================== 5. 长沙麻将 ====================
    private fun evaluateChangsha(
        player: PlayerState,
        concealedTypes: List<TileType>,
        winningTile: TileType,
        context: WinContext
    ): WinEvaluation? {
        val allTypes = concealedTypes + player.melds.flatMap { m -> m.tiles.map { it.type } }
        if (allTypes.any { !it.isSuited }) return null

        val (counts, wilds) = toCounts(concealedTypes)
        val decomps = HandAnalyzer.findDecompositions(
            counts = counts,
            wildCount = wilds,
            expectedConcealedMelds = 4 - player.melds.size,
            allowSevenPairs = true,
            allowThirteenOrphans = false,
            allowAllUnrelated = false
        )

        val isJiangJiangHu = allTypes.all { it.is258 }
        val isSingle = isSingleSuit(allTypes)
        val isQuanQiuRen = player.melds.size == 4 && player.melds.all { it.type.isOpen } && !context.isZiMo

        // Special case: 将将胡 can win with any 14 tiles that are all 2/5/8 even without melds in Changsha!
        if (decomps.isEmpty()) {
            if (!isJiangJiangHu) return null
            val fans = mutableListOf(FanItem("将将胡", 4))
            if (isSingle) fans.add(FanItem("清一色", 3))
            if (context.isLastTile) fans.add(FanItem("海底捞月", 2))
            if (context.isKongFlower) fans.add(FanItem("杠上开花", 2))
            val totalFan = fans.sumOf { it.fan }
            return WinEvaluation(
                totalFan = totalFan,
                rawPoints = context.baseStake * (1 + totalFan),
                fans = fans,
                isBigHand = true,
                isPureNoWild = true
            )
        }

        var best: WinEvaluation? = null
        for (decomp in decomps) {
            val fans = mutableListOf<FanItem>()
            var isBig = false

            if (decomp.isSevenPairs) {
                isBig = true
                when {
                    decomp.sevenPairLuxuryCount >= 2 -> fans.add(FanItem("双豪华七小对", 6))
                    decomp.sevenPairLuxuryCount == 1 -> fans.add(FanItem("豪华七小对", 5))
                    else -> fans.add(FanItem("七小对", 3))
                }
            } else {
                val melds = unifyMelds(player.melds, decomp)
                if (melds.all { it.isTripletOrKong }) {
                    isBig = true
                    fans.add(FanItem("碰碰胡", 3))
                }
            }
            if (isJiangJiangHu) {
                isBig = true
                fans.add(FanItem("将将胡", 4))
            }
            if (isSingle) {
                isBig = true
                fans.add(FanItem("清一色", 3))
            }
            if (isQuanQiuRen) {
                isBig = true
                fans.add(FanItem("全求人", 3))
            }
            if (context.isLastTile) {
                isBig = true
                fans.add(FanItem("海底捞月", 2))
            }
            if (context.isKongFlower) {
                isBig = true
                fans.add(FanItem("杠上开花", 2))
            }
            if (context.isRobKong) {
                isBig = true
                fans.add(FanItem("抢杠胡", 2))
            }

            // Regular 小胡 MUST have 2/5/8 pair
            if (!isBig) {
                if (!decomp.pair.is258) continue
                fans.add(FanItem("平胡 (258将)", 1))
                if (context.isZiMo) fans.add(FanItem("自摸", 1))
            } else if (context.isZiMo) {
                fans.add(FanItem("自摸", 1))
            }

            val totalFan = fans.sumOf { it.fan }
            val mult = if (isBig) (1 + totalFan) else totalFan
            val points = context.baseStake * mult
            val cand = WinEvaluation(
                totalFan = totalFan,
                rawPoints = points,
                fans = fans,
                isBigHand = isBig,
                isPureNoWild = true,
                decomposition = decomp
            )
            if (best == null || cand.rawPoints > best.rawPoints) best = cand
        }
        return best
    }

    // ==================== 6. 红中赖子麻将 ====================
    private fun evaluateHongzhong(
        player: PlayerState,
        concealedTypes: List<TileType>,
        winningTile: TileType,
        context: WinContext
    ): WinEvaluation? {
        // Only ZiMo or Rob-Kong allowed
        if (!context.isZiMo && !context.isRobKong && !context.isTianHu) return null

        val redCount = concealedTypes.count { it == TileType.DRAGON_RED }
        // Four Red Dragons instant win!
        if (redCount == 4 && concealedTypes.size == 14) {
            val fans = listOf(FanItem("四红中秒胡", 4), FanItem("自摸", 1))
            return WinEvaluation(
                totalFan = 5,
                rawPoints = context.baseStake * 16,
                fans = fans,
                isBigHand = true,
                isPureNoWild = false
            )
        }

        val (counts, wilds) = toCounts(concealedTypes, TileType.DRAGON_RED)
        val decomps = HandAnalyzer.findDecompositions(
            counts = counts,
            wildCount = wilds,
            expectedConcealedMelds = 4 - player.melds.size,
            allowSevenPairs = true,
            allowThirteenOrphans = false,
            allowAllUnrelated = false,
            wildcardType = TileType.DRAGON_RED
        )
        if (decomps.isEmpty()) return null

        val nonWildTypes = concealedTypes.filter { it != TileType.DRAGON_RED } +
            player.melds.flatMap { m -> m.tiles.map { it.type } }
        val isSingle = isSingleSuit(nonWildTypes)
        val isPureNoRed = wilds == 0

        var best: WinEvaluation? = null
        for (decomp in decomps) {
            val fans = mutableListOf<FanItem>()
            if (decomp.isSevenPairs) {
                if (decomp.sevenPairLuxuryCount > 0) fans.add(FanItem("豪华七对", 3))
                else fans.add(FanItem("七小对", 2))
            } else {
                val melds = unifyMelds(player.melds, decomp)
                if (melds.all { it.isTripletOrKong }) fans.add(FanItem("碰碰胡", 1))
            }
            if (isSingle) fans.add(FanItem("清一色", 2))
            if (isPureNoRed) fans.add(FanItem("无红中硬胡 (×2)", 1))
            if (context.isKongFlower) fans.add(FanItem("杠上开花", 1))
            if (context.isRobKong) fans.add(FanItem("抢杠胡", 1))
            if (context.isLastTile) fans.add(FanItem("海底捞月", 1))
            if (fans.isEmpty() || (fans.size == 1 && isPureNoRed)) {
                fans.add(0, FanItem("自摸平胡", 1))
            }

            val totalFan = fans.sumOf { it.fan }
            val points = context.baseStake * (1 shl minOf(maxOf(0, totalFan - 1), 5))
            val cand = WinEvaluation(
                totalFan = totalFan,
                rawPoints = points,
                fans = fans,
                isBigHand = totalFan >= 3,
                isPureNoWild = isPureNoRed,
                decomposition = decomp
            )
            if (best == null || cand.rawPoints > best.rawPoints) best = cand
        }
        return best
    }

    // ==================== 7. 东北沈阳麻将 ====================
    private fun evaluateDongbei(
        player: PlayerState,
        concealedTypes: List<TileType>,
        winningTile: TileType,
        context: WinContext
    ): WinEvaluation? {
        val (counts, wilds) = toCounts(concealedTypes)
        val decomps = HandAnalyzer.findDecompositions(
            counts = counts,
            wildCount = wilds,
            expectedConcealedMelds = 4 - player.melds.size,
            allowSevenPairs = true,
            allowThirteenOrphans = false,
            allowAllUnrelated = false
        )
        if (decomps.isEmpty()) return null

        val allTypes = concealedTypes + player.melds.flatMap { m -> m.tiles.map { it.type } }
        val hasOpened = player.melds.any { it.type.isOpen }
        val suitsPresent = allTypes.filter { it.isSuited }.map { it.suit }.toSet()
        val hasThreeSuits = suitsPresent.containsAll(listOf(TileSuit.WAN, TileSuit.TIAO, TileSuit.TONG))
        val hasYaoJiu = allTypes.any { it.isTerminalOrHonor }
        val isSingle = isSingleSuit(allTypes)
        val isShouBaYi = player.melds.size == 4 && concealedTypes.size == 2

        var best: WinEvaluation? = null
        for (decomp in decomps) {
            val isQiDui = decomp.isSevenPairs
            val melds = if (isQiDui) emptyList() else unifyMelds(player.melds, decomp)
            val hasCha = if (isQiDui) {
                true
            } else {
                melds.any { it.isTripletOrKong } ||
                    decomp.pair in listOf(TileType.DRAGON_RED, TileType.DRAGON_GREEN, TileType.DRAGON_WHITE)
            }

            // Enforce 4 Shenyang conditions (with documented exemptions for 七对 / 清一色)
            val condOpen = hasOpened || isQiDui
            val condSuits = hasThreeSuits || isSingle
            val condYaoJiu = hasYaoJiu
            val condCha = hasCha || isQiDui
            if (!condOpen || !condSuits || !condYaoJiu || !condCha) continue

            val fans = mutableListOf<FanItem>()
            if (isQiDui) {
                fans.add(FanItem("七对", 3))
            } else if (melds.all { it.isTripletOrKong }) {
                fans.add(FanItem("飘胡 (×4)", 2))
            } else {
                fans.add(FanItem("平胡", 1))
            }

            if (isSingle) fans.add(FanItem("清一色", 3))
            if (!isQiDui && isWaitEdgeOrMiddle(decomp, winningTile)) fans.add(FanItem("夹胡 (×2)", 1))
            if (isShouBaYi) fans.add(FanItem("手把一 (×2)", 1))
            if (context.isZiMo) fans.add(FanItem("自摸", 1))
            if (context.isKongFlower) fans.add(FanItem("杠上开花", 1))
            if (context.isDealer) fans.add(FanItem("庄家翻倍", 1))

            val totalFan = fans.sumOf { it.fan }
            val points = context.baseStake * (1 shl minOf(maxOf(0, totalFan - 1), 5))
            val cand = WinEvaluation(
                totalFan = totalFan,
                rawPoints = points,
                fans = fans,
                isBigHand = totalFan >= 3,
                isPureNoWild = true,
                decomposition = decomp
            )
            if (best == null || cand.rawPoints > best.rawPoints) best = cand
        }
        return best
    }

    // ==================== 8. 北京混儿麻将 ====================
    private fun evaluateBeijing(
        player: PlayerState,
        concealedTypes: List<TileType>,
        winningTile: TileType,
        context: WinContext
    ): WinEvaluation? {
        val wildType = context.wildcardType
        val (counts, wilds) = toCounts(concealedTypes, wildType)
        val expectedConcealed = 4 - player.melds.size
        val decomps = HandAnalyzer.findDecompositions(
            counts = counts,
            wildCount = wilds,
            expectedConcealedMelds = expectedConcealed,
            allowSevenPairs = true,
            allowThirteenOrphans = false,
            allowAllUnrelated = false,
            wildcardType = wildType
        )
        if (decomps.isEmpty()) return null

        // Check if hand can ALSO win naturally treating wildType as normal tiles (素胡!)
        val rawCounts = HandAnalyzer.extractRawCounts(
            concealedTypes.mapIndexed { idx, t -> TileInstance(idx, t) }
        )
        val isNaturalPureWin = HandAnalyzer.canWinFast(
            counts = rawCounts,
            wildCount = 0,
            expectedConcealedMelds = expectedConcealed,
            allowSevenPairs = true,
            allowThirteenOrphans = false,
            allowAllUnrelated = false
        )

        val isMenQing = player.melds.none { it.type.isOpen }
        val nonWildTypes = concealedTypes.filter { it != wildType } +
            player.melds.flatMap { m -> m.tiles.map { it.type } }
        val isSingle = isSingleSuit(nonWildTypes)
        val isMixed = isMixedSuit(nonWildTypes)

        var best: WinEvaluation? = null
        for (decomp in decomps) {
            val fans = mutableListOf<FanItem>()
            if (decomp.isSevenPairs) {
                if (decomp.sevenPairLuxuryCount > 0) fans.add(FanItem("豪华七对", 4))
                else fans.add(FanItem("七小对", 3))
            } else {
                val melds = unifyMelds(player.melds, decomp)
                if (melds.all { it.isTripletOrKong }) fans.add(FanItem("碰碰胡", 2))

                // 捉五魁: closed 4万+6万 waiting on 5万
                if (winningTile == TileType.WAN_5 && wildType != TileType.WAN_5) {
                    val hasNatural456 = decomp.concealedMelds.any { pm ->
                        pm.kind == ParsedMeldKind.SEQUENCE && pm.wildcardsUsed == 0 &&
                            pm.tiles == listOf(TileType.WAN_4, TileType.WAN_5, TileType.WAN_6)
                    }
                    if (hasNatural456) {
                        fans.add(FanItem("捉五魁", 2))
                    }
                }

                // 一条龙
                val hasDragonSeq = listOf(TileSuit.WAN, TileSuit.TIAO, TileSuit.TONG).any { s ->
                    val seqRanks = melds.filter { !it.isTripletOrKong && it.first.suit == s }.map { it.first.rank }.toSet()
                    1 in seqRanks && 4 in seqRanks && 7 in seqRanks
                }
                if (hasDragonSeq) fans.add(FanItem("一条龙", 2))
            }

            if (isSingle) fans.add(FanItem("清一色", 3))
            else if (isMixed) fans.add(FanItem("混一色", 2))

            if (isNaturalPureWin) fans.add(FanItem("素胡 (×2)", 1))
            if (isMenQing) fans.add(FanItem("门前清", 1))
            if (player.hasKnocked) fans.add(FanItem("报听", 1))
            if (context.isZiMo) fans.add(FanItem("自摸", 1))
            if (context.isKongFlower) fans.add(FanItem("杠上开花", 2))
            if (context.isLastTile) fans.add(FanItem("海底捞月", 1))
            if (fans.isEmpty()) fans.add(FanItem("平胡", 1))

            val totalFan = fans.sumOf { it.fan }
            val points = context.baseStake * (1 shl minOf(maxOf(0, totalFan - 1), 5))
            val cand = WinEvaluation(
                totalFan = totalFan,
                rawPoints = points,
                fans = fans,
                isBigHand = totalFan >= 3,
                isPureNoWild = isNaturalPureWin,
                decomposition = decomp
            )
            if (best == null || cand.rawPoints > best.rawPoints) best = cand
        }
        return best
    }
}
