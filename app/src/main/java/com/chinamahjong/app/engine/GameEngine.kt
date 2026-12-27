package com.chinamahjong.app.engine

import com.chinamahjong.app.model.ActionOption
import com.chinamahjong.app.model.ActionType
import com.chinamahjong.app.model.ChiCombination
import com.chinamahjong.app.model.GamePhase
import com.chinamahjong.app.model.GameTableState
import com.chinamahjong.app.model.KongSettlementRecord
import com.chinamahjong.app.model.Meld
import com.chinamahjong.app.model.MeldType
import com.chinamahjong.app.model.PendingDiscard
import com.chinamahjong.app.model.PlayerState
import com.chinamahjong.app.model.RoundSettlement
import com.chinamahjong.app.model.RuleCatalog
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.Seat
import com.chinamahjong.app.model.TileInstance
import com.chinamahjong.app.model.TileSuit
import com.chinamahjong.app.model.TileType
import com.chinamahjong.app.model.WinnerRecord
import com.chinamahjong.app.model.sortedHand
import kotlin.random.Random

object GameEngine {

    fun startNewRound(
        ruleSetId: RuleSetId,
        dealerSeat: Seat = Seat.SOUTH,
        roundNumber: Int = 1,
        baseStake: Int? = null,
        scoresBySeat: Map<Seat, Int> = Seat.entries.associateWith { 10000 },
        seed: Long? = null,
        humanSeats: Set<Seat> = setOf(Seat.SOUTH),
        customNames: Map<Seat, String> = emptyMap()
    ): GameTableState {
        val ruleInfo = RuleCatalog.get(ruleSetId)
        val effectiveStake = baseStake ?: ruleInfo.baseScoreDefault
        val deck = DeckBuilder.buildDeck(ruleSetId, seed).toMutableList()

        // Beijing 混儿 flips 1 indicator from deck tail first
        var indicatorTile: TileInstance? = null
        if (ruleSetId == RuleSetId.BEIJING_MAHJONG && deck.isNotEmpty()) {
            indicatorTile = deck.removeAt(deck.lastIndex)
        }
        val wildcardType = DeckBuilder.determineWildcardType(ruleSetId, indicatorTile?.type)

        val handsBySeat = Seat.entries.associateWith { mutableListOf<TileInstance>() }
        repeat(13) {
            for (i in 0..3) {
                val s = Seat.fromIndex(dealerSeat.index + i)
                handsBySeat.getValue(s).add(deck.removeAt(0))
            }
        }
        val dealerDrawn = deck.removeAt(0)

        val players = mutableMapOf<Seat, PlayerState>()
        val seatNames = mapOf(
            Seat.SOUTH to "你",
            Seat.EAST to "东家·青竹",
            Seat.NORTH to "北家·云鹤",
            Seat.WEST to "西家·玉兰"
        )
        for (seat in Seat.entries) {
            players[seat] = PlayerState(
                seat = seat,
                name = customNames[seat] ?: seatNames.getValue(seat),
                isHuman = seat in humanSeats,
                hand = handsBySeat.getValue(seat),
                drawnTile = if (seat == dealerSeat) dealerDrawn else null,
                score = scoresBySeat[seat] ?: 10000
            )
        }

        // Auto-replace flowers for Guobiao / Shanghai
        if (ruleInfo.usesFlowers) {
            replaceInitialFlowers(players, deck)
        }

        // Sort initial hands
        for (seat in Seat.entries) {
            val p = players.getValue(seat)
            players[seat] = p.copy(hand = p.hand.sortedHand(wildcardType, p.voidSuit))
        }

        // Changsha opening specials
        val openingSpecials = if (ruleSetId == RuleSetId.CHANGSHA_MAHJONG) {
            val specials = ChangshaOpeningChecker.checkOpeningSpecials(players, effectiveStake)
            for (sp in specials) {
                for (s in Seat.entries) {
                    val cur = players.getValue(s)
                    val delta = if (s == sp.seat) sp.bonusPoints * 3 else -sp.bonusPoints
                    players[s] = cur.copy(
                        score = cur.score + delta,
                        lastRoundDelta = cur.lastRoundDelta + delta
                    )
                }
            }
            specials
        } else {
            emptyList()
        }

        val initialState = GameTableState(
            ruleSetId = ruleSetId,
            phase = if (ruleInfo.usesSwapThree) GamePhase.SWAP_THREE else GamePhase.PLAYER_TURN,
            roundNumber = roundNumber,
            dealerSeat = dealerSeat,
            currentTurnSeat = dealerSeat,
            baseStake = effectiveStake,
            wall = deck,
            players = players,
            indicatorTile = indicatorTile,
            wildcardType = wildcardType,
            openingSpecials = openingSpecials,
            totalDeckSize = ruleInfo.deckSize
        )

        if (ruleInfo.usesSwapThree) {
            val rng = if (seed != null) Random(seed + 17) else Random.Default
            val dirs = listOf(1 to "顺时针换三张", 3 to "逆时针换三张", 2 to "对家换三张")
            val (offset, label) = dirs[rng.nextInt(dirs.size)]
            return initialState.copy(
                swapDirectionOffset = offset,
                swapDirectionLabel = label
            )
        }

        return initialState.copy(
            selfOptions = computeSelfOptions(initialState, dealerSeat)
        )
    }

