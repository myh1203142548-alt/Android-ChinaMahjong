package com.chinamahjong.app.model

enum class Seat(
    val index: Int,
    val chineseName: String,
    val windLabel: String
) {
    SOUTH(0, "你 (南)", "南"),
    EAST(1, "东家", "东"),
    NORTH(2, "北家", "北"),
    WEST(3, "西家", "西");

    fun nextCounterClockwise(): Seat = entries[(index + 1) % 4]

    fun offsetFrom(other: Seat): Int = (index - other.index + 4) % 4

    companion object {
        fun fromIndex(index: Int): Seat = entries[((index % 4) + 4) % 4]
    }
}

enum class GamePhase {
    LOBBY,
    SWAP_THREE,
    VOID_SUIT,
    PLAYER_TURN,
    CLAIM_WINDOW,
    ROB_KONG_WINDOW,
    ROUND_OVER
}

enum class ActionType(val chineseLabel: String) {
    CHI("吃"),
    PONG("碰"),
    EXPOSED_KONG("杠"),
    CONCEALED_KONG("暗杠"),
    ADDED_KONG("补杠"),
    TING("听"),
    HU("胡"),
    PASS("过")
}

data class ChiCombination(
    val tilesInHand: List<TileInstance>,
    val targetTile: TileType,
    val sequenceTypes: List<TileType>
)

data class ActionOption(
    val type: ActionType,
    val targetTile: TileInstance? = null,
    val chiCombinations: List<ChiCombination> = emptyList(),
    val kongTiles: List<TileType> = emptyList(),
    val knockDiscardCandidates: List<TileType> = emptyList(),
    val label: String = type.chineseLabel
)

data class PlayerState(
    val seat: Seat,
    val name: String,
    val isHuman: Boolean,
    val hand: List<TileInstance> = emptyList(),
    val drawnTile: TileInstance? = null,
    val melds: List<Meld> = emptyList(),
    val discards: List<TileInstance> = emptyList(),
    val flowers: List<TileInstance> = emptyList(),
    val voidSuit: TileSuit? = null,
    val hasKnocked: Boolean = false,
    val hasWon: Boolean = false,
    val winOrder: Int = 0,
    val score: Int = 10000,
    val lastRoundDelta: Int = 0,
    val swapSelection: List<Int> = emptyList(),
    val hasSubmittedSwap: Boolean = false,
    val hasSubmittedVoid: Boolean = false,
    val isFirstTurnCycle: Boolean = true,
    val lastActionWasKongDraw: Boolean = false,
    val pendingKongTile: TileInstance? = null
) {
    val allConcealedTiles: List<TileInstance>
        get() = if (drawnTile != null) hand + drawnTile else hand

    val concealedCount: Int
        get() = hand.size + if (drawnTile != null) 1 else 0
}

data class FanItem(
    val name: String,
    val fan: Int,
    val description: String = ""
)

data class HorseResult(
    val tile: TileInstance,
    val isHit: Boolean,
    val ownerSeat: Seat? = null
)

data class OpeningSpecial(
    val seat: Seat,
    val name: String,
    val bonusPoints: Int
)

data class WinnerRecord(
    val seat: Seat,
    val winOrder: Int,
    val isZiMo: Boolean,
    val fromSeat: Seat?,
    val winningTile: TileInstance,
    val handTiles: List<TileInstance>,
    val melds: List<Meld>,
    val flowers: List<TileInstance>,
    val fans: List<FanItem>,
    val totalFan: Int,
    val rawPoints: Int,
    val scoreChangeBySeat: Map<Seat, Int>,
    val horseResults: List<HorseResult> = emptyList(),
    val isRobKong: Boolean = false,
    val isKongFlower: Boolean = false,
    val isLastTile: Boolean = false
)

data class KongSettlementRecord(
    val kongSeat: Seat,
    val type: MeldType,
    val fromSeat: Seat?,
    val deltaBySeat: Map<Seat, Int>,
    val label: String
)

data class RoundSettlement(
    val ruleSetId: RuleSetId,
    val roundNumber: Int,
    val isDraw: Boolean,
    val drawReason: String? = null,
    val winners: List<WinnerRecord> = emptyList(),
    val kongSettlements: List<KongSettlementRecord> = emptyList(),
    val openingSpecials: List<OpeningSpecial> = emptyList(),
    val endgameAdjustments: List<String> = emptyList(),
    val totalDeltaBySeat: Map<Seat, Int> = emptyMap(),
    val finalScores: Map<Seat, Int> = emptyMap()
)

data class ActionBanner(
    val id: Long,
    val seat: Seat,
    val text: String,
    val isHighlight: Boolean = false
)

data class TingTileInfo(
    val tileType: TileType,
    val maxFan: Int,
    val remainingCount: Int
)

data class DongbeiConditionStatus(
    val hasOpened: Boolean,
    val hasThreeSuits: Boolean,
    val hasYaoJiu: Boolean,
    val hasCha: Boolean
) {
    val allMet: Boolean
        get() = hasOpened && hasThreeSuits && hasYaoJiu && hasCha
}

data class PendingDiscard(
    val fromSeat: Seat,
    val tile: TileInstance,
    val fromKong: Boolean = false,
    val isRobKong: Boolean = false,
    val addedKongMeldIndex: Int? = null
)

data class GameTableState(
    val ruleSetId: RuleSetId,
    val phase: GamePhase,
    val roundNumber: Int = 1,
    val dealerSeat: Seat = Seat.SOUTH,
    val currentTurnSeat: Seat = Seat.SOUTH,
    val baseStake: Int = 50,
    val wall: List<TileInstance> = emptyList(),
    val deadWallTailOffset: Int = 0,
    val players: Map<Seat, PlayerState> = emptyMap(),
    val indicatorTile: TileInstance? = null,
    val wildcardType: TileType? = null,
    val swapDirectionLabel: String = "顺时针换三张",
    val swapDirectionOffset: Int = 1,
    val pendingDiscard: PendingDiscard? = null,
    val claimOptionsBySeat: Map<Seat, List<ActionOption>> = emptyMap(),
    val claimResponses: Map<Seat, ActionOption> = emptyMap(),
    val selfOptions: List<ActionOption> = emptyList(),
    val lastDiscardSeat: Seat? = null,
    val lastDiscardTileId: Int? = null,
    val activeWinners: List<WinnerRecord> = emptyList(),
    val kongSettlements: List<KongSettlementRecord> = emptyList(),
    val openingSpecials: List<OpeningSpecial> = emptyList(),
    val settlement: RoundSettlement? = null,
    val turnCounter: Int = 0,
    val totalDeckSize: Int = 136
) {
    val remainingWallCount: Int
        get() = wall.size

    fun player(seat: Seat): PlayerState = players.getValue(seat)
}
