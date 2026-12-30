package com.chinamahjong.app.network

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

sealed class LanMessage {
    // Client -> Host
    data class Hello(val nickname: String) : LanMessage()
    data class SwapThree(val tileIds: List<Int>) : LanMessage()
    data class VoidSuit(val suit: TileSuit) : LanMessage()
    data class Discard(val tileId: Int, val declareKnock: Boolean = false) : LanMessage()
    data class SelfAction(val actionType: ActionType, val kongTile: TileType? = null) : LanMessage()
    data class ClaimAction(val actionType: ActionType, val chiTileIds: List<Int> = emptyList()) : LanMessage()
    data class Ping(val ts: Long) : LanMessage()
    data object Leave : LanMessage()

    // Host -> Client
    data class Welcome(val assignedSeat: Seat, val room: LanRoomSnapshot) : LanMessage()
    data class RoomUpdate(val room: LanRoomSnapshot) : LanMessage()
    data class GameStateSync(
        val state: GameTableState,
        val bannerSeat: Seat? = null,
        val bannerText: String? = null,
        val bannerHighlight: Boolean = false,
        val spotlightSeat: Seat? = null,
        val spotlightTile: TileInstance? = null,
        val soundHint: String? = null
    ) : LanMessage()
    data class ErrorMsg(val message: String) : LanMessage()
    data class Pong(val ts: Long) : LanMessage()
    data class HostClosed(val reason: String) : LanMessage()
}

sealed class DiscoveryPacket {
    data object DiscoverReq : DiscoveryPacket()
    data class RoomBeacon(
        val roomName: String,
        val hostName: String,
        val ruleSetId: RuleSetId,
        val humanCount: Int,
        val maxPlayers: Int,
        val tcpPort: Int,
        val inGame: Boolean
    ) : DiscoveryPacket()
}

object StateRedactor {
    fun redactForSeat(state: GameTableState, targetSeat: Seat): GameTableState {
        val redactedPlayers = state.players.mapValues { (seat, player) ->
            if (seat == targetSeat) {
                player
            } else {
                val maskedHand = player.hand.indices.map { idx ->
                    TileInstance(id = -1000 - seat.index * 100 - idx, type = TileType.WAN_1)
                }
                val maskedDrawn = if (player.drawnTile != null) {
                    TileInstance(id = -2000 - seat.index, type = TileType.WAN_1)
                } else null
                player.copy(
                    hand = maskedHand,
                    drawnTile = maskedDrawn,
                    swapSelection = emptyList()
                )
            }
        }
        val maskedWall = state.wall.indices.map { idx ->
            TileInstance(id = -5000 - idx, type = TileType.WAN_1)
        }
        val redactedClaims = if (targetSeat in state.claimResponses) {
            emptyMap()
        } else {
            state.claimOptionsBySeat[targetSeat]?.let {
                mapOf(targetSeat to it)
            } ?: emptyMap()
        }
        val redactedSelfOptions = if (state.currentTurnSeat == targetSeat) state.selfOptions else emptyList()
        return state.copy(
            wall = maskedWall,
            players = redactedPlayers,
            claimOptionsBySeat = redactedClaims,
            claimResponses = emptyMap(),
            selfOptions = redactedSelfOptions
        )
    }
}

object LanProtocol {
    const val DEFAULT_TCP_PORT = 28688
    const val DISCOVERY_PORT = 28689

