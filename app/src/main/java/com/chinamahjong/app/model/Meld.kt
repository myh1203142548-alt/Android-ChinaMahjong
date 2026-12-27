package com.chinamahjong.app.model

enum class MeldType(val chineseLabel: String) {
    CHI("吃"),
    PONG("碰"),
    EXPOSED_KONG("明杠"),
    CONCEALED_KONG("暗杠"),
    ADDED_KONG("补杠");

    val isKong: Boolean
        get() = this == EXPOSED_KONG || this == CONCEALED_KONG || this == ADDED_KONG

    val isOpen: Boolean
        get() = this != CONCEALED_KONG
}

data class Meld(
    val type: MeldType,
    val tiles: List<TileInstance>,
    val fromSeat: Seat? = null,
    val claimedTile: TileInstance? = null
) {
    val primaryType: TileType
        get() = tiles.first().type
}
