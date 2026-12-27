package com.chinamahjong.app.network

import com.chinamahjong.app.model.AiDifficulty
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.Seat

enum class LanRole {
    NONE,
    HOST,
    CLIENT
}

data class LanSeatSlot(
    val seat: Seat,
    val nickname: String,
    val isHuman: Boolean,
    val isHost: Boolean,
    val isConnected: Boolean
)

data class LanRoomSnapshot(
    val roomName: String,
    val ruleSetId: RuleSetId,
    val baseStakeMultiplier: Int,
    val aiDifficulty: AiDifficulty,
    val hostIp: String,
    val hostPort: Int,
    val inGame: Boolean,
    val slots: List<LanSeatSlot>
) {
    val humanCount: Int
        get() = slots.count { it.isHuman && it.isConnected }
}

data class DiscoveredRoom(
    val roomName: String,
    val hostName: String,
    val hostIp: String,
    val hostPort: Int,
    val ruleSetId: RuleSetId,
    val humanCount: Int,
    val maxPlayers: Int,
    val inGame: Boolean,
    val lastSeenMs: Long
)

data class LanUiState(
    val role: LanRole = LanRole.NONE,
    val localSeat: Seat = Seat.SOUTH,
    val roomSnapshot: LanRoomSnapshot? = null,
    val discoveredRooms: List<DiscoveredRoom> = emptyList(),
    val localIpAddresses: List<String> = emptyList(),
    val isScanning: Boolean = false,
    val isConnecting: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)