    private fun replaceInitialFlowers(
        players: MutableMap<Seat, PlayerState>,
        deck: MutableList<TileInstance>
    ) {
        var replacedAny: Boolean
        do {
            replacedAny = false
            for (seat in Seat.entries) {
                val p = players.getValue(seat)
                val newHand = mutableListOf<TileInstance>()
                val newFlowers = p.flowers.toMutableList()
                var newDrawn = p.drawnTile

                for (tile in p.hand) {
                    if (tile.type.isFlower) {
                        newFlowers.add(tile)
                        if (deck.isNotEmpty()) {
                            newHand.add(deck.removeAt(deck.lastIndex))
                        }
                        replacedAny = true
                    } else {
                        newHand.add(tile)
                    }
                }
                if (newDrawn != null && newDrawn.type.isFlower) {
                    newFlowers.add(newDrawn)
                    newDrawn = if (deck.isNotEmpty()) deck.removeAt(deck.lastIndex) else null
                    replacedAny = true
                }
                players[seat] = p.copy(hand = newHand, drawnTile = newDrawn, flowers = newFlowers)
            }
        } while (replacedAny && deck.isNotEmpty())
    }

    fun submitSwapThree(
        state: GameTableState,
        seat: Seat,
        tileIds: List<Int>
    ): GameTableState {
        if (state.phase != GamePhase.SWAP_THREE) return state
        val player = state.player(seat)
        if (player.hasSubmittedSwap || tileIds.size != 3) return state

        val allConcealed = player.allConcealedTiles
        val chosen = tileIds.mapNotNull { id -> allConcealed.firstOrNull { it.id == id } }
        if (chosen.size != 3 || chosen.map { it.type.suit }.toSet().size != 1) return state

        val updatedPlayers = state.players.toMutableMap()
        updatedPlayers[seat] = player.copy(
            swapSelection = tileIds,
            hasSubmittedSwap = true
        )
        var nextState = state.copy(players = updatedPlayers)

        if (Seat.entries.all { nextState.player(it).hasSubmittedSwap }) {
            nextState = executeSwapThree(nextState)
        }
        return nextState
    }

    private fun executeSwapThree(state: GameTableState): GameTableState {
        val outgoing = mutableMapOf<Seat, List<TileInstance>>()
        val remaining = mutableMapOf<Seat, List<TileInstance>>()

        for (seat in Seat.entries) {
            val p = state.player(seat)
            val selSet = p.swapSelection.toSet()
            val all = p.allConcealedTiles
            outgoing[seat] = all.filter { it.id in selSet }
            remaining[seat] = all.filterNot { it.id in selSet }
        }

        val updated = state.players.toMutableMap()
        for (seat in Seat.entries) {
            val sender = Seat.fromIndex(seat.index - state.swapDirectionOffset)
            val combined = (remaining.getValue(seat) + outgoing.getValue(sender))
                .sortedHand(state.wildcardType, null)
            val p = state.player(seat)
            val newHand: List<TileInstance>
            val newDrawn: TileInstance?
            if (seat == state.dealerSeat && combined.size == 14) {
                newHand = combined.dropLast(1)
                newDrawn = combined.last()
            } else {
                newHand = combined
                newDrawn = null
            }
            updated[seat] = p.copy(
                hand = newHand,
                drawnTile = newDrawn,
                swapSelection = emptyList()
            )
        }
        return state.copy(
            phase = GamePhase.VOID_SUIT,
            players = updated
        )
    }

    fun submitVoidSuit(
        state: GameTableState,
        seat: Seat,
        suit: TileSuit
    ): GameTableState {
        if (state.phase != GamePhase.VOID_SUIT || !suit.isNumericSuit) return state
        val player = state.player(seat)
        if (player.hasSubmittedVoid) return state

        val updated = state.players.toMutableMap()
        updated[seat] = player.copy(
            voidSuit = suit,
            hasSubmittedVoid = true,
            hand = player.hand.sortedHand(state.wildcardType, suit)
        )
        val next = state.copy(players = updated)
        if (Seat.entries.all { next.player(it).hasSubmittedVoid }) {
            return next.copy(
                phase = GamePhase.PLAYER_TURN,
                currentTurnSeat = state.dealerSeat,
                selfOptions = computeSelfOptions(next, state.dealerSeat)
            )
        }
        return next
    }

    fun discardTile(
        state: GameTableState,
        seat: Seat,
        tileId: Int,
        declareKnock: Boolean = false
    ): GameTableState {
        if (state.phase != GamePhase.PLAYER_TURN || state.currentTurnSeat != seat) return state
        val player = state.player(seat)
        if (player.hasWon) return state

        val allConcealed = player.allConcealedTiles
        val target = allConcealed.firstOrNull { it.id == tileId } ?: return state

        if (declareKnock) {
            val canKnockRule = state.ruleSetId == RuleSetId.SHANGHAI_QIAOMA ||
                state.ruleSetId == RuleSetId.BEIJING_MAHJONG
            if (!canKnockRule || player.hasKnocked) return state
            val tempHand = allConcealed.toMutableList().apply { remove(target) }
            val tempPlayer = player.copy(hand = tempHand, drawnTile = null)
            val tempState = state.copy(players = state.players + (seat to tempPlayer))
            if (TingCalculator.getWaitingTiles(tempState, seat, ignoreKnockRequirement = true).isEmpty()) {
                return state
            }
        }

        val wasKongDraw = player.lastActionWasKongDraw
        val nextHand = allConcealed.toMutableList().apply { remove(target) }
            .sortedHand(state.wildcardType, player.voidSuit)
        val updatedPlayer = player.copy(
            hand = nextHand,
            drawnTile = null,
            discards = player.discards + target,
            hasKnocked = player.hasKnocked || declareKnock,
            isFirstTurnCycle = false,
            lastActionWasKongDraw = false
        )

        val updatedPlayers = state.players.toMutableMap().apply { put(seat, updatedPlayer) }
        val postDiscardState = state.copy(
            players = updatedPlayers,
            selfOptions = emptyList(),
            lastDiscardSeat = seat,
            lastDiscardTileId = target.id,
            turnCounter = state.turnCounter + 1
        )

        val claimMap = collectClaimOptions(postDiscardState, seat, target, wasKongDraw)
        return if (claimMap.isEmpty()) {
            advanceToNextTurnDraw(postDiscardState, seat)
        } else {
            postDiscardState.copy(
                phase = GamePhase.CLAIM_WINDOW,
                pendingDiscard = PendingDiscard(
                    fromSeat = seat,
                    tile = target,
                    fromKong = wasKongDraw
                ),
                claimOptionsBySeat = claimMap,
                claimResponses = emptyMap()
            )
        }
    }

