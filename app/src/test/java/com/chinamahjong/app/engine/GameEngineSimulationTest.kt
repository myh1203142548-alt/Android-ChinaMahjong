package com.chinamahjong.app.engine

import com.chinamahjong.app.model.ActionOption
import com.chinamahjong.app.model.ActionType
import com.chinamahjong.app.model.AiDifficulty
import com.chinamahjong.app.model.GamePhase
import com.chinamahjong.app.model.GameTableState
import com.chinamahjong.app.model.RuleCatalog
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.Seat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineSimulationTest {

    @Test
    fun allEightRulesets_completeFiveFullAiRoundsEach_withoutDeadlockOrTileLeak() {
        for (ruleId in RuleSetId.entries) {
            val expectedTotalTiles = RuleCatalog.get(ruleId).deckSize
            for (seedIdx in 0 until 5) {
                val seed = ruleId.ordinal * 1000L + seedIdx + 42L
                var state = GameEngine.startNewRound(
                    ruleSetId = ruleId,
                    dealerSeat = Seat.fromIndex(seedIdx),
                    roundNumber = seedIdx + 1,
                    seed = seed
                )
                assertTileConservation(state, expectedTotalTiles)

                var guard = 0
                while (state.phase != GamePhase.ROUND_OVER && guard < 400) {
                    guard++
                    state = stepSimulation(state)
                    assertTileConservation(state, expectedTotalTiles)
                }

                assertEquals(
                    "Failed to finish in $ruleId seed=$seed (stuck in ${state.phase})",
                    GamePhase.ROUND_OVER,
                    state.phase
                )
                val settlement = state.settlement
                assertNotNull("Missing settlement for $ruleId", settlement)

                val sumDelta = settlement!!.totalDeltaBySeat.values.sum()
                assertEquals("Zero-sum score check failed in $ruleId", 0, sumDelta)
                val sumFinal = settlement.finalScores.values.sum()
                assertEquals("Total chip conservation failed in $ruleId", 40000, sumFinal)
            }
        }
    }

    private fun stepSimulation(state: GameTableState): GameTableState {
        return when (state.phase) {
            GamePhase.SWAP_THREE -> {
                var next = state
                for (seat in Seat.entries) {
                    if (!next.player(seat).hasSubmittedSwap) {
                        val ids = MahjongAI.chooseSwapThree(next.player(seat).allConcealedTiles)
                        next = GameEngine.submitSwapThree(next, seat, ids)
                    }
                }
                next
            }
            GamePhase.VOID_SUIT -> {
                var next = state
                for (seat in Seat.entries) {
                    if (!next.player(seat).hasSubmittedVoid) {
                        val suit = MahjongAI.chooseVoidSuit(next.player(seat).allConcealedTiles)
                        next = GameEngine.submitVoidSuit(next, seat, suit)
                    }
                }
                next
            }
            GamePhase.PLAYER_TURN -> {
                val seat = state.currentTurnSeat
                val selfChoice = MahjongAI.chooseSelfAction(
                    state, seat, state.selfOptions, AiDifficulty.STANDARD
                )
                if (selfChoice != null) {
                    GameEngine.performSelfAction(state, seat, selfChoice)
                } else {
                    val discard = MahjongAI.chooseDiscard(state, seat, AiDifficulty.STANDARD)
                    val knock = MahjongAI.shouldKnock(state, seat, discard, AiDifficulty.STANDARD)
                    GameEngine.discardTile(state, seat, discard.id, declareKnock = knock)
                }
            }
            GamePhase.CLAIM_WINDOW, GamePhase.ROB_KONG_WINDOW -> {
                var next = state
                for ((seat, opts) in state.claimOptionsBySeat) {
                    if (seat !in next.claimResponses) {
                        val pick = if (state.phase == GamePhase.ROB_KONG_WINDOW) {
                            opts.firstOrNull { it.type == ActionType.HU } ?: ActionOption(ActionType.PASS)
                        } else {
                            MahjongAI.chooseClaim(next, seat, opts, AiDifficulty.STANDARD)
                        }
                        next = GameEngine.submitClaimResponse(next, seat, pick)
                    }
                }
                next
            }
            GamePhase.LOBBY, GamePhase.ROUND_OVER -> state
        }
    }

    private fun assertTileConservation(state: GameTableState, expectedTotal: Int) {
        val wallCount = state.wall.size
        val indicatorCount = if (state.indicatorTile != null) 1 else 0
        val wonTilesCount = state.activeWinners.map { it.winningTile.id }.distinct().size
        var playerTiles = 0
        for (seat in Seat.entries) {
            val p = state.player(seat)
            playerTiles += p.hand.size
            playerTiles += if (p.drawnTile != null) 1 else 0
            playerTiles += p.melds.sumOf { it.tiles.size }
            playerTiles += p.discards.size
            playerTiles += p.flowers.size
        }
        val total = wallCount + indicatorCount + wonTilesCount + playerTiles
        assertTrue(
            "Tile count mismatch in ${state.ruleSetId} phase=${state.phase}: got $total, expected $expectedTotal",
            total == expectedTotal
        )
    }
}