    fun encode(msg: LanMessage): String = when (msg) {
        is LanMessage.Hello -> obj("t" to "hello", "nickname" to msg.nickname)
        is LanMessage.SwapThree -> obj("t" to "swap", "ids" to msg.tileIds)
        is LanMessage.VoidSuit -> obj("t" to "void", "suit" to msg.suit.name)
        is LanMessage.Discard -> obj("t" to "discard", "id" to msg.tileId, "knock" to msg.declareKnock)
        is LanMessage.SelfAction -> obj("t" to "self_act", "act" to msg.actionType.name, "kong" to msg.kongTile?.name)
        is LanMessage.ClaimAction -> obj("t" to "claim_act", "act" to msg.actionType.name, "chi" to msg.chiTileIds)
        is LanMessage.Ping -> obj("t" to "ping", "ts" to msg.ts)
        LanMessage.Leave -> obj("t" to "leave")
        is LanMessage.Welcome -> obj("t" to "welcome", "seat" to msg.assignedSeat.name, "room" to roomToMap(msg.room))
        is LanMessage.RoomUpdate -> obj("t" to "room_upd", "room" to roomToMap(msg.room))
        is LanMessage.GameStateSync -> obj(
            "t" to "state",
            "state" to stateToMap(msg.state),
            "bSeat" to msg.bannerSeat?.name,
            "bText" to msg.bannerText,
            "bHl" to msg.bannerHighlight,
            "sSeat" to msg.spotlightSeat?.name,
            "sTile" to msg.spotlightTile?.let { tileToMap(it) },
            "snd" to msg.soundHint
        )
        is LanMessage.ErrorMsg -> obj("t" to "err", "msg" to msg.message)
        is LanMessage.Pong -> obj("t" to "pong", "ts" to msg.ts)
        is LanMessage.HostClosed -> obj("t" to "closed", "reason" to msg.reason)
    }

    @Suppress("UNCHECKED_CAST")
    fun decode(line: String): LanMessage? {
        val m = try {
            LanJson.parse(line) as? Map<String, Any?> ?: return null
        } catch (_: Throwable) {
            return null
        }
        return when (m["t"] as? String) {
            "hello" -> LanMessage.Hello((m["nickname"] as? String).orEmpty().ifBlank { "雀友" }.take(10))
            "swap" -> LanMessage.SwapThree((m["ids"] as? List<Any?>).orEmpty().mapNotNull { (it as? Number)?.toInt() })
            "void" -> {
                val s = enumOrNull<TileSuit>(m["suit"]) ?: return null
                LanMessage.VoidSuit(s)
            }
            "discard" -> LanMessage.Discard(
                tileId = (m["id"] as? Number)?.toInt() ?: return null,
                declareKnock = m["knock"] as? Boolean ?: false
            )
            "self_act" -> LanMessage.SelfAction(
                actionType = enumOrNull<ActionType>(m["act"]) ?: return null,
                kongTile = enumOrNull<TileType>(m["kong"])
            )
            "claim_act" -> LanMessage.ClaimAction(
                actionType = enumOrNull<ActionType>(m["act"]) ?: return null,
                chiTileIds = (m["chi"] as? List<Any?>).orEmpty().mapNotNull { (it as? Number)?.toInt() }
            )
            "ping" -> LanMessage.Ping((m["ts"] as? Number)?.toLong() ?: 0L)
            "leave" -> LanMessage.Leave
            "welcome" -> LanMessage.Welcome(
                assignedSeat = enumOrNull<Seat>(m["seat"]) ?: return null,
                room = mapToRoom(m["room"] as? Map<String, Any?> ?: return null) ?: return null
            )
            "room_upd" -> LanMessage.RoomUpdate(
                room = mapToRoom(m["room"] as? Map<String, Any?> ?: return null) ?: return null
            )
            "state" -> LanMessage.GameStateSync(
                state = mapToState(m["state"] as? Map<String, Any?> ?: return null) ?: return null,
                bannerSeat = enumOrNull<Seat>(m["bSeat"]),
                bannerText = m["bText"] as? String,
                bannerHighlight = m["bHl"] as? Boolean ?: false,
                spotlightSeat = enumOrNull<Seat>(m["sSeat"]),
                spotlightTile = (m["sTile"] as? Map<String, Any?>)?.let { mapToTile(it) },
                soundHint = m["snd"] as? String
            )
            "err" -> LanMessage.ErrorMsg((m["msg"] as? String).orEmpty())
            "pong" -> LanMessage.Pong((m["ts"] as? Number)?.toLong() ?: 0L)
            "closed" -> LanMessage.HostClosed((m["reason"] as? String).orEmpty())
            else -> null
        }
    }

    fun encodeDiscovery(packet: DiscoveryPacket): String = when (packet) {
        DiscoveryPacket.DiscoverReq -> obj("p" to "zhmj_disc_req")
        is DiscoveryPacket.RoomBeacon -> obj(
            "p" to "zhmj_beacon",
            "name" to packet.roomName,
            "host" to packet.hostName,
            "rule" to packet.ruleSetId.name,
            "hc" to packet.humanCount,
            "mp" to packet.maxPlayers,
            "port" to packet.tcpPort,
            "inG" to packet.inGame
        )
    }