    fun performSelfAction(
        state: GameTableState,
        seat: Seat,
        option: ActionOption
    ): GameTableState {
        if (state.phase != GamePhase.PLAYER_TURN || state.currentTurnSeat != seat) return state
        val player = state.player(seat)

        return when (option.type) {
            ActionType.HU -> resolveSelfWin(state, seat)
            ActionType.CONCEALED_KONG -> {
                val kongType = option.kongTiles.firstOrNull() ?: return state
                val matching = player.allConcealedTiles.filter { it.type == kongType }
                if (matching.size < 4) return state

                val remaining = player.allConcealedTiles.filterNot { it.type == kongType }
                    .sortedHand(state.wildcardType, player.voidSuit)
                val newMeld = Meld(MeldType.CONCEALED_KONG, matching.take(4))
                val updatedPlayer = player.copy(
                    hand = remaining,
                    drawnTile = null,
                    melds = player.melds + newMeld,
                    isFirstTurnCycle = false
                )
                val updatedPlayers = state.players.toMutableMap().apply { put(seat, updatedPlayer) }
                val afterKong = applyImmediateKongSettlement(
                    state.copy(players = updatedPlayers, selfOptions = emptyList()),
                    kongSeat = seat,
                    meldType = MeldType.CONCEALED_KONG,
                    fromSeat = null
                )
                drawTileForSeat(afterKong, seat, fromKong = true)
            }
            ActionType.ADDED_KONG -> {
                val kongType = option.kongTiles.firstOrNull() ?: return state
                val tileInHand = player.allConcealedTiles.firstOrNull { it.type == kongType } ?: return state
                val meldIdx = player.melds.indexOfFirst { it.type == MeldType.PONG && it.primaryType == kongType }
                if (meldIdx < 0) return state

                // Check for 抢杠胡!
                val robClaims = collectRobKongClaims(state, seat, tileInHand)
                val remaining = player.allConcealedTiles.toMutableList().apply { remove(tileInHand) }
                    .sortedHand(state.wildcardType, player.voidSuit)
                val updatedMelds = player.melds.toMutableList()
                val oldMeld = updatedMelds[meldIdx]
                updatedMelds[meldIdx] = oldMeld.copy(
                    type = MeldType.ADDED_KONG,
                    tiles = oldMeld.tiles + tileInHand
                )
                val updatedPlayer = player.copy(
                    hand = remaining,
                    drawnTile = null,
                    melds = updatedMelds,
                    isFirstTurnCycle = false
                )
                val updatedPlayers = state.players.toMutableMap().apply { put(seat, updatedPlayer) }
                val intermediate = state.copy(players = updatedPlayers, selfOptions = emptyList())

                if (robClaims.isNotEmpty()) {
                    intermediate.copy(
                        phase = GamePhase.ROB_KONG_WINDOW,
                        pendingDiscard = PendingDiscard(
                            fromSeat = seat,
                            tile = tileInHand,
                            isRobKong = true,
                            addedKongMeldIndex = meldIdx
                        ),
                        claimOptionsBySeat = robClaims,
                        claimResponses = emptyMap()
                    )
                } else {
                    val afterKong = applyImmediateKongSettlement(
                        intermediate,
                        kongSeat = seat,
                        meldType = MeldType.ADDED_KONG,
                        fromSeat = null
                    )
                    drawTileForSeat(afterKong, seat, fromKong = true)
                }
            }
            else -> state
        }
    }

    fun submitClaimResponse(
        state: GameTableState,
        seat: Seat,
        option: ActionOption
    ): GameTableState {
        if (state.phase != GamePhase.CLAIM_WINDOW && state.phase != GamePhase.ROB_KONG_WINDOW) return state
        if (seat !in state.claimOptionsBySeat) return state
        if (seat in state.claimResponses) return state

        val updatedResponses = state.claimResponses + (seat to option)
        val next = state.copy(claimResponses = updatedResponses)
        if (updatedResponses.size < state.claimOptionsBySeat.size) {
            return next
        }
        return resolveClaimResponses(next)
    }

