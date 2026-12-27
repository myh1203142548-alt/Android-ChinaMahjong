package com.chinamahjong.app.network

import com.chinamahjong.app.engine.GameEngine
import com.chinamahjong.app.model.ActionOption
import com.chinamahjong.app.model.ActionType
import com.chinamahjong.app.model.AiDifficulty
import com.chinamahjong.app.model.ChiCombination
import com.chinamahjong.app.model.FanItem
import com.chinamahjong.app.model.GamePhase
import com.chinamahjong.app.model.GameTableState
import com.chinamahjong.app.model.HorseResult
import com.chinamahjong.app.model.KongSettlementRecord
import com.chinamahjong.app.model.Meld
import com.chinamahjong.app.model.MeldType
import com.chinamahjong.app.model.OpeningSpecial
import com.chinamahjong.app.model.PendingDiscard
import com.chinamahjong.app.model.PlayerState
import com.chinamahjong.app.model.RoundSettlement
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.Seat
import com.chinamahjong.app.model.TileInstance
import com.chinamahjong.app.model.TileSuit
import com.chinamahjong.app.model.TileType
import com.chinamahjong.app.model.WinnerRecord
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanMultiplayerTest {

    private fun sampleState(): GameTableState {
        val southHand = listOf(
            TileInstance(1, TileType.WAN_2),
            TileInstance(2, TileType.WAN_3),
            TileInstance(3, TileType.TONG_5)
        )
        val eastHand = listOf(
            TileInstance(10, TileType.TIAO_1),
            TileInstance(11, TileType.TIAO_2),
            TileInstance(12, TileType.DRAGON_RED)
        )
        val northHand = listOf(
            TileInstance(20, TileType.WIND_EAST),
            TileInstance(21, TileType.WIND_SOUTH)
        )
        val westHand = listOf(
            TileInstance(30, TileType.TONG_9),
            TileInstance(31, TileType.WAN_9)
        )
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
        val winningTile = TileInstance(50, TileType.TONG_5)
        val horseTile = TileInstance(51, TileType.WAN_1)
        val kongRecord = KongSettlementRecord(
            kongSeat = Seat.EAST,
            type = MeldType.EXPOSED_KONG,
            fromSeat = Seat.SOUTH,
            deltaBySeat = mapOf(Seat.EAST to 300, Seat.SOUTH to -300, Seat.NORTH to 0, Seat.WEST to 0),
            label = "点杠"
        )
        val winner = WinnerRecord(
            seat = Seat.SOUTH,
            winOrder = 1,
            isZiMo = false,
            fromSeat = Seat.EAST,
            winningTile = winningTile,
            handTiles = southHand,
            melds = listOf(meld),
            flowers = listOf(TileInstance(60, TileType.FLOWER_SPRING)),
            fans = listOf(FanItem("清一色", 4, "全为筒子")),
            totalFan = 4,
            rawPoints = 800,
            scoreChangeBySeat = mapOf(Seat.SOUTH to 800, Seat.EAST to -800, Seat.NORTH to 0, Seat.WEST to 0),
            horseResults = listOf(HorseResult(horseTile, isHit = true, ownerSeat = Seat.SOUTH)),
            isRobKong = true,
            isKongFlower = false,
            isLastTile = true
        )
        val settlement = RoundSettlement(
            ruleSetId = RuleSetId.SICHUAN_XUEZHAN,
            roundNumber = 2,
            isDraw = false,
            drawReason = null,
            winners = listOf(winner),
            kongSettlements = listOf(kongRecord),
            openingSpecials = listOf(OpeningSpecial(Seat.NORTH, "大四喜", 100)),
            endgameAdjustments = listOf("查大叫：西家赔东家200"),
            totalDeltaBySeat = mapOf(Seat.SOUTH to 500, Seat.EAST to -500, Seat.NORTH to 100, Seat.WEST to -100),
            finalScores = mapOf(Seat.SOUTH to 10500, Seat.EAST to 9500, Seat.NORTH to 10100, Seat.WEST to 9900)
        )
        val chiOption = ActionOption(
            type = ActionType.CHI,
            targetTile = TileInstance(70, TileType.WAN_4),
            chiCombinations = listOf(
                ChiCombination(
                    tilesInHand = listOf(TileInstance(1, TileType.WAN_2), TileInstance(2, TileType.WAN_3)),
                    targetTile = TileType.WAN_4,
                    sequenceTypes = listOf(TileType.WAN_2, TileType.WAN_3, TileType.WAN_4)
                )
            ),
            kongTiles = listOf(TileType.TIAO_5),
            knockDiscardCandidates = listOf(TileType.TONG_5),
            label = "吃"
        )
        val players = mapOf(
            Seat.SOUTH to PlayerState(
                seat = Seat.SOUTH,
                name = "房主\"阿明\"",
                isHuman = true,
                hand = southHand,
                drawnTile = TileInstance(4, TileType.TONG_6),
                melds = listOf(meld),
                discards = listOf(TileInstance(5, TileType.WAN_1)),
                flowers = listOf(TileInstance(60, TileType.FLOWER_SPRING)),
                voidSuit = TileSuit.WAN,
                hasKnocked = true,
                hasWon = false,
                winOrder = 0,
                score = 10500,
                lastRoundDelta = 500,
                swapSelection = listOf(1, 2, 3),
                hasSubmittedSwap = true,
                hasSubmittedVoid = true,
                isFirstTurnCycle = false,
                lastActionWasKongDraw = true,
                pendingKongTile = TileInstance(6, TileType.TIAO_5)
            ),
            Seat.EAST to PlayerState(
                seat = Seat.EAST,
                name = "小王",
                isHuman = true,
                hand = eastHand,
                drawnTile = TileInstance(13, TileType.TIAO_3),
                voidSuit = TileSuit.TONG,
                swapSelection = listOf(10, 11, 12),
                score = 9500
            ),
            Seat.NORTH to PlayerState(
                seat = Seat.NORTH,
                name = "北家",
                isHuman = true,
                hand = northHand,
                score = 10100
            ),
            Seat.WEST to PlayerState(
                seat = Seat.WEST,
                name = "西家·玉兰",
                isHuman = false,
                hand = westHand,
                score = 9900
            )
        )
        return GameTableState(
            ruleSetId = RuleSetId.BEIJING_MAHJONG,
            phase = GamePhase.CLAIM_WINDOW,
            roundNumber = 2,
            dealerSeat = Seat.EAST,
            currentTurnSeat = Seat.EAST,
            baseStake = 100,
            wall = listOf(
                TileInstance(80, TileType.WAN_7),
                TileInstance(81, TileType.TIAO_8),
                TileInstance(82, TileType.DRAGON_GREEN)
            ),
            deadWallTailOffset = 4,
            players = players,
            indicatorTile = TileInstance(90, TileType.WIND_NORTH),
            wildcardType = TileType.WIND_EAST,
            swapDirectionLabel = "对家换三张",
            swapDirectionOffset = 2,
            pendingDiscard = PendingDiscard(
                fromSeat = Seat.SOUTH,
                tile = TileInstance(70, TileType.WAN_4),
                fromKong = true,
                isRobKong = true,
                addedKongMeldIndex = 0
            ),
            claimOptionsBySeat = mapOf(
                Seat.EAST to listOf(chiOption),
                Seat.NORTH to listOf(ActionOption(ActionType.PONG, targetTile = TileInstance(70, TileType.WAN_4)))
            ),
            selfOptions = listOf(ActionOption(ActionType.CONCEALED_KONG, kongTiles = listOf(TileType.TIAO_1))),
            lastDiscardSeat = Seat.SOUTH,
            lastDiscardTileId = 70,
            activeWinners = listOf(winner),
            kongSettlements = listOf(kongRecord),
            openingSpecials = listOf(OpeningSpecial(Seat.NORTH, "大四喜", 100)),
            settlement = settlement,
            turnCounter = 12,
            totalDeckSize = 136
        )
    }

    @Test
    fun protocolRoundTrip_gameStateAndSettlement_preserved() {
        val originalState = sampleState()
        val sync = LanMessage.GameStateSync(
            state = originalState,
            bannerSeat = Seat.EAST,
            bannerText = "杠上开花",
            bannerHighlight = true,
            spotlightSeat = Seat.SOUTH,
            spotlightTile = TileInstance(70, TileType.WAN_4),
            soundHint = "hu"
        )
        val encoded = LanProtocol.encode(sync)
        val decoded = LanProtocol.decode(encoded) as? LanMessage.GameStateSync
        assertNotNull(decoded)
        decoded!!

        assertEquals(Seat.EAST, decoded.bannerSeat)
        assertEquals("杠上开花", decoded.bannerText)
        assertTrue(decoded.bannerHighlight)
        assertEquals(Seat.SOUTH, decoded.spotlightSeat)
        assertEquals(TileInstance(70, TileType.WAN_4), decoded.spotlightTile)
        assertEquals("hu", decoded.soundHint)

        val st = decoded.state
        assertEquals(originalState.ruleSetId, st.ruleSetId)
        assertEquals(originalState.phase, st.phase)
        assertEquals(originalState.roundNumber, st.roundNumber)
        assertEquals(originalState.dealerSeat, st.dealerSeat)
        assertEquals(originalState.currentTurnSeat, st.currentTurnSeat)
        assertEquals(originalState.baseStake, st.baseStake)
        assertEquals(originalState.wall, st.wall)
        assertEquals(originalState.deadWallTailOffset, st.deadWallTailOffset)
        assertEquals(originalState.indicatorTile, st.indicatorTile)
        assertEquals(originalState.wildcardType, st.wildcardType)
        assertEquals(originalState.swapDirectionLabel, st.swapDirectionLabel)
        assertEquals(originalState.swapDirectionOffset, st.swapDirectionOffset)
        assertEquals(originalState.pendingDiscard, st.pendingDiscard)
        assertEquals(originalState.claimOptionsBySeat, st.claimOptionsBySeat)
        assertEquals(originalState.selfOptions, st.selfOptions)
        assertEquals(originalState.lastDiscardSeat, st.lastDiscardSeat)
        assertEquals(originalState.lastDiscardTileId, st.lastDiscardTileId)
        assertEquals(originalState.activeWinners, st.activeWinners)
        assertEquals(originalState.kongSettlements, st.kongSettlements)
        assertEquals(originalState.openingSpecials, st.openingSpecials)
        assertEquals(originalState.settlement, st.settlement)
        assertEquals(originalState.turnCounter, st.turnCounter)
        assertEquals(originalState.totalDeckSize, st.totalDeckSize)
        assertEquals(originalState.players, st.players)

        // Discovery beacon round-trip
        val beacon = DiscoveryPacket.RoomBeacon(
            roomName = "川麻\n三人局",
            hostName = "阿明",
            ruleSetId = RuleSetId.SICHUAN_XUEZHAN,
            humanCount = 2,
            maxPlayers = 4,
            tcpPort = 28688,
            inGame = false
        )
        val decodedBeacon = LanProtocol.decodeDiscovery(LanProtocol.encodeDiscovery(beacon))
        assertEquals(beacon, decodedBeacon)
    }

    @Test
    fun stateRedactor_hidesOtherHandsAndWall_preservesCounts() {
        val original = sampleState()
        val redactedEast = StateRedactor.redactForSeat(original, Seat.EAST)

        // Target seat (EAST) keeps real hand, drawn tile, swapSelection, claim options, and selfOptions (turn == EAST)
        assertEquals(original.player(Seat.EAST), redactedEast.player(Seat.EAST))
        assertEquals(setOf(Seat.EAST), redactedEast.claimOptionsBySeat.keys)
        assertEquals(original.claimOptionsBySeat[Seat.EAST], redactedEast.claimOptionsBySeat[Seat.EAST])
        assertEquals(original.selfOptions, redactedEast.selfOptions)
        assertTrue(redactedEast.claimResponses.isEmpty())

        // Wall keeps exact count but masks tile IDs and types
        assertEquals(original.wall.size, redactedEast.wall.size)
        assertTrue(redactedEast.wall.all { it.id < 0 && it.type == TileType.WAN_1 })

        // Other seats keep exact hand/drawn counts and public info, but concealed tiles & swapSelection are hidden
        for (seat in listOf(Seat.SOUTH, Seat.NORTH, Seat.WEST)) {
            val origP = original.player(seat)
            val redP = redactedEast.player(seat)
            assertEquals(origP.hand.size, redP.hand.size)
            assertTrue(redP.hand.all { it.id < 0 && it.type == TileType.WAN_1 })
            assertEquals(origP.drawnTile != null, redP.drawnTile != null)
            if (redP.drawnTile != null) {
                assertTrue(redP.drawnTile!!.id < 0 && redP.drawnTile!!.type == TileType.WAN_1)
            }
            assertTrue(redP.swapSelection.isEmpty())
            assertEquals(origP.melds, redP.melds)
            assertEquals(origP.discards, redP.discards)
            assertEquals(origP.flowers, redP.flowers)
            assertEquals(origP.score, redP.score)
        }

        // Non-turn seat (SOUTH) must have selfOptions cleared
        val redactedSouth = StateRedactor.redactForSeat(original, Seat.SOUTH)
        assertTrue(redactedSouth.selfOptions.isEmpty())
        assertTrue(redactedSouth.claimOptionsBySeat.isEmpty())

        // Once EAST has already responded in claimResponses, claimOptionsBySeat must be hidden for EAST
        val eastResponded = original.copy(claimResponses = mapOf(Seat.EAST to ActionOption(ActionType.PASS)))
        val redactedEastAfterClaim = StateRedactor.redactForSeat(eastResponded, Seat.EAST)
        assertTrue(redactedEastAfterClaim.claimOptionsBySeat.isEmpty())
    }

    @Test
    fun submitClaimResponse_ignoresDuplicateSubmissionFromSameSeat() {
        val state = sampleState()
        val firstPass = ActionOption(ActionType.PASS)
        val afterFirst = GameEngine.submitClaimResponse(state, Seat.EAST, firstPass)
        assertEquals(firstPass, afterFirst.claimResponses[Seat.EAST])
        assertEquals(GamePhase.CLAIM_WINDOW, afterFirst.phase)

        val duplicatePong = ActionOption(ActionType.PONG, targetTile = TileInstance(70, TileType.WAN_4))
        val afterDuplicate = GameEngine.submitClaimResponse(afterFirst, Seat.EAST, duplicatePong)
        assertTrue(afterDuplicate === afterFirst)
        assertEquals(firstPass, afterDuplicate.claimResponses[Seat.EAST])
    }

    @Test
    fun tcpHostAndTwoClients_joinBroadcastAndExchangeActions() = runBlocking {
        val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val welcomeEast = CompletableDeferred<LanMessage.Welcome>()
        val welcomeNorth = CompletableDeferred<LanMessage.Welcome>()
        val hostSeesThreeHumans = CompletableDeferred<LanRoomSnapshot>()
        val syncEast = CompletableDeferred<LanMessage.GameStateSync>()
        val syncNorth = CompletableDeferred<LanMessage.GameStateSync>()
        val hostReceivedDiscard = CompletableDeferred<Pair<Seat, LanMessage.Discard>>()
        val hostSawEastDisconnect = CompletableDeferred<Pair<Seat, String>>()

        val server = LanHostServer(
            scope = ioScope,
            roomName = "测试房",
            hostNickname = "房主",
            ruleSetId = RuleSetId.GUANGDONG_TUIDAOHU,
            baseStakeMultiplier = 1,
            aiDifficulty = AiDifficulty.STANDARD,
            hostIp = "127.0.0.1",
            port = 0,
            onRoomChanged = { snap ->
                if (snap.humanCount == 3 && !hostSeesThreeHumans.isCompleted) {
                    hostSeesThreeHumans.complete(snap)
                }
            },
            onClientMessage = { seat, msg ->
                if (msg is LanMessage.Discard && !hostReceivedDiscard.isCompleted) {
                    hostReceivedDiscard.complete(seat to msg)
                }
            },
            onClientDisconnected = { seat, nickname ->
                if (seat == Seat.EAST && !hostSawEastDisconnect.isCompleted) {
                    hostSawEastDisconnect.complete(seat to nickname)
                }
            }
        )

        val clientEast = LanClient(
            scope = ioScope,
            onMessage = { msg ->
                when (msg) {
                    is LanMessage.Welcome -> welcomeEast.complete(msg)
                    is LanMessage.GameStateSync -> syncEast.complete(msg)
                    else -> Unit
                }
            },
            onDisconnected = {}
        )

        val clientNorth = LanClient(
            scope = ioScope,
            onMessage = { msg ->
                when (msg) {
                    is LanMessage.Welcome -> welcomeNorth.complete(msg)
                    is LanMessage.GameStateSync -> syncNorth.complete(msg)
                    else -> Unit
                }
            },
            onDisconnected = {}
        )

        try {
            val portResult = server.start()
            assertTrue("Server failed to start: ${portResult.exceptionOrNull()}", portResult.isSuccess)
            val boundPort = portResult.getOrThrow()
            assertTrue(boundPort > 0)

            // Connect first client -> EAST
            clientEast.connect("127.0.0.1", boundPort, "东家玩家")
            val wEast = withTimeout(5000) { welcomeEast.await() }
            assertEquals(Seat.EAST, wEast.assignedSeat)
            assertEquals(2, wEast.room.humanCount)

            // Connect second client -> NORTH
            clientNorth.connect("127.0.0.1", boundPort, "北家玩家")
            val wNorth = withTimeout(5000) { welcomeNorth.await() }
            assertEquals(Seat.NORTH, wNorth.assignedSeat)
            assertEquals(3, wNorth.room.humanCount)

            val snap3 = withTimeout(5000) { hostSeesThreeHumans.await() }
            assertEquals(setOf(Seat.SOUTH, Seat.EAST, Seat.NORTH), server.connectedHumanSeats())
            assertEquals("东家玩家", snap3.slots.first { it.seat == Seat.EAST }.nickname)
            assertEquals("北家玩家", snap3.slots.first { it.seat == Seat.NORTH }.nickname)

            // Broadcast redacted state
            val state = sampleState()
            server.setInGame(true)
            server.broadcastGameState(state, soundHint = "deal")

            val sEast = withTimeout(5000) { syncEast.await() }
            val sNorth = withTimeout(5000) { syncNorth.await() }
            assertEquals("deal", sEast.soundHint)
            assertEquals(state.player(Seat.EAST).hand, sEast.state.player(Seat.EAST).hand)
            assertTrue(sEast.state.player(Seat.SOUTH).hand.all { it.id < 0 })
            assertTrue(sEast.state.player(Seat.NORTH).hand.all { it.id < 0 })
            assertTrue(sEast.state.wall.all { it.id < 0 })

            assertEquals(state.player(Seat.NORTH).hand, sNorth.state.player(Seat.NORTH).hand)
            assertTrue(sNorth.state.player(Seat.EAST).hand.all { it.id < 0 })
            assertTrue(sNorth.state.player(Seat.SOUTH).hand.all { it.id < 0 })
            assertTrue(sNorth.state.wall.all { it.id < 0 })

            // Send action from EAST to Host
            clientEast.send(LanMessage.Discard(tileId = 10, declareKnock = true))
            val (fromSeat, discardMsg) = withTimeout(5000) { hostReceivedDiscard.await() }
            assertEquals(Seat.EAST, fromSeat)
            assertEquals(10, discardMsg.tileId)
            assertTrue(discardMsg.declareKnock)

            // Disconnect EAST cleanly and verify host disconnect callback
            clientEast.disconnect(sendLeave = true)
            val (discSeat, discName) = withTimeout(5000) { hostSawEastDisconnect.await() }
            assertEquals(Seat.EAST, discSeat)
            assertEquals("东家玩家", discName)
            assertNull(server.customNames()[Seat.EAST])
        } finally {
            clientEast.disconnect(sendLeave = false)
            clientNorth.disconnect(sendLeave = false)
            server.stop()
            ioScope.cancel()
        }
    }
}