    @Suppress("UNCHECKED_CAST")
    fun decodeDiscovery(text: String): DiscoveryPacket? {
        val m = try {
            LanJson.parse(text) as? Map<String, Any?> ?: return null
        } catch (_: Throwable) {
            return null
        }
        return when (m["p"] as? String) {
            "zhmj_disc_req" -> DiscoveryPacket.DiscoverReq
            "zhmj_beacon" -> DiscoveryPacket.RoomBeacon(
                roomName = (m["name"] as? String).orEmpty(),
                hostName = (m["host"] as? String).orEmpty(),
                ruleSetId = enumOrNull<RuleSetId>(m["rule"]) ?: return null,
                humanCount = (m["hc"] as? Number)?.toInt() ?: 1,
                maxPlayers = (m["mp"] as? Number)?.toInt() ?: 4,
                tcpPort = (m["port"] as? Number)?.toInt() ?: DEFAULT_TCP_PORT,
                inGame = m["inG"] as? Boolean ?: false
            )
            else -> null
        }
    }

    private fun obj(vararg pairs: Pair<String, Any?>): String = LanJson.stringify(linkedMapOf(*pairs))

    private inline fun <reified T : Enum<T>> enumOrNull(value: Any?): T? {
        val name = value as? String ?: return null
        return enumValues<T>().firstOrNull { it.name == name }
    }

    private fun roomToMap(r: LanRoomSnapshot): Map<String, Any?> = linkedMapOf(
        "name" to r.roomName,
        "rule" to r.ruleSetId.name,
        "mult" to r.baseStakeMultiplier,
        "diff" to r.aiDifficulty.name,
        "ip" to r.hostIp,
        "port" to r.hostPort,
        "inG" to r.inGame,
        "slots" to r.slots.map {
            linkedMapOf(
                "s" to it.seat.name,
                "n" to it.nickname,
                "h" to it.isHuman,
                "ho" to it.isHost,
                "c" to it.isConnected
            )
        }
    )

    @Suppress("UNCHECKED_CAST")
    private fun mapToRoom(m: Map<String, Any?>): LanRoomSnapshot? {
        val rule = enumOrNull<RuleSetId>(m["rule"]) ?: return null
        val diff = enumOrNull<AiDifficulty>(m["diff"]) ?: AiDifficulty.STANDARD
        val slots = (m["slots"] as? List<Any?>).orEmpty().mapNotNull { entry ->
            val sm = entry as? Map<String, Any?> ?: return@mapNotNull null
            val seat = enumOrNull<Seat>(sm["s"]) ?: return@mapNotNull null
            LanSeatSlot(
                seat = seat,
                nickname = (sm["n"] as? String).orEmpty(),
                isHuman = sm["h"] as? Boolean ?: false,
                isHost = sm["ho"] as? Boolean ?: false,
                isConnected = sm["c"] as? Boolean ?: false
            )
        }
        return LanRoomSnapshot(
            roomName = (m["name"] as? String).orEmpty(),
            ruleSetId = rule,
            baseStakeMultiplier = (m["mult"] as? Number)?.toInt() ?: 1,
            aiDifficulty = diff,
            hostIp = (m["ip"] as? String).orEmpty(),
            hostPort = (m["port"] as? Number)?.toInt() ?: DEFAULT_TCP_PORT,
            inGame = m["inG"] as? Boolean ?: false,
            slots = slots
        )
    }

    private fun tileToMap(t: TileInstance): Map<String, Any?> = linkedMapOf(
        "i" to t.id,
        "t" to t.type.ordinal
    )

    private fun mapToTile(m: Map<String, Any?>): TileInstance? {
        val id = (m["i"] as? Number)?.toInt() ?: return null
        val ord = (m["t"] as? Number)?.toInt() ?: return null
        if (ord !in TileType.entries.indices) return null
        return TileInstance(id = id, type = TileType.entries[ord])
    }

    private fun meldToMap(m: Meld): Map<String, Any?> = linkedMapOf(
        "ty" to m.type.name,
        "ts" to m.tiles.map { tileToMap(it) },
        "fr" to m.fromSeat?.name,
        "cl" to m.claimedTile?.let { tileToMap(it) }
    )