    private fun resolveClaimResponses(state: GameTableState): GameTableState {
        val pending = state.pendingDiscard ?: return state
        val orderedSeats = (1..3).map { Seat.fromIndex(pending.fromSeat.index + it) }
            .filter { it in state.claimResponses }

        // 1. HU has highest priority
        val huSeats = orderedSeats.filter { state.claimResponses[it]?.type == ActionType.HU }
        if (huSeats.isNotEmpty()) {
            val winnersToProcess = if (state.ruleSetId == RuleSetId.SICHUAN_XUEZHAN) {
                huSeats
            } else {
                listOf(huSeats.first())
            }
            return resolveDiscardWins(state, pending, winnersToProcess)
        }

        // If ROB_KONG_WINDOW and everyone passed, finalize the Added Kong!
        if (state.phase == GamePhase.ROB_KONG_WINDOW) {
            val afterKong = applyImmediateKongSettlement(
                state.copy(
                    pendingDiscard = null,
                    claimOptionsBySeat = emptyMap(),
                    claimResponses = emptyMap()
                ),
                kongSeat = pending.fromSeat,
                meldType = MeldType.ADDED_KONG,
                fromSeat = null
            )
            return drawTileForSeat(afterKong, pending.fromSeat, fromKong = true)
        }

        // 2. EXPOSED_KONG
        val kongSeat = orderedSeats.firstOrNull { state.claimResponses[it]?.type == ActionType.EXPOSED_KONG }
        if (kongSeat != null) {
            val claimer = state.player(kongSeat)
            val discarder = state.player(pending.fromSeat)
            val matching = claimer.hand.filter { it.type == pending.tile.type }.take(3)
            val newHand = claimer.hand.toMutableList().apply { removeAll(matching.toSet()) }
                .sortedHand(state.wildcardType, claimer.voidSuit)
            val newMeld = Meld(
                type = MeldType.EXPOSED_KONG,
                tiles = matching + pending.tile,
                fromSeat = pending.fromSeat,
                claimedTile = pending.tile
            )
            val updatedPlayers = state.players.toMutableMap()
            updatedPlayers[pending.fromSeat] = discarder.copy(discards = discarder.discards.dropLast(1))
            updatedPlayers[kongSeat] = claimer.copy(
                hand = newHand,
                melds = claimer.melds + newMeld,
                isFirstTurnCycle = false
            )
            val cleared = state.copy(
                players = updatedPlayers,
                pendingDiscard = null,
                claimOptionsBySeat = emptyMap(),
                claimResponses = emptyMap(),
                lastDiscardSeat = null,
                lastDiscardTileId = null
            )
            val afterKong = applyImmediateKongSettlement(
                cleared,
                kongSeat = kongSeat,
                meldType = MeldType.EXPOSED_KONG,
                fromSeat = pending.fromSeat
            )
            return drawTileForSeat(afterKong, kongSeat, fromKong = true)
        }

        // 3. PONG
        val pongSeat = orderedSeats.firstOrNull { state.claimResponses[it]?.type == ActionType.PONG }
        if (pongSeat != null) {
            val claimer = state.player(pongSeat)
            val discarder = state.player(pending.fromSeat)
            val matching = claimer.hand.filter { it.type == pending.tile.type }.take(2)
            val newHand = claimer.hand.toMutableList().apply { removeAll(matching.toSet()) }
                .sortedHand(state.wildcardType, claimer.voidSuit)
            val newMeld = Meld(
                type = MeldType.PONG,
                tiles = matching + pending.tile,
                fromSeat = pending.fromSeat,
                claimedTile = pending.tile
            )
            val updatedPlayers = state.players.toMutableMap()
            updatedPlayers[pending.fromSeat] = discarder.copy(discards = discarder.discards.dropLast(1))
            updatedPlayers[pongSeat] = claimer.copy(
                hand = newHand,
                melds = claimer.melds + newMeld,
                isFirstTurnCycle = false
            )
            val next = state.copy(
                phase = GamePhase.PLAYER_TURN,
                currentTurnSeat = pongSeat,
                players = updatedPlayers,
                pendingDiscard = null,
                claimOptionsBySeat = emptyMap(),
                claimResponses = emptyMap(),
                lastDiscardSeat = null,
                lastDiscardTileId = null
            )
            return next.copy(selfOptions = computeSelfOptions(next, pongSeat))
        }

        // 4. CHI
        val chiSeat = orderedSeats.firstOrNull { state.claimResponses[it]?.type == ActionType.CHI }
        if (chiSeat != null) {
            val chosen = state.claimResponses.getValue(chiSeat)
            val combo = chosen.chiCombinations.firstOrNull()
                ?: state.claimOptionsBySeat[chiSeat]?.firstOrNull { it.type == ActionType.CHI }?.chiCombinations?.firstOrNull()
            if (combo != null) {
                val claimer = state.player(chiSeat)
                val discarder = state.player(pending.fromSeat)
                val newHand = claimer.hand.toMutableList().apply {
                    for (t in combo.tilesInHand) remove(t)
                }.sortedHand(state.wildcardType, claimer.voidSuit)
                val meldTiles = (combo.tilesInHand + pending.tile).sortedBy { it.type.ordinal }
                val newMeld = Meld(
                    type = MeldType.CHI,
                    tiles = meldTiles,
                    fromSeat = pending.fromSeat,
                    claimedTile = pending.tile
                )
                val updatedPlayers = state.players.toMutableMap()
                updatedPlayers[pending.fromSeat] = discarder.copy(discards = discarder.discards.dropLast(1))
                updatedPlayers[chiSeat] = claimer.copy(
                    hand = newHand,
                    melds = claimer.melds + newMeld,
                    isFirstTurnCycle = false
                )
                val next = state.copy(
                    phase = GamePhase.PLAYER_TURN,
                    currentTurnSeat = chiSeat,
                    players = updatedPlayers,
                    pendingDiscard = null,
                    claimOptionsBySeat = emptyMap(),
                    claimResponses = emptyMap(),
                    lastDiscardSeat = null,
                    lastDiscardTileId = null
                )
                return next.copy(selfOptions = computeSelfOptions(next, chiSeat))
            }
        }

        // 5. All PASS
        val cleared = state.copy(
            pendingDiscard = null,
            claimOptionsBySeat = emptyMap(),
            claimResponses = emptyMap()
        )
        return advanceToNextTurnDraw(cleared, pending.fromSeat)
    }

