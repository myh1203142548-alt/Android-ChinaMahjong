package com.chinamahjong.app.data

import com.chinamahjong.app.model.ActionOption
import com.chinamahjong.app.model.ActionType
import com.chinamahjong.app.model.GamePhase
import com.chinamahjong.app.model.GameTableState
import com.chinamahjong.app.model.KongSettlementRecord
import com.chinamahjong.app.model.Meld
import com.chinamahjong.app.model.MeldType
import com.chinamahjong.app.model.PendingDiscard
import com.chinamahjong.app.model.PlayerState
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.Seat
import com.chinamahjong.app.model.TileInstance
import com.chinamahjong.app.model.TileSuit
import com.chinamahjong.app.model.TileType
import com.chinamahjong.app.model.WinnerRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SavedGameCodecTest {

    private fun sampleSinglePlayerState(
        phase: GamePhase = GamePhase.CLAIM_WINDOW,
        currentTurnSeat: Seat = Seat.EAST,
        southKnocked: Boolean = false,
        eastHuman: Boolean = false
    ): GameTableState {
        val meld = Meld(
            type = MeldType.PONG,
            tiles = listOf(
                TileInstance(40, TileType.TIAO_5),
                TileInstance(41, TileType.TIAO_5),
                TileInstance(42, TileType.TIAO_5)
            ),
            fromSeat = Seat.WEST,
            claimedTile = TileInstance(42, TileType.TIAO_5)
        )
        val players = mapOf(
            Seat.SOUTH to PlayerState(
                seat = Seat.SOUTH,
                name = "你",
                isHuman = true,
                hand = listOf(TileInstance(1, TileType.WAN_2), TileInstance(2, TileType.WAN_3)),
                drawnTile = TileInstance(3, TileType.TONG_5),
                melds = listOf(meld),
                discards = listOf(TileInstance(4, TileType.WAN_9)),
                flowers = listOf(TileInstance(5, TileType.FLOWER_SPRING)),
                voidSuit = TileSuit.TIAO,
                hasKnocked = southKnocked,
                score = 12300
            ),
            Seat.EAST to PlayerState(
                seat = Seat.EAST,
                name = "东家·青竹",
                isHuman = eastHuman,
                hand = listOf(TileInstance(10, TileType.TIAO_1), TileInstance(11, TileType.TIAO_2)),
                discards = listOf(TileInstance(12, TileType.TONG_4)),
                score = 9200
            ),
            Seat.NORTH to PlayerState(
                seat = Seat.NORTH,
                name = "北家·云鹤",
                isHuman = false,
                hand = listOf(TileInstance(20, TileType.WIND_EAST)),
                score = 9500
            ),
            Seat.WEST to PlayerState(
                seat = Seat.WEST,
                name = "西家·玉兰",
                isHuman = false,
                hand = listOf(TileInstance(30, TileType.TONG_8)),
                score = 9000
            )
        )
        val pendingDiscard = PendingDiscard(
            fromSeat = Seat.EAST,
            tile = TileInstance(12, TileType.TONG_4)
        )
        val kongRecord = KongSettlementRecord(
            kongSeat = Seat.SOUTH,
            type = MeldType.CONCEALED_KONG,
            fromSeat = null,
            deltaBySeat = mapOf(Seat.SOUTH to 600, Seat.EAST to -200, Seat.NORTH to -200, Seat.WEST to -200),
            label = "暗杠"
        )
        val winner = WinnerRecord(
            seat = Seat.WEST,
            winOrder = 1,
            isZiMo = true,
            fromSeat = null,
            winningTile = TileInstance(31, TileType.TONG_9),
            handTiles = listOf(TileInstance(30, TileType.TONG_8)),
            melds = emptyList(),
            flowers = emptyList(),
            fans = emptyList(),
            totalFan = 1,
            rawPoints = 100,
            scoreChangeBySeat = mapOf(Seat.WEST to 300, Seat.SOUTH to -100, Seat.EAST to -100, Seat.NORTH to -100)
        )
        return GameTableState(
            ruleSetId = RuleSetId.SICHUAN_XUEZHAN,
            phase = phase,
            roundNumber = 3,
            dealerSeat = Seat.NORTH,
            currentTurnSeat = currentTurnSeat,
            baseStake = 50,
            wall = listOf(TileInstance(80, TileType.WAN_7), TileInstance(81, TileType.TIAO_8)),
            deadWallTailOffset = 2,
            players = players,
            indicatorTile = TileInstance(90, TileType.WIND_NORTH),
            wildcardType = TileType.WIND_EAST,
            pendingDiscard = pendingDiscard,
            claimOptionsBySeat = mapOf(
                Seat.SOUTH to listOf(ActionOption(ActionType.PONG, targetTile = TileInstance(12, TileType.TONG_4))),
                Seat.NORTH to listOf(ActionOption(ActionType.HU, targetTile = TileInstance(12, TileType.TONG_4)))
            ),
            claimResponses = mapOf(
                Seat.NORTH to ActionOption(ActionType.PASS)
            ),
            selfOptions = listOf(ActionOption(ActionType.CONCEALED_KONG, kongTiles = listOf(TileType.WAN_2))),
            lastDiscardSeat = Seat.EAST,
            lastDiscardTileId = 12,
            activeWinners = listOf(winner),
            kongSettlements = listOf(kongRecord),
            turnCounter = 9,
            totalDeckSize = 108
        )
    }

    @Test
    fun encodeAndDecode_preservesFullTableStateAndClaimResponses() {
        val savedAt = 1766999999000L
        val original = SavedGameSnapshot(savedAtMs = savedAt, state = sampleSinglePlayerState())
        val encoded = SavedGameCodec.encode(original)
        assertNotNull(encoded)

        val decoded = SavedGameCodec.decode(encoded)
        assertNotNull(decoded)
        decoded!!

        assertEquals(savedAt, decoded.savedAtMs)
        assertEquals(original.state, decoded.state)
        assertEquals(mapOf(Seat.NORTH to ActionOption(ActionType.PASS)), decoded.state.claimResponses)
    }

    @Test
    fun nonResumableAndCorruptedStates_rejected() {
        assertNull(SavedGameCodec.encode(SavedGameSnapshot(100L, sampleSinglePlayerState(phase = GamePhase.LOBBY))))
        assertNull(SavedGameCodec.encode(SavedGameSnapshot(100L, sampleSinglePlayerState(phase = GamePhase.ROUND_OVER))))
        assertNull(SavedGameCodec.encode(SavedGameSnapshot(100L, sampleSinglePlayerState(eastHuman = true))))

        val validJson = SavedGameCodec.encode(SavedGameSnapshot(100L, sampleSinglePlayerState()))!!
        assertNull(SavedGameCodec.decode(validJson.replace("\"v\":1", "\"v\":99")))
        assertNull(SavedGameCodec.decode("{not-json"))
        assertNull(SavedGameCodec.decode(""))
        assertNull(SavedGameCodec.decode(null))

        val missingSeatState = sampleSinglePlayerState().let { st ->
            st.copy(players = st.players - Seat.WEST)
        }
        assertNull(SavedGameCodec.encode(SavedGameSnapshot(100L, missingSeatState)))
    }

    @Test
    fun phaseDisplayLabel_mapsAllActivePhases() {
        assertEquals("换三张阶段", SavedGameCodec.phaseDisplayLabel(sampleSinglePlayerState(phase = GamePhase.SWAP_THREE)))
        assertEquals("定缺阶段", SavedGameCodec.phaseDisplayLabel(sampleSinglePlayerState(phase = GamePhase.VOID_SUIT)))
        assertEquals("轮到你出牌", SavedGameCodec.phaseDisplayLabel(sampleSinglePlayerState(phase = GamePhase.PLAYER_TURN, currentTurnSeat = Seat.SOUTH)))
        assertEquals("已听牌·自动摸打", SavedGameCodec.phaseDisplayLabel(sampleSinglePlayerState(phase = GamePhase.PLAYER_TURN, currentTurnSeat = Seat.SOUTH, southKnocked = true)))
        assertEquals("东家·青竹思考中", SavedGameCodec.phaseDisplayLabel(sampleSinglePlayerState(phase = GamePhase.PLAYER_TURN, currentTurnSeat = Seat.EAST)))
        assertEquals("可吃/碰/杠/胡", SavedGameCodec.phaseDisplayLabel(sampleSinglePlayerState(phase = GamePhase.CLAIM_WINDOW)))

        val southResponded = sampleSinglePlayerState(phase = GamePhase.CLAIM_WINDOW).copy(
            claimResponses = mapOf(Seat.SOUTH to ActionOption(ActionType.PASS))
        )
        assertEquals("等待结算", SavedGameCodec.phaseDisplayLabel(southResponded))
    }
}
