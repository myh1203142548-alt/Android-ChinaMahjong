package com.chinamahjong.app.engine

import com.chinamahjong.app.model.Meld
import com.chinamahjong.app.model.MeldType
import com.chinamahjong.app.model.PlayerState
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.Seat
import com.chinamahjong.app.model.TileInstance
import com.chinamahjong.app.model.TileSuit
import com.chinamahjong.app.model.TileType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FanEvaluatorTest {

    private fun inst(vararg types: TileType): List<TileInstance> =
        types.mapIndexed { idx, t -> TileInstance(idx + 100, t) }

    @Test
    fun sichuan_voidSuitBlocked_andQingYiSeScored() {
        val hand = inst(
            TileType.WAN_1, TileType.WAN_1, TileType.WAN_1,
            TileType.WAN_2, TileType.WAN_3, TileType.WAN_4,
            TileType.WAN_5, TileType.WAN_5, TileType.WAN_5,
            TileType.WAN_6, TileType.WAN_7, TileType.WAN_8,
            TileType.WAN_9
        )
        val playerWithVoid = PlayerState(
            seat = Seat.SOUTH, name = "You", isHuman = true,
            hand = hand.dropLast(1) + TileInstance(999, TileType.TIAO_1),
            voidSuit = TileSuit.WAN
        )
        assertNull(
            FanEvaluator.evaluateWin(
                RuleSetId.SICHUAN_XUEZHAN,
                playerWithVoid,
                TileType.WAN_9,
                WinContext(isZiMo = true)
            )
        )

        val validPlayer = PlayerState(
            seat = Seat.SOUTH, name = "You", isHuman = true,
            hand = hand,
            voidSuit = TileSuit.TONG
        )
        val eval = FanEvaluator.evaluateWin(
            RuleSetId.SICHUAN_XUEZHAN,
            validPlayer,
            TileType.WAN_9,
            WinContext(isZiMo = true)
        )
        assertNotNull(eval)
        assertTrue(eval!!.fans.any { it.name == "清一色" })
        assertTrue(eval.fans.any { it.name == "自摸" })
    }

    @Test
    fun guobiao_flowersDoNotSatisfyEightFanMinimum() {
        // Open Chi (234万) + 234条 + 567条 + 456筒 + 88筒 waiting on 8筒 (ZiMo)
        // Core fans: 平和(2) + 断幺(2) + 单钓将(1) + 自摸(1) = 6 fan (< 8).
        // Plus 4 flowers -> 6 + 4 = 10, MUST still return null because flowers don't count toward 8-fan minimum!
        val openMeld = Meld(
            type = MeldType.CHI,
            tiles = inst(TileType.WAN_2, TileType.WAN_3, TileType.WAN_4),
            fromSeat = Seat.WEST
        )
        val hand = inst(
            TileType.TIAO_2, TileType.TIAO_3, TileType.TIAO_4,
            TileType.TIAO_5, TileType.TIAO_6, TileType.TIAO_7,
            TileType.TONG_4, TileType.TONG_5, TileType.TONG_6,
            TileType.TONG_8
        )
        val flowers = inst(
            TileType.FLOWER_SPRING, TileType.FLOWER_SUMMER,
            TileType.FLOWER_AUTUMN, TileType.FLOWER_WINTER
        )
        val player = PlayerState(
            seat = Seat.SOUTH, name = "You", isHuman = true,
            hand = hand, melds = listOf(openMeld), flowers = flowers
        )
        val tooLow = FanEvaluator.evaluateWin(
            RuleSetId.GUOBIAO,
            player,
            TileType.TONG_8,
            WinContext(isZiMo = true)
        )
        assertNull(tooLow)

        // Add 一色三同顺 / 清龙 (1..9 WAN) -> >= 16 core fan, MUST pass!
        val dragonHand = inst(
            TileType.WAN_1, TileType.WAN_2, TileType.WAN_3,
            TileType.WAN_4, TileType.WAN_5, TileType.WAN_6,
            TileType.WAN_7, TileType.WAN_8, TileType.WAN_9,
            TileType.TIAO_2, TileType.TIAO_3, TileType.TIAO_4,
            TileType.TIAO_5
        )
        val strongPlayer = player.copy(hand = dragonHand, melds = emptyList())
        val eval = FanEvaluator.evaluateWin(
            RuleSetId.GUOBIAO,
            strongPlayer,
            TileType.TIAO_5,
            WinContext(isZiMo = true)
        )
        assertNotNull(eval)
        assertTrue(eval!!.totalFan >= 20)
    }

    @Test
    fun shanghai_requiresKnockExceptTianHu() {
        val hand = inst(
            TileType.WAN_1, TileType.WAN_2, TileType.WAN_3,
            TileType.TIAO_4, TileType.TIAO_5, TileType.TIAO_6,
            TileType.TONG_7, TileType.TONG_8, TileType.TONG_9,
            TileType.WIND_EAST, TileType.WIND_EAST, TileType.WIND_EAST,
            TileType.TONG_2
        )
        val unknocked = PlayerState(seat = Seat.SOUTH, name = "You", isHuman = true, hand = hand, hasKnocked = false)
        assertNull(
            FanEvaluator.evaluateWin(RuleSetId.SHANGHAI_QIAOMA, unknocked, TileType.TONG_2, WinContext(isZiMo = false))
        )

        val knocked = unknocked.copy(hasKnocked = true, flowers = inst(TileType.FLOWER_SPRING))
        val eval = FanEvaluator.evaluateWin(RuleSetId.SHANGHAI_QIAOMA, knocked, TileType.TONG_2, WinContext(isZiMo = false))
        assertNotNull(eval)
        assertTrue(eval!!.rawPoints > 0)
    }

    @Test
    fun changsha_258PairGateAndBigHandExemption() {
        // Pair is 1万 -> NOT 258 and NOT big hand -> null!
        val non258 = inst(
            TileType.WAN_2, TileType.WAN_3, TileType.WAN_4,
            TileType.TIAO_4, TileType.TIAO_5, TileType.TIAO_6,
            TileType.TONG_6, TileType.TONG_7, TileType.TONG_8,
            TileType.WAN_7, TileType.WAN_8, TileType.WAN_9,
            TileType.WAN_1
        )
        val p1 = PlayerState(seat = Seat.SOUTH, name = "You", isHuman = true, hand = non258)
        assertNull(
            FanEvaluator.evaluateWin(RuleSetId.CHANGSHA_MAHJONG, p1, TileType.WAN_1, WinContext(isZiMo = false))
        )

        // Pair is 5万 -> passes!
        val pair5 = inst(
            TileType.WAN_2, TileType.WAN_3, TileType.WAN_4,
            TileType.TIAO_4, TileType.TIAO_5, TileType.TIAO_6,
            TileType.TONG_6, TileType.TONG_7, TileType.TONG_8,
            TileType.WAN_7, TileType.WAN_8, TileType.WAN_9,
            TileType.WAN_5
        )
        val p2 = p1.copy(hand = pair5)
        assertNotNull(
            FanEvaluator.evaluateWin(RuleSetId.CHANGSHA_MAHJONG, p2, TileType.WAN_5, WinContext(isZiMo = false))
        )

        // 碰碰胡 with 1万 pair -> Big hand exempts 258!
        val pengPeng = inst(
            TileType.WAN_2, TileType.WAN_2, TileType.WAN_2,
            TileType.TIAO_4, TileType.TIAO_4, TileType.TIAO_4,
            TileType.TONG_6, TileType.TONG_6, TileType.TONG_6,
            TileType.WAN_7, TileType.WAN_7, TileType.WAN_7,
            TileType.WAN_1
        )
        val p3 = p1.copy(hand = pengPeng)
        val evalBig = FanEvaluator.evaluateWin(RuleSetId.CHANGSHA_MAHJONG, p3, TileType.WAN_1, WinContext(isZiMo = false))
        assertNotNull(evalBig)
        assertTrue(evalBig!!.isBigHand)
    }

    @Test
    fun hongzhong_zimoOnly_andFourRedDragons() {
        val hand = inst(
            TileType.WAN_1, TileType.WAN_2, TileType.WAN_3,
            TileType.TIAO_4, TileType.TIAO_5, TileType.TIAO_6,
            TileType.TONG_7, TileType.TONG_8, TileType.TONG_9,
            TileType.WAN_5, TileType.WAN_5, TileType.WAN_5,
            TileType.DRAGON_RED
        )
        val p = PlayerState(seat = Seat.SOUTH, name = "You", isHuman = true, hand = hand)
        // Normal discard blocked
        assertNull(
            FanEvaluator.evaluateWin(RuleSetId.HONGZHONG_LAIZI, p, TileType.TIAO_2, WinContext(isZiMo = false))
        )
        // ZiMo allowed
        assertNotNull(
            FanEvaluator.evaluateWin(RuleSetId.HONGZHONG_LAIZI, p, TileType.TIAO_2, WinContext(isZiMo = true))
        )
        // Four Red Dragons instant win
        val fourRed = inst(
            TileType.WAN_1, TileType.WAN_4, TileType.WAN_7,
            TileType.TIAO_2, TileType.TIAO_5, TileType.TIAO_8,
            TileType.TONG_3, TileType.TONG_6, TileType.TONG_9,
            TileType.WAN_2,
            TileType.DRAGON_RED, TileType.DRAGON_RED, TileType.DRAGON_RED
        )
        val pRed = p.copy(hand = fourRed)
        val evalFour = FanEvaluator.evaluateWin(RuleSetId.HONGZHONG_LAIZI, pRed, TileType.DRAGON_RED, WinContext(isZiMo = true))
        assertNotNull(evalFour)
        assertTrue(evalFour!!.fans.any { it.name.contains("四红中") })
    }

    @Test
    fun dongbei_enforcesFourConditionsAndJiaHu() {
        val chiMeld = Meld(
            MeldType.CHI,
            inst(TileType.TIAO_1, TileType.TIAO_2, TileType.TIAO_3),
            fromSeat = Seat.WEST
        )
        val validHand = inst(
            TileType.WAN_4, TileType.WAN_6, // waiting on 5万 -> 夹胡!
            TileType.TONG_2, TileType.TONG_3, TileType.TONG_4,
            TileType.WIND_EAST, TileType.WIND_EAST, TileType.WIND_EAST, // 有叉 + 幺九!
            TileType.WAN_7, TileType.WAN_7
        )
        val player = PlayerState(
            seat = Seat.SOUTH, name = "You", isHuman = true,
            hand = validHand, melds = listOf(chiMeld)
        )
        val eval = FanEvaluator.evaluateWin(
            RuleSetId.DONGBEI_MAHJONG, player, TileType.WAN_5, WinContext(isZiMo = false)
        )
        assertNotNull(eval)
        assertTrue(eval!!.fans.any { it.name.contains("夹胡") })

        // Closed hand (not opened) -> blocked!
        val closedPlayer = PlayerState(
            seat = Seat.SOUTH, name = "You", isHuman = true,
            hand = validHand + chiMeld.tiles
        )
        assertNull(
            FanEvaluator.evaluateWin(
                RuleSetId.DONGBEI_MAHJONG, closedPlayer, TileType.WAN_5, WinContext(isZiMo = false)
            )
        )
    }

    @Test
    fun beijing_zhuoWuKui_andSuHu() {
        val hand = inst(
            TileType.WAN_4, TileType.WAN_6,
            TileType.TIAO_1, TileType.TIAO_2, TileType.TIAO_3,
            TileType.TONG_5, TileType.TONG_6, TileType.TONG_7,
            TileType.WIND_SOUTH, TileType.WIND_SOUTH, TileType.WIND_SOUTH,
            TileType.TONG_2, TileType.TONG_2
        )
        val player = PlayerState(seat = Seat.SOUTH, name = "You", isHuman = true, hand = hand)
        val eval = FanEvaluator.evaluateWin(
            RuleSetId.BEIJING_MAHJONG,
            player,
            TileType.WAN_5,
            WinContext(isZiMo = true, wildcardType = TileType.DRAGON_WHITE)
        )
        assertNotNull(eval)
        assertTrue(eval!!.isPureNoWild)
        assertTrue(eval.fans.any { it.name == "捉五魁" })
        assertTrue(eval.fans.any { it.name.contains("素胡") })
    }

    @Test
    fun guangdong_thirteenOrphans_andHorseHit() {
        val hand = inst(
            TileType.WAN_1, TileType.WAN_9,
            TileType.TIAO_1, TileType.TIAO_9,
            TileType.TONG_1, TileType.TONG_9,
            TileType.WIND_EAST, TileType.WIND_SOUTH, TileType.WIND_WEST, TileType.WIND_NORTH,
            TileType.DRAGON_RED, TileType.DRAGON_GREEN, TileType.DRAGON_WHITE
        )
        val player = PlayerState(seat = Seat.SOUTH, name = "You", isHuman = true, hand = hand)
        val eval = FanEvaluator.evaluateWin(
            RuleSetId.GUANGDONG_TUIDAOHU, player, TileType.DRAGON_RED, WinContext(isZiMo = true)
        )
        assertNotNull(eval)
        assertEquals("十三幺", eval!!.fans.first().name)
    }
}