    private fun resolveSelfWin(state: GameTableState, seat: Seat): GameTableState {
        val player = state.player(seat)
        val winTile = player.drawnTile ?: return state
        val handWithoutWin = player.hand
        val evalPlayer = player.copy(hand = handWithoutWin, drawnTile = null)
        val totalDiscards = state.players.values.sumOf { it.discards.size }
        val context = WinContext(
            isZiMo = true,
            isTianHu = player.isFirstTurnCycle && seat == state.dealerSeat && totalDiscards == 0 && player.melds.isEmpty(),
            isKongFlower = player.lastActionWasKongDraw,
            isLastTile = state.wall.isEmpty(),
            seatWind = seatWindFor(seat),
            roundWind = TileType.WIND_EAST,
            isDealer = seat == state.dealerSeat,
            wildcardType = state.wildcardType,
            baseStake = state.baseStake
        )
        val eval = FanEvaluator.evaluateWin(state.ruleSetId, evalPlayer, winTile.type, context)
            ?: return state

        val (horseResults, hitCount) = HorseAndBirdEvaluator.evaluateHorses(
            state.ruleSetId, seat, state.dealerSeat, state.wall
        )
        val horseMultiplier = 1 + hitCount
        val perPayer = when (state.ruleSetId) {
            RuleSetId.GUOBIAO -> eval.rawPoints
            else -> eval.rawPoints * horseMultiplier
        }

        val activeOpponents = Seat.entries.filter { it != seat && !state.player(it).hasWon }
        val deltas = Seat.entries.associateWith { 0 }.toMutableMap()
        for (opp in activeOpponents) {
            deltas[opp] = -perPayer
            deltas[seat] = deltas.getValue(seat) + perPayer
        }

        val order = state.activeWinners.size + 1
        val winnerRecord = WinnerRecord(
            seat = seat,
            winOrder = order,
            isZiMo = true,
            fromSeat = null,
            winningTile = winTile,
            handTiles = handWithoutWin,
            melds = player.melds,
            flowers = player.flowers,
            fans = eval.fans,
            totalFan = eval.totalFan,
            rawPoints = eval.rawPoints,
            scoreChangeBySeat = deltas,
            horseResults = horseResults,
            isKongFlower = context.isKongFlower,
            isLastTile = context.isLastTile
        )

        return applyWinnerRecordAndContinueOrFinish(
            state = state,
            winnerSeat = seat,
            record = winnerRecord,
            removeDiscardedFrom = null,
            nextTurnOrigin = seat
        )
    }

    private fun resolveDiscardWins(
        state: GameTableState,
        pending: PendingDiscard,
        winnerSeats: List<Seat>
    ): GameTableState {
        var currentState = state
        val isRobKong = pending.isRobKong

        // If Rob-Kong, revert the added Kong meld on pending.fromSeat back to Pong
        if (isRobKong && pending.addedKongMeldIndex != null) {
            val konger = currentState.player(pending.fromSeat)
            val melds = konger.melds.toMutableList()
            val added = melds[pending.addedKongMeldIndex]
            melds[pending.addedKongMeldIndex] = added.copy(
                type = MeldType.PONG,
                tiles = added.tiles.take(3)
            )
            val updatedPlayers = currentState.players.toMutableMap()
            updatedPlayers[pending.fromSeat] = konger.copy(melds = melds)
            currentState = currentState.copy(players = updatedPlayers)
        }

        for (idx in winnerSeats.indices) {
            val wSeat = winnerSeats[idx]
            val winner = currentState.player(wSeat)
            val context = WinContext(
                isZiMo = false,
                fromSeat = pending.fromSeat,
                isDiHu = winner.isFirstTurnCycle && currentState.players.values.sumOf { it.discards.size } == 1,
                isKongDiscard = pending.fromKong,
                isRobKong = isRobKong,
                isLastTile = currentState.wall.isEmpty(),
                seatWind = seatWindFor(wSeat),
                roundWind = TileType.WIND_EAST,
                isDealer = wSeat == currentState.dealerSeat,
                wildcardType = currentState.wildcardType,
                baseStake = currentState.baseStake
            )
            val eval = FanEvaluator.evaluateWin(
                currentState.ruleSetId,
                winner,
                pending.tile.type,
                context
            ) ?: continue

            val (horseResults, hitCount) = HorseAndBirdEvaluator.evaluateHorses(
                currentState.ruleSetId, wSeat, currentState.dealerSeat, currentState.wall
            )
            val horseMultiplier = 1 + hitCount
            val deltas = Seat.entries.associateWith { 0 }.toMutableMap()

            when (currentState.ruleSetId) {
                RuleSetId.GUOBIAO -> {
                    val base8 = currentState.baseStake * 8
                    for (other in Seat.entries) {
                        if (other == wSeat) continue
                        val pay = if (other == pending.fromSeat) eval.rawPoints else base8
                        deltas[other] = -pay
                        deltas[wSeat] = deltas.getValue(wSeat) + pay
                    }
                }
                RuleSetId.GUANGDONG_TUIDAOHU -> {
                    val unit = eval.rawPoints * horseMultiplier
                    val pay = if (isRobKong) unit * 3 else unit
                    deltas[pending.fromSeat] = -pay
                    deltas[wSeat] = pay
                }
                else -> {
                    val pay = eval.rawPoints * horseMultiplier
                    deltas[pending.fromSeat] = -pay
                    deltas[wSeat] = pay
                }
            }

            val order = currentState.activeWinners.size + 1
            val record = WinnerRecord(
                seat = wSeat,
                winOrder = order,
                isZiMo = false,
                fromSeat = pending.fromSeat,
                winningTile = pending.tile,
                handTiles = winner.hand,
                melds = winner.melds,
                flowers = winner.flowers,
                fans = eval.fans,
                totalFan = eval.totalFan,
                rawPoints = eval.rawPoints,
                scoreChangeBySeat = deltas,
                horseResults = horseResults,
                isRobKong = isRobKong,
                isLastTile = context.isLastTile
            )

            val shouldRemoveDiscard = (idx == 0 && !isRobKong)
            currentState = applyWinnerRecordAndContinueOrFinish(
                state = currentState,
                winnerSeat = wSeat,
                record = record,
                removeDiscardedFrom = if (shouldRemoveDiscard) pending.fromSeat else null,
                nextTurnOrigin = wSeat,
                deferContinue = (idx < winnerSeats.lastIndex)
            )
        }
        return currentState
    }

