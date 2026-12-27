package com.chinamahjong.app.engine

import com.chinamahjong.app.model.TileInstance
import com.chinamahjong.app.model.TileType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HandAnalyzerTest {

    private fun makeTiles(vararg types: TileType): List<TileInstance> =
        types.mapIndexed { idx, t -> TileInstance(idx, t) }

    @Test
    fun standardHand_noWildcards_wins() {
        val tiles = makeTiles(
            TileType.WAN_1, TileType.WAN_2, TileType.WAN_3,
            TileType.TIAO_4, TileType.TIAO_5, TileType.TIAO_6,
            TileType.TONG_7, TileType.TONG_8, TileType.TONG_9,
            TileType.WIND_EAST, TileType.WIND_EAST, TileType.WIND_EAST,
            TileType.DRAGON_RED, TileType.DRAGON_RED
        )
        val (counts, wilds) = HandAnalyzer.extractCountsAndWilds(tiles, null)
        assertTrue(HandAnalyzer.canWinFast(counts, wilds, expectedConcealedMelds = 4))
        val decomps = HandAnalyzer.findDecompositions(counts, wilds, expectedConcealedMelds = 4)
        assertTrue(decomps.isNotEmpty())
    }

    @Test
    fun wildcardEdgeSequence_89WithOneWild_forms789() {
        // 8万 + 9万 + 1赖子 -> must form 7-8-9万!
        val tiles = makeTiles(
            TileType.WAN_8, TileType.WAN_9,
            TileType.TIAO_2, TileType.TIAO_3, TileType.TIAO_4,
            TileType.TONG_5, TileType.TONG_5, TileType.TONG_5,
            TileType.TONG_6, TileType.TONG_7, TileType.TONG_8,
            TileType.WAN_2, TileType.WAN_2,
            TileType.DRAGON_RED // wildcard
        )
        val (counts, wilds) = HandAnalyzer.extractCountsAndWilds(tiles, TileType.DRAGON_RED)
        assertTrue(HandAnalyzer.canWinFast(counts, wilds, expectedConcealedMelds = 4))
        val decomps = HandAnalyzer.findDecompositions(
            counts, wilds, expectedConcealedMelds = 4, wildcardType = TileType.DRAGON_RED
        )
        assertTrue(
            decomps.any { d ->
                d.concealedMelds.any {
                    it.kind == ParsedMeldKind.SEQUENCE &&
                        it.tiles == listOf(TileType.WAN_7, TileType.WAN_8, TileType.WAN_9)
                }
            }
        )
    }

    @Test
    fun wildcardMiddleGap_13WithOneWild_forms123() {
        val tiles = makeTiles(
            TileType.WAN_1, TileType.WAN_3,
            TileType.TIAO_1, TileType.TIAO_2, TileType.TIAO_3,
            TileType.TONG_1, TileType.TONG_2, TileType.TONG_3,
            TileType.WAN_5, TileType.WAN_5, TileType.WAN_5,
            TileType.TONG_9, TileType.TONG_9,
            TileType.DRAGON_RED
        )
        val (counts, wilds) = HandAnalyzer.extractCountsAndWilds(tiles, TileType.DRAGON_RED)
        assertTrue(HandAnalyzer.canWinFast(counts, wilds, expectedConcealedMelds = 4))
    }

    @Test
    fun fourWildcards_complexHand_wins() {
        val tiles = makeTiles(
            TileType.WAN_1, TileType.WAN_4, TileType.TIAO_2, TileType.TIAO_5,
            TileType.TONG_3, TileType.TONG_6, TileType.TONG_7, TileType.TONG_8,
            TileType.WAN_9, TileType.TIAO_9,
            TileType.DRAGON_RED, TileType.DRAGON_RED, TileType.DRAGON_RED, TileType.DRAGON_RED
        )
        // 1万4万 (needs 2? no 14 can't meld with 1 wild), wait let's construct valid 4-wild hand:
        // 1万2万(1w) + 5条5条(1w) + 7筒8筒9筒 + 9万9万 + 东(2w) -> total 4w!
        val validTiles = makeTiles(
            TileType.WAN_1, TileType.WAN_2,
            TileType.TIAO_5, TileType.TIAO_5,
            TileType.TONG_7, TileType.TONG_8, TileType.TONG_9,
            TileType.WAN_9, TileType.WAN_9,
            TileType.WIND_EAST,
            TileType.DRAGON_RED, TileType.DRAGON_RED, TileType.DRAGON_RED, TileType.DRAGON_RED
        )
        val (counts, wilds) = HandAnalyzer.extractCountsAndWilds(validTiles, TileType.DRAGON_RED)
        assertTrue(HandAnalyzer.canWinFast(counts, wilds, expectedConcealedMelds = 4))
        val (badCounts, badWilds) = HandAnalyzer.extractCountsAndWilds(tiles, TileType.DRAGON_RED)
        // Check deterministic execution (no crash)
        HandAnalyzer.findDecompositions(badCounts, badWilds, expectedConcealedMelds = 4)
    }

    @Test
    fun sevenPairs_andLuxury_detected() {
        val tiles = makeTiles(
            TileType.WAN_1, TileType.WAN_1, TileType.WAN_1, TileType.WAN_1,
            TileType.WAN_5, TileType.WAN_5,
            TileType.TIAO_3, TileType.TIAO_3,
            TileType.TONG_8, TileType.TONG_8,
            TileType.TONG_9, TileType.TONG_9,
            TileType.TIAO_7,
            TileType.DRAGON_RED
        )
        val (counts, wilds) = HandAnalyzer.extractCountsAndWilds(tiles, TileType.DRAGON_RED)
        val decomps = HandAnalyzer.findDecompositions(counts, wilds, expectedConcealedMelds = 4)
        assertTrue(decomps.any { it.isSevenPairs && it.sevenPairLuxuryCount == 1 })
    }

    @Test
    fun thirteenOrphans_andSevenStars_detected() {
        val orphans = makeTiles(
            TileType.WAN_1, TileType.WAN_9,
            TileType.TIAO_1, TileType.TIAO_9,
            TileType.TONG_1, TileType.TONG_9,
            TileType.WIND_EAST, TileType.WIND_SOUTH, TileType.WIND_WEST, TileType.WIND_NORTH,
            TileType.DRAGON_RED, TileType.DRAGON_GREEN, TileType.DRAGON_WHITE,
            TileType.DRAGON_WHITE
        )
        val (c1, w1) = HandAnalyzer.extractCountsAndWilds(orphans, null)
        val d1 = HandAnalyzer.findDecompositions(
            c1, w1, expectedConcealedMelds = 4, allowThirteenOrphans = true
        )
        assertTrue(d1.any { it.isThirteenOrphans })

        val sevenStars = makeTiles(
            TileType.WAN_1, TileType.WAN_4, TileType.WAN_7,
            TileType.TIAO_2, TileType.TIAO_5,
            TileType.TONG_3, TileType.TONG_9,
            TileType.WIND_EAST, TileType.WIND_SOUTH, TileType.WIND_WEST, TileType.WIND_NORTH,
            TileType.DRAGON_RED, TileType.DRAGON_GREEN, TileType.DRAGON_WHITE
        )
        val (c2, w2) = HandAnalyzer.extractCountsAndWilds(sevenStars, null)
        val d2 = HandAnalyzer.findDecompositions(
            c2, w2, expectedConcealedMelds = 4, allowAllUnrelated = true
        )
        assertTrue(d2.any { it.isAllUnrelated && it.isSevenStars })
    }

    @Test
    fun invalidHand_rejected() {
        val tiles = makeTiles(
            TileType.WAN_1, TileType.WAN_3, TileType.WAN_6,
            TileType.TIAO_2, TileType.TIAO_4, TileType.TIAO_8,
            TileType.TONG_1, TileType.TONG_5, TileType.TONG_9,
            TileType.WIND_EAST, TileType.WIND_SOUTH, TileType.WIND_WEST,
            TileType.DRAGON_RED, TileType.DRAGON_GREEN
        )
        val (counts, wilds) = HandAnalyzer.extractCountsAndWilds(tiles, null)
        assertFalse(
            HandAnalyzer.canWinFast(
                counts, wilds, expectedConcealedMelds = 4,
                allowSevenPairs = true, allowThirteenOrphans = true, allowAllUnrelated = true
            )
        )
    }
}