    @Suppress("UNCHECKED_CAST")
    private fun mapToMeld(m: Map<String, Any?>): Meld? {
        val type = enumOrNull<MeldType>(m["ty"]) ?: return null
        val tiles = (m["ts"] as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToTile) }
        return Meld(
            type = type,
            tiles = tiles,
            fromSeat = enumOrNull<Seat>(m["fr"]),
            claimedTile = (m["cl"] as? Map<String, Any?>)?.let(::mapToTile)
        )
    }

    private fun actionToMap(a: ActionOption): Map<String, Any?> = linkedMapOf(
        "ty" to a.type.name,
        "tg" to a.targetTile?.let { tileToMap(it) },
        "chi" to a.chiCombinations.map { c ->
            linkedMapOf(
                "inH" to c.tilesInHand.map { tileToMap(it) },
                "tg" to c.targetTile.ordinal,
                "seq" to c.sequenceTypes.map { it.ordinal }
            )
        },
        "k" to a.kongTiles.map { it.ordinal },
        "kd" to a.knockDiscardCandidates.map { it.ordinal },
        "lb" to a.label
    )

    @Suppress("UNCHECKED_CAST")
    private fun mapToAction(m: Map<String, Any?>): ActionOption? {
        val type = enumOrNull<ActionType>(m["ty"]) ?: return null
        val chis = (m["chi"] as? List<Any?>).orEmpty().mapNotNull { ce ->
            val cm = ce as? Map<String, Any?> ?: return@mapNotNull null
            val tgOrd = (cm["tg"] as? Number)?.toInt() ?: return@mapNotNull null
            ChiCombination(
                tilesInHand = (cm["inH"] as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToTile) },
                targetTile = TileType.entries.getOrNull(tgOrd) ?: return@mapNotNull null,
                sequenceTypes = (cm["seq"] as? List<Any?>).orEmpty().mapNotNull { (it as? Number)?.toInt()?.let(TileType.entries::getOrNull) }
            )
        }
        return ActionOption(
            type = type,
            targetTile = (m["tg"] as? Map<String, Any?>)?.let(::mapToTile),
            chiCombinations = chis,
            kongTiles = (m["k"] as? List<Any?>).orEmpty().mapNotNull { (it as? Number)?.toInt()?.let(TileType.entries::getOrNull) },
            knockDiscardCandidates = (m["kd"] as? List<Any?>).orEmpty().mapNotNull { (it as? Number)?.toInt()?.let(TileType.entries::getOrNull) },
            label = (m["lb"] as? String) ?: type.chineseLabel
        )
    }

    private fun playerToMap(p: PlayerState): Map<String, Any?> = linkedMapOf(
        "s" to p.seat.name,
        "n" to p.name,
        "h" to p.isHuman,
        "hd" to p.hand.map { tileToMap(it) },
        "dr" to p.drawnTile?.let { tileToMap(it) },
        "ml" to p.melds.map { meldToMap(it) },
        "ds" to p.discards.map { tileToMap(it) },
        "fl" to p.flowers.map { tileToMap(it) },
        "vs" to p.voidSuit?.name,
        "kn" to p.hasKnocked,
        "wn" to p.hasWon,
        "wo" to p.winOrder,
        "sc" to p.score,
        "ld" to p.lastRoundDelta,
        "ss" to p.swapSelection,
        "hs" to p.hasSubmittedSwap,
        "hv" to p.hasSubmittedVoid,
        "ft" to p.isFirstTurnCycle,
        "kd" to p.lastActionWasKongDraw,
        "pk" to p.pendingKongTile?.let { tileToMap(it) }
    )

    @Suppress("UNCHECKED_CAST")
    private fun mapToPlayer(m: Map<String, Any?>): PlayerState? {
        val seat = enumOrNull<Seat>(m["s"]) ?: return null
        return PlayerState(
            seat = seat,
            name = (m["n"] as? String).orEmpty(),
            isHuman = m["h"] as? Boolean ?: false,
            hand = (m["hd"] as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToTile) },
            drawnTile = (m["dr"] as? Map<String, Any?>)?.let(::mapToTile),
            melds = (m["ml"] as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToMeld) },
            discards = (m["ds"] as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToTile) },
            flowers = (m["fl"] as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToTile) },
            voidSuit = enumOrNull<TileSuit>(m["vs"]),
            hasKnocked = m["kn"] as? Boolean ?: false,
            hasWon = m["wn"] as? Boolean ?: false,
            winOrder = (m["wo"] as? Number)?.toInt() ?: 0,
            score = (m["sc"] as? Number)?.toInt() ?: 10000,
            lastRoundDelta = (m["ld"] as? Number)?.toInt() ?: 0,
            swapSelection = (m["ss"] as? List<Any?>).orEmpty().mapNotNull { (it as? Number)?.toInt() },
            hasSubmittedSwap = m["hs"] as? Boolean ?: false,
            hasSubmittedVoid = m["hv"] as? Boolean ?: false,
            isFirstTurnCycle = m["ft"] as? Boolean ?: false,
            lastActionWasKongDraw = m["kd"] as? Boolean ?: false,
            pendingKongTile = (m["pk"] as? Map<String, Any?>)?.let(::mapToTile)
        )
    }

    private fun winnerToMap(w: WinnerRecord): Map<String, Any?> = linkedMapOf(
        "s" to w.seat.name,
        "wo" to w.winOrder,
        "zm" to w.isZiMo,
        "fr" to w.fromSeat?.name,
        "wt" to tileToMap(w.winningTile),
        "ht" to w.handTiles.map { tileToMap(it) },
        "ml" to w.melds.map { meldToMap(it) },
        "fl" to w.flowers.map { tileToMap(it) },
        "fn" to w.fans.map { linkedMapOf("n" to it.name, "f" to it.fan, "d" to it.description) },
        "tf" to w.totalFan,
        "rp" to w.rawPoints,
        "sc" to w.scoreChangeBySeat.entries.associate { it.key.name to it.value },
        "hr" to w.horseResults.map {
            linkedMapOf("t" to tileToMap(it.tile), "hit" to it.isHit, "o" to it.ownerSeat?.name)
        },
        "rk" to w.isRobKong,
        "kf" to w.isKongFlower,
        "lt" to w.isLastTile
    )

    @Suppress("UNCHECKED_CAST")
    private fun mapToWinner(m: Map<String, Any?>): WinnerRecord? {
        val seat = enumOrNull<Seat>(m["s"]) ?: return null
        val wt = (m["wt"] as? Map<String, Any?>)?.let(::mapToTile) ?: return null
        return WinnerRecord(
            seat = seat,
            winOrder = (m["wo"] as? Number)?.toInt() ?: 1,
            isZiMo = m["zm"] as? Boolean ?: false,
            fromSeat = enumOrNull<Seat>(m["fr"]),
            winningTile = wt,
            handTiles = (m["ht"] as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToTile) },
            melds = (m["ml"] as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToMeld) },
            flowers = (m["fl"] as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToTile) },
            fans = (m["fn"] as? List<Any?>).orEmpty().mapNotNull { fe ->
                val fm = fe as? Map<String, Any?> ?: return@mapNotNull null
                FanItem(
                    name = (fm["n"] as? String).orEmpty(),
                    fan = (fm["f"] as? Number)?.toInt() ?: 0,
                    description = (fm["d"] as? String).orEmpty()
                )
            },
            totalFan = (m["tf"] as? Number)?.toInt() ?: 0,
            rawPoints = (m["rp"] as? Number)?.toInt() ?: 0,
            scoreChangeBySeat = mapSeatInts(m["sc"] as? Map<String, Any?>),
            horseResults = (m["hr"] as? List<Any?>).orEmpty().mapNotNull { he ->
                val hm = he as? Map<String, Any?> ?: return@mapNotNull null
                val tile = (hm["t"] as? Map<String, Any?>)?.let(::mapToTile) ?: return@mapNotNull null
                HorseResult(tile = tile, isHit = hm["hit"] as? Boolean ?: false, ownerSeat = enumOrNull<Seat>(hm["o"]))
            },
            isRobKong = m["rk"] as? Boolean ?: false,
            isKongFlower = m["kf"] as? Boolean ?: false,
            isLastTile = m["lt"] as? Boolean ?: false
        )
    }

    private fun kongToMap(k: KongSettlementRecord): Map<String, Any?> = linkedMapOf(
        "s" to k.kongSeat.name,
        "ty" to k.type.name,
        "fr" to k.fromSeat?.name,
        "d" to k.deltaBySeat.entries.associate { it.key.name to it.value },
        "lb" to k.label
    )

    @Suppress("UNCHECKED_CAST")
    private fun mapToKong(m: Map<String, Any?>): KongSettlementRecord? {
        val seat = enumOrNull<Seat>(m["s"]) ?: return null
        val type = enumOrNull<MeldType>(m["ty"]) ?: return null
        return KongSettlementRecord(
            kongSeat = seat,
            type = type,
            fromSeat = enumOrNull<Seat>(m["fr"]),
            deltaBySeat = mapSeatInts(m["d"] as? Map<String, Any?>),
            label = (m["lb"] as? String).orEmpty()
        )
    }

    private fun settlementToMap(s: RoundSettlement): Map<String, Any?> = linkedMapOf(
        "r" to s.ruleSetId.name,
        "rn" to s.roundNumber,
        "dr" to s.isDraw,
        "rs" to s.drawReason,
        "wn" to s.winners.map { winnerToMap(it) },
        "ks" to s.kongSettlements.map { kongToMap(it) },
        "os" to s.openingSpecials.map { linkedMapOf("s" to it.seat.name, "n" to it.name, "b" to it.bonusPoints) },
        "ea" to s.endgameAdjustments,
        "td" to s.totalDeltaBySeat.entries.associate { it.key.name to it.value },
        "fs" to s.finalScores.entries.associate { it.key.name to it.value }
    )

    @Suppress("UNCHECKED_CAST")
    private fun mapToSettlement(m: Map<String, Any?>): RoundSettlement? {
        val rule = enumOrNull<RuleSetId>(m["r"]) ?: return null
        return RoundSettlement(
            ruleSetId = rule,
            roundNumber = (m["rn"] as? Number)?.toInt() ?: 1,
            isDraw = m["dr"] as? Boolean ?: false,
            drawReason = m["rs"] as? String,
            winners = (m["wn"] as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToWinner) },
            kongSettlements = (m["ks"] as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToKong) },
            openingSpecials = (m["os"] as? List<Any?>).orEmpty().mapNotNull { oe ->
                val om = oe as? Map<String, Any?> ?: return@mapNotNull null
                val seat = enumOrNull<Seat>(om["s"]) ?: return@mapNotNull null
                OpeningSpecial(seat, (om["n"] as? String).orEmpty(), (om["b"] as? Number)?.toInt() ?: 0)
            },
            endgameAdjustments = (m["ea"] as? List<Any?>).orEmpty().mapNotNull { it as? String },
            totalDeltaBySeat = mapSeatInts(m["td"] as? Map<String, Any?>),
            finalScores = mapSeatInts(m["fs"] as? Map<String, Any?>)
        )
    }

    private fun mapSeatInts(m: Map<String, Any?>?): Map<Seat, Int> {
        if (m == null) return emptyMap()
        val out = LinkedHashMap<Seat, Int>()
        for ((k, v) in m) {
            val seat = enumOrNull<Seat>(k) ?: continue
            val iv = (v as? Number)?.toInt() ?: continue
            out[seat] = iv
        }
        return out
    }

    internal fun stringifyJson(value: Any?): String = LanJson.stringify(value)

    internal fun parseJson(input: String): Any? = LanJson.parse(input)

    internal fun stateToMap(s: GameTableState): Map<String, Any?> = linkedMapOf(
        "rule" to s.ruleSetId.name,
        "ph" to s.phase.name,
        "rn" to s.roundNumber,
        "dl" to s.dealerSeat.name,
        "ct" to s.currentTurnSeat.name,
        "bs" to s.baseStake,
        "wl" to s.wall.map { tileToMap(it) },
        "dwo" to s.deadWallTailOffset,
        "pl" to s.players.entries.associate { it.key.name to playerToMap(it.value) },
        "ind" to s.indicatorTile?.let { tileToMap(it) },
        "wc" to s.wildcardType?.ordinal,
        "sdl" to s.swapDirectionLabel,
        "sdo" to s.swapDirectionOffset,
        "pd" to s.pendingDiscard?.let {
            linkedMapOf(
                "fr" to it.fromSeat.name,
                "tl" to tileToMap(it.tile),
                "fk" to it.fromKong,
                "rk" to it.isRobKong,
                "ak" to it.addedKongMeldIndex
            )
        },
        "cl" to s.claimOptionsBySeat.entries.associate { it.key.name to it.value.map(::actionToMap) },
        "cr" to s.claimResponses.entries.associate { it.key.name to actionToMap(it.value) },
        "so" to s.selfOptions.map(::actionToMap),
        "lds" to s.lastDiscardSeat?.name,
        "ldt" to s.lastDiscardTileId,
        "aw" to s.activeWinners.map(::winnerToMap),
        "ks" to s.kongSettlements.map(::kongToMap),
        "os" to s.openingSpecials.map { linkedMapOf("s" to it.seat.name, "n" to it.name, "b" to it.bonusPoints) },
        "st" to s.settlement?.let(::settlementToMap),
        "tc" to s.turnCounter,
        "tds" to s.totalDeckSize
    )

    @Suppress("UNCHECKED_CAST")
    internal fun mapToState(m: Map<String, Any?>): GameTableState? {
        val rule = enumOrNull<RuleSetId>(m["rule"]) ?: return null
        val phase = enumOrNull<GamePhase>(m["ph"]) ?: return null
        val playersMap = LinkedHashMap<Seat, PlayerState>()
        val rawPlayers = m["pl"] as? Map<String, Any?> ?: return null
        for ((k, v) in rawPlayers) {
            val seat = enumOrNull<Seat>(k) ?: continue
            val p = (v as? Map<String, Any?>)?.let(::mapToPlayer) ?: continue
            playersMap[seat] = p
        }
        val claims = LinkedHashMap<Seat, List<ActionOption>>()
        val rawClaims = m["cl"] as? Map<String, Any?>
        if (rawClaims != null) {
            for ((k, v) in rawClaims) {
                val seat = enumOrNull<Seat>(k) ?: continue
                claims[seat] = (v as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToAction) }
            }
        }
        val claimResponses = LinkedHashMap<Seat, ActionOption>()
        val rawResponses = m["cr"] as? Map<String, Any?>
        if (rawResponses != null) {
            for ((k, v) in rawResponses) {
                val seat = enumOrNull<Seat>(k) ?: continue
                val opt = (v as? Map<String, Any?>)?.let(::mapToAction) ?: continue
                claimResponses[seat] = opt
            }
        }
        val pendingDiscard = (m["pd"] as? Map<String, Any?>)?.let { pm ->
            val from = enumOrNull<Seat>(pm["fr"]) ?: return@let null
            val tile = (pm["tl"] as? Map<String, Any?>)?.let(::mapToTile) ?: return@let null
            PendingDiscard(
                fromSeat = from,
                tile = tile,
                fromKong = pm["fk"] as? Boolean ?: false,
                isRobKong = pm["rk"] as? Boolean ?: false,
                addedKongMeldIndex = (pm["ak"] as? Number)?.toInt()
            )
        }
        return GameTableState(
            ruleSetId = rule,
            phase = phase,
            roundNumber = (m["rn"] as? Number)?.toInt() ?: 1,
            dealerSeat = enumOrNull<Seat>(m["dl"]) ?: Seat.SOUTH,
            currentTurnSeat = enumOrNull<Seat>(m["ct"]) ?: Seat.SOUTH,
            baseStake = (m["bs"] as? Number)?.toInt() ?: 50,
            wall = (m["wl"] as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToTile) },
            deadWallTailOffset = (m["dwo"] as? Number)?.toInt() ?: 0,
            players = playersMap,
            indicatorTile = (m["ind"] as? Map<String, Any?>)?.let(::mapToTile),
            wildcardType = (m["wc"] as? Number)?.toInt()?.let(TileType.entries::getOrNull),
            swapDirectionLabel = (m["sdl"] as? String) ?: "顺时针换三张",
            swapDirectionOffset = (m["sdo"] as? Number)?.toInt() ?: 1,
            pendingDiscard = pendingDiscard,
            claimOptionsBySeat = claims,
            claimResponses = claimResponses,
            selfOptions = (m["so"] as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToAction) },
            lastDiscardSeat = enumOrNull<Seat>(m["lds"]),
            lastDiscardTileId = (m["ldt"] as? Number)?.toInt(),
            activeWinners = (m["aw"] as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToWinner) },
            kongSettlements = (m["ks"] as? List<Any?>).orEmpty().mapNotNull { (it as? Map<String, Any?>)?.let(::mapToKong) },
            openingSpecials = (m["os"] as? List<Any?>).orEmpty().mapNotNull { oe ->
                val om = oe as? Map<String, Any?> ?: return@mapNotNull null
                val seat = enumOrNull<Seat>(om["s"]) ?: return@mapNotNull null
                OpeningSpecial(seat, (om["n"] as? String).orEmpty(), (om["b"] as? Number)?.toInt() ?: 0)
            },
            settlement = (m["st"] as? Map<String, Any?>)?.let(::mapToSettlement),
            turnCounter = (m["tc"] as? Number)?.toInt() ?: 0,
            totalDeckSize = (m["tds"] as? Number)?.toInt() ?: 136
        )
    }
}