    private fun applyWinnerRecordAndContinueOrFinish(
        state: GameTableState,
        winnerSeat: Seat,
        record: WinnerRecord,
        removeDiscardedFrom: Seat?,
        nextTurnOrigin: Seat,
        deferContinue: Boolean = false
    ): GameTableState {
        val updatedPlayers = state.players.toMutableMap()
        if (removeDiscardedFrom != null) {
            val disc = updatedPlayers.getValue(removeDiscardedFrom)
            updatedPlayers[removeDiscardedFrom] = disc.copy(discards = disc.discards.dropLast(1))
        }
        for (seat in Seat.entries) {
            val p = updatedPlayers.getValue(seat)
            val delta = record.scoreChangeBySeat[seat] ?: 0
            val wonFlag = if (seat == winnerSeat) true else p.hasWon
            val order = if (seat == winnerSeat) record.winOrder else p.winOrder
            updatedPlayers[seat] = p.copy(
                hasWon = wonFlag,
                winOrder = order,
                drawnTile = if (seat == winnerSeat) null else p.drawnTile,
                score = p.score + delta,
                lastRoundDelta = p.lastRoundDelta + delta
            )
        }

        val updatedWinners = state.activeWinners + record
        val nextState = state.copy(
            players = updatedPlayers,
            activeWinners = updatedWinners,
            pendingDiscard = null,
            claimOptionsBySeat = emptyMap(),
            claimResponses = emptyMap(),
            selfOptions = emptyList(),
            lastDiscardSeat = null,
            lastDiscardTileId = null
        )

        if (deferContinue) return nextState

        val activeSeats = Seat.entries.filter { !nextState.player(it).hasWon }
        val continueSichuan = nextState.ruleSetId == RuleSetId.SICHUAN_XUEZHAN &&
            activeSeats.size > 1 &&
            nextState.wall.isNotEmpty()

        return if (continueSichuan) {
            advanceToNextTurnDraw(nextState, nextTurnOrigin)
        } else {
            finalizeRoundOver(
                state = nextState,
                isDraw = false,
                drawReason = null
            )
        }
    }

    private fun applyImmediateKongSettlement(
        state: GameTableState,
        kongSeat: Seat,
        meldType: MeldType,
        fromSeat: Seat?
    ): GameTableState {
        // Immediate Kong scoring applies in Sichuan (刮风下雨) and Guangdong
        if (state.ruleSetId != RuleSetId.SICHUAN_XUEZHAN &&
            state.ruleSetId != RuleSetId.GUANGDONG_TUIDAOHU
        ) {
            return state
        }
        val activeOthers = Seat.entries.filter { it != kongSeat && !state.player(it).hasWon }
        val deltas = Seat.entries.associateWith { 0 }.toMutableMap()
        val label: String
        when (meldType) {
            MeldType.CONCEALED_KONG -> {
                val per = state.baseStake * 2
                label = if (state.ruleSetId == RuleSetId.SICHUAN_XUEZHAN) "下雨（暗杠）" else "暗杠收分"
                for (opp in activeOthers) {
                    deltas[opp] = -per
                    deltas[kongSeat] = deltas.getValue(kongSeat) + per
                }
            }
            MeldType.ADDED_KONG -> {
                val per = state.baseStake
                label = if (state.ruleSetId == RuleSetId.SICHUAN_XUEZHAN) "刮风（补杠）" else "补杠收分"
                for (opp in activeOthers) {
                    deltas[opp] = -per
                    deltas[kongSeat] = deltas.getValue(kongSeat) + per
                }
            }
            MeldType.EXPOSED_KONG -> {
                label = if (state.ruleSetId == RuleSetId.SICHUAN_XUEZHAN) "刮风（直杠）" else "明杠收分"
                if (state.ruleSetId == RuleSetId.SICHUAN_XUEZHAN && fromSeat != null) {
                    val amt = state.baseStake * 2
                    deltas[fromSeat] = -amt
                    deltas[kongSeat] = amt
                } else if (fromSeat != null) {
                    val amt = state.baseStake * 3
                    deltas[fromSeat] = -amt
                    deltas[kongSeat] = amt
                }
            }
            else -> return state
        }

        val updated = state.players.toMutableMap()
        for (seat in Seat.entries) {
            val p = updated.getValue(seat)
            val d = deltas.getValue(seat)
            updated[seat] = p.copy(score = p.score + d, lastRoundDelta = p.lastRoundDelta + d)
        }
        val rec = KongSettlementRecord(kongSeat, meldType, fromSeat, deltas, label)
        return state.copy(
            players = updated,
            kongSettlements = state.kongSettlements + rec
        )
    }

    private fun advanceToNextTurnDraw(state: GameTableState, fromSeat: Seat): GameTableState {
        var nextSeat = fromSeat.nextCounterClockwise()
        var steps = 0
        while (state.player(nextSeat).hasWon && steps < 4) {
            nextSeat = nextSeat.nextCounterClockwise()
            steps++
        }
        if (state.player(nextSeat).hasWon) {
            return finalizeRoundOver(state, isDraw = false, drawReason = null)
        }
        return drawTileForSeat(state, nextSeat, fromKong = false)
    }