/** Pure-Kotlin JSON codec used by LanProtocol (zero Android framework dependency). */
private object LanJson {
    fun stringify(value: Any?): String = buildString { writeValue(this, value) }

    private fun writeValue(sb: StringBuilder, value: Any?) {
        when (value) {
            null -> sb.append("null")
            is Boolean, is Number -> sb.append(value.toString())
            is String -> writeString(sb, value)
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, v) in value) {
                    if (!first) sb.append(',')
                    first = false
                    writeString(sb, k.toString())
                    sb.append(':')
                    writeValue(sb, v)
                }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('[')
                var first = true
                for (item in value) {
                    if (!first) sb.append(',')
                    first = false
                    writeValue(sb, item)
                }
                sb.append(']')
            }
            else -> writeString(sb, value.toString())
        }
    }

    private fun writeString(sb: StringBuilder, s: String) {
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
    }

    fun parse(input: String): Any? {
        val p = Parser(input)
        val v = p.parseValue()
        p.skipWs()
        if (!p.atEnd()) throw IllegalArgumentException("Trailing JSON")
        return v
    }

    private class Parser(private val s: String) {
        private var pos = 0
        fun atEnd() = pos >= s.length
        fun skipWs() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        fun parseValue(): Any? {
            skipWs()
            if (atEnd()) throw IllegalArgumentException("EOF")
            return when (val ch = s[pos]) {
                '{' -> parseObj()
                '[' -> parseArr()
                '"' -> parseStr()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                '-', in '0'..'9' -> parseNum()
                else -> throw IllegalArgumentException("Bad char $ch at $pos")
            }
        }

        private fun parseObj(): Map<String, Any?> {
            pos++
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (!atEnd() && s[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                val k = parseStr()
                skipWs()
                if (atEnd() || s[pos++] != ':') throw IllegalArgumentException("Expected :")
                map[k] = parseValue()
                skipWs()
                when (s[pos++]) {
                    ',' -> continue
                    '}' -> return map
                    else -> throw IllegalArgumentException("Expected , or }")
                }
            }
        }

        private fun parseArr(): List<Any?> {
            pos++
            val list = ArrayList<Any?>()
            skipWs()
            if (!atEnd() && s[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWs()
                when (s[pos++]) {
                    ',' -> continue
                    ']' -> return list
                    else -> throw IllegalArgumentException("Expected , or ]")
                }
            }
        }

        private fun parseStr(): String {
            pos++
            val sb = StringBuilder()
            while (!atEnd()) {
                val ch = s[pos++]
                if (ch == '"') return sb.toString()
                if (ch == '\\') {
                    when (val esc = s[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            sb.append(s.substring(pos, pos + 4).toInt(16).toChar())
                            pos += 4
                        }
                        else -> throw IllegalArgumentException("Bad esc $esc")
                    }
                } else {
                    sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun lit(text: String, value: Any?): Any? {
            if (!s.startsWith(text, pos)) throw IllegalArgumentException("Expected $text")
            pos += text.length
            return value
        }

        private fun parseNum(): Number {
            val start = pos
            if (s[pos] == '-') pos++
            while (pos < s.length && s[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < s.length && s[pos] == '.') {
                isFloat = true
                pos++
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            val token = s.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLong()
        }
    }
}