    private fun drawTileForSeat(
        state: GameTableState,
        seat: Seat,
        fromKong: Boolean
    ): GameTableState {
        val deck = state.wall.toMutableList()
        if (deck.isEmpty()) {
            return finishWithDraw(state, "牌墙摸空，流局")
        }

        val player = state.player(seat)
        val newFlowers = player.flowers.toMutableList()
        var drawn: TileInstance? = null

        while (deck.isNotEmpty()) {
            val candidate = if (fromKong) deck.removeAt(deck.lastIndex) else deck.removeAt(0)
            if (candidate.type.isFlower) {
                newFlowers.add(candidate)
            } else {
                drawn = candidate
                break
            }
        }

        if (drawn == null) {
            val updatedPlayers = state.players.toMutableMap().apply {
                put(seat, player.copy(flowers = newFlowers))
            }
            return finishWithDraw(
                state.copy(wall = deck, players = updatedPlayers),
                "补花后牌墙摸空，流局"
            )
        }

        val updatedPlayer = player.copy(
            drawnTile = drawn,
            flowers = newFlowers,
            lastActionWasKongDraw = fromKong || newFlowers.size > player.flowers.size
        )
        val updatedPlayers = state.players.toMutableMap().apply { put(seat, updatedPlayer) }
        val nextState = state.copy(
            phase = GamePhase.PLAYER_TURN,
            currentTurnSeat = seat,
            wall = deck,
            players = updatedPlayers
        )
        return nextState.copy(selfOptions = computeSelfOptions(nextState, seat))
    }

    private fun finishWithDraw(state: GameTableState, reason: String): GameTableState {
        if (state.ruleSetId == RuleSetId.SICHUAN_XUEZHAN) {
            val endgame = SichuanEndgameEvaluator.evaluateDraw(state)
            val updated = state.players.toMutableMap()
            for (seat in Seat.entries) {
                val p = updated.getValue(seat)
                val d = endgame.deltaBySeat[seat] ?: 0
                updated[seat] = p.copy(score = p.score + d, lastRoundDelta = p.lastRoundDelta + d)
            }
            return finalizeRoundOver(
                state = state.copy(players = updated),
                isDraw = state.activeWinners.isEmpty(),
                drawReason = if (state.activeWinners.isEmpty()) reason else "牌墙摸空，血战结算",
                endgameAdjustments = endgame.logs
            )
        }
        return finalizeRoundOver(state, isDraw = true, drawReason = reason)
    }

    private fun finalizeRoundOver(
        state: GameTableState,
        isDraw: Boolean,
        drawReason: String?,
        endgameAdjustments: List<String> = emptyList()
    ): GameTableState {
        val totalDeltaBySeat = Seat.entries.associateWith { state.player(it).lastRoundDelta }
        val finalScores = Seat.entries.associateWith { state.player(it).score }
        val settlement = RoundSettlement(
            ruleSetId = state.ruleSetId,
            roundNumber = state.roundNumber,
            isDraw = isDraw,
            drawReason = drawReason,
            winners = state.activeWinners,
            kongSettlements = state.kongSettlements,
            openingSpecials = state.openingSpecials,
            endgameAdjustments = endgameAdjustments,
            totalDeltaBySeat = totalDeltaBySeat,
            finalScores = finalScores
        )
        return state.copy(
            phase = GamePhase.ROUND_OVER,
            selfOptions = emptyList(),
            claimOptionsBySeat = emptyMap(),
            claimResponses = emptyMap(),
            pendingDiscard = null,
            settlement = settlement
        )
    }

    fun computeSelfOptions(state: GameTableState, seat: Seat): List<ActionOption> {
        val player = state.player(seat)
        if (player.hasWon) return emptyList()

        val options = mutableListOf<ActionOption>()
        val drawn = player.drawnTile
        if (drawn != null) {
            val evalPlayer = player.copy(hand = player.hand, drawnTile = null)
            val totalDiscards = state.players.values.sumOf { it.discards.size }
            val ctx = WinContext(
                isZiMo = true,
                isTianHu = player.isFirstTurnCycle && seat == state.dealerSeat && totalDiscards == 0 && player.melds.isEmpty(),
                isKongFlower = player.lastActionWasKongDraw,
                isLastTile = state.wall.isEmpty(),
                seatWind = seatWindFor(seat),
                roundWind = TileType.WIND_EAST,
                isDealer = seat == state.dealerSeat,
                wildcardType = state.wildcardType,
                baseStake = state.baseStake
            )
            if (FanEvaluator.evaluateWin(state.ruleSetId, evalPlayer, drawn.type, ctx) != null) {
                options.add(ActionOption(ActionType.HU, targetTile = drawn, label = "自摸"))
            }
        }

        if (!player.hasKnocked && state.wall.isNotEmpty()) {
            val all = player.allConcealedTiles
            val wildType = state.wildcardType

            val concealedKongs = all.groupBy { it.type }
                .filter { (type, list) ->
                    list.size == 4 &&
                        type != wildType &&
                        !(state.ruleSetId == RuleSetId.SICHUAN_XUEZHAN && type.suit == player.voidSuit)
                }
                .keys.toList()
            if (concealedKongs.isNotEmpty()) {
                options.add(ActionOption(ActionType.CONCEALED_KONG, kongTiles = concealedKongs, label = "暗杠"))
            }

            val pongTypes = player.melds.filter { it.type == MeldType.PONG }.map { it.primaryType }.toSet()
            val addedKongs = all.map { it.type }.distinct()
                .filter { t ->
                    t in pongTypes &&
                        t != wildType &&
                        !(state.ruleSetId == RuleSetId.SICHUAN_XUEZHAN && t.suit == player.voidSuit)
                }
            if (addedKongs.isNotEmpty()) {
                options.add(ActionOption(ActionType.ADDED_KONG, kongTiles = addedKongs, label = "补杠"))
            }

            if (state.ruleSetId == RuleSetId.SHANGHAI_QIAOMA || state.ruleSetId == RuleSetId.BEIJING_MAHJONG) {
                val tingMap = TingCalculator.getDiscardToTingMap(state, seat, ignoreKnockRequirement = true)
                if (tingMap.isNotEmpty()) {
                    options.add(
                        ActionOption(
                            type = ActionType.TING,
                            knockDiscardCandidates = tingMap.keys.toList(),
                            label = if (state.ruleSetId == RuleSetId.SHANGHAI_QIAOMA) "敲" else "报听"
                        )
                    )
                }
            }
        }
        return options
    }

    private fun collectClaimOptions(
        state: GameTableState,
        discarderSeat: Seat,
        tile: TileInstance,
        wasKongDiscard: Boolean
    ): Map<Seat, List<ActionOption>> {
        val ruleInfo = RuleCatalog.get(state.ruleSetId)
        val result = mutableMapOf<Seat, List<ActionOption>>()
        val totalDiscards = state.players.values.sumOf { it.discards.size }

        for (offset in 1..3) {
            val seat = Seat.fromIndex(discarderSeat.index + offset)
            val other = state.player(seat)
            if (other.hasWon) continue

            val seatOptions = mutableListOf<ActionOption>()
            val ctx = WinContext(
                isZiMo = false,
                fromSeat = discarderSeat,
                isDiHu = other.isFirstTurnCycle && totalDiscards == 1,
                isKongDiscard = wasKongDiscard,
                isLastTile = state.wall.isEmpty(),
                seatWind = seatWindFor(seat),
                roundWind = TileType.WIND_EAST,
                isDealer = seat == state.dealerSeat,
                wildcardType = state.wildcardType,
                baseStake = state.baseStake
            )
            if (FanEvaluator.evaluateWin(state.ruleSetId, other, tile.type, ctx) != null) {
                seatOptions.add(ActionOption(ActionType.HU, targetTile = tile, label = "胡"))
            }

            if (!other.hasKnocked && tile.type != state.wildcardType) {
                val isVoid = state.ruleSetId == RuleSetId.SICHUAN_XUEZHAN && tile.type.suit == other.voidSuit
                if (!isVoid) {
                    val countInHand = other.hand.count { it.type == tile.type }
                    if (countInHand >= 3 && state.wall.isNotEmpty()) {
                        seatOptions.add(ActionOption(ActionType.EXPOSED_KONG, targetTile = tile, label = "杠"))
                    }
                    if (countInHand >= 2) {
                        seatOptions.add(ActionOption(ActionType.PONG, targetTile = tile, label = "碰"))
                    }
                    if (ruleInfo.allowsChi && offset == 1 && tile.type.isSuited) {
                        val combos = findChiCombinations(other.hand, tile.type, state.wildcardType)
                        if (combos.isNotEmpty()) {
                            seatOptions.add(
                                ActionOption(
                                    type = ActionType.CHI,
                                    targetTile = tile,
                                    chiCombinations = combos,
                                    label = "吃"
                                )
                            )
                        }
                    }
                }
            }

            if (seatOptions.isNotEmpty()) {
                result[seat] = seatOptions
            }
        }
        return result
    }

    private fun collectRobKongClaims(
        state: GameTableState,
        kongSeat: Seat,
        tile: TileInstance
    ): Map<Seat, List<ActionOption>> {
        val result = mutableMapOf<Seat, List<ActionOption>>()
        for (offset in 1..3) {
            val seat = Seat.fromIndex(kongSeat.index + offset)
            val other = state.player(seat)
            if (other.hasWon) continue
            val ctx = WinContext(
                isZiMo = false,
                fromSeat = kongSeat,
                isRobKong = true,
                isLastTile = state.wall.isEmpty(),
                seatWind = seatWindFor(seat),
                roundWind = TileType.WIND_EAST,
                isDealer = seat == state.dealerSeat,
                wildcardType = state.wildcardType,
                baseStake = state.baseStake
            )
            if (FanEvaluator.evaluateWin(state.ruleSetId, other, tile.type, ctx) != null) {
                result[seat] = listOf(ActionOption(ActionType.HU, targetTile = tile, label = "抢杠胡"))
            }
        }
        return result
    }

    private fun findChiCombinations(
        hand: List<TileInstance>,
        targetType: TileType,
        wildcardType: TileType?
    ): List<ChiCombination> {
        if (!targetType.isSuited) return emptyList()
        val usable = hand.filter { it.type != wildcardType }
        val combos = mutableListOf<ChiCombination>()
        val rank = targetType.rank
        val suit = targetType.suit

        fun tryCombo(r1: Int, r2: Int, seq: List<Int>) {
            val t1 = TileType.fromSuitAndRank(suit, r1) ?: return
            val t2 = TileType.fromSuitAndRank(suit, r2) ?: return
            if (t1 == wildcardType || t2 == wildcardType) return
            val i1 = usable.firstOrNull { it.type == t1 } ?: return
            val i2 = usable.firstOrNull { it.type == t2 && it.id != i1.id } ?: return
            combos.add(
                ChiCombination(
                    tilesInHand = listOf(i1, i2),
                    targetTile = targetType,
                    sequenceTypes = seq.mapNotNull { TileType.fromSuitAndRank(suit, it) }
                )
            )
        }

        if (rank >= 3) tryCombo(rank - 2, rank - 1, listOf(rank - 2, rank - 1, rank))
        if (rank in 2..8) tryCombo(rank - 1, rank + 1, listOf(rank - 1, rank, rank + 1))
        if (rank <= 7) tryCombo(rank + 1, rank + 2, listOf(rank, rank + 1, rank + 2))
        return combos
    }

    private fun seatWindFor(seat: Seat): TileType {
        return when (seat) {
            Seat.EAST -> TileType.WIND_EAST
            Seat.SOUTH -> TileType.WIND_SOUTH
            Seat.WEST -> TileType.WIND_WEST
            Seat.NORTH -> TileType.WIND_NORTH
        }
    }
}
