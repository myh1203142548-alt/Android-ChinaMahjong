package com.chinamahjong.app.model

enum class TileSuit(val chineseName: String, val shortChar: String) {
    WAN("万子", "万"),
    TIAO("条子", "条"),
    TONG("筒子", "筒"),
    WIND("风牌", "风"),
    DRAGON("箭牌", "箭"),
    FLOWER("花牌", "花");

    val isNumericSuit: Boolean
        get() = this == WAN || this == TIAO || this == TONG
}

enum class TileType(
    val suit: TileSuit,
    val rank: Int,
    val shortLabel: String
) {
    // 0..8 万
    WAN_1(TileSuit.WAN, 1, "一万"),
    WAN_2(TileSuit.WAN, 2, "二万"),
    WAN_3(TileSuit.WAN, 3, "三万"),
    WAN_4(TileSuit.WAN, 4, "四万"),
    WAN_5(TileSuit.WAN, 5, "五万"),
    WAN_6(TileSuit.WAN, 6, "六万"),
    WAN_7(TileSuit.WAN, 7, "七万"),
    WAN_8(TileSuit.WAN, 8, "八万"),
    WAN_9(TileSuit.WAN, 9, "九万"),

    // 9..17 条
    TIAO_1(TileSuit.TIAO, 1, "一条"),
    TIAO_2(TileSuit.TIAO, 2, "二条"),
    TIAO_3(TileSuit.TIAO, 3, "三条"),
    TIAO_4(TileSuit.TIAO, 4, "四条"),
    TIAO_5(TileSuit.TIAO, 5, "五条"),
    TIAO_6(TileSuit.TIAO, 6, "六条"),
    TIAO_7(TileSuit.TIAO, 7, "七条"),
    TIAO_8(TileSuit.TIAO, 8, "八条"),
    TIAO_9(TileSuit.TIAO, 9, "九条"),

    // 18..26 筒
    TONG_1(TileSuit.TONG, 1, "一筒"),
    TONG_2(TileSuit.TONG, 2, "二筒"),
    TONG_3(TileSuit.TONG, 3, "三筒"),
    TONG_4(TileSuit.TONG, 4, "四筒"),
    TONG_5(TileSuit.TONG, 5, "五筒"),
    TONG_6(TileSuit.TONG, 6, "六筒"),
    TONG_7(TileSuit.TONG, 7, "七筒"),
    TONG_8(TileSuit.TONG, 8, "八筒"),
    TONG_9(TileSuit.TONG, 9, "九筒"),

    // 27..30 风
    WIND_EAST(TileSuit.WIND, 1, "东风"),
    WIND_SOUTH(TileSuit.WIND, 2, "南风"),
    WIND_WEST(TileSuit.WIND, 3, "西风"),
    WIND_NORTH(TileSuit.WIND, 4, "北风"),

    // 31..33 箭
    DRAGON_RED(TileSuit.DRAGON, 1, "红中"),
    DRAGON_GREEN(TileSuit.DRAGON, 2, "发财"),
    DRAGON_WHITE(TileSuit.DRAGON, 3, "白板"),

    // 34..41 花
    FLOWER_SPRING(TileSuit.FLOWER, 1, "春"),
    FLOWER_SUMMER(TileSuit.FLOWER, 2, "夏"),
    FLOWER_AUTUMN(TileSuit.FLOWER, 3, "秋"),
    FLOWER_WINTER(TileSuit.FLOWER, 4, "冬"),
    FLOWER_PLUM(TileSuit.FLOWER, 5, "梅"),
    FLOWER_ORCHID(TileSuit.FLOWER, 6, "兰"),
    FLOWER_BAMBOO(TileSuit.FLOWER, 7, "竹"),
    FLOWER_CHRYSANTHEMUM(TileSuit.FLOWER, 8, "菊");

    val isSuited: Boolean
        get() = suit.isNumericSuit

    val isHonor: Boolean
        get() = suit == TileSuit.WIND || suit == TileSuit.DRAGON

    val isFlower: Boolean
        get() = suit == TileSuit.FLOWER

    val isTerminal: Boolean
        get() = isSuited && (rank == 1 || rank == 9)

    val isTerminalOrHonor: Boolean
        get() = isTerminal || isHonor

    val is258: Boolean
        get() = isSuited && (rank == 2 || rank == 5 || rank == 8)

    fun nextInSuit(): TileType? {
        if (!isSuited || rank >= 9) return null
        return entries[ordinal + 1]
    }

    fun prevInSuit(): TileType? {
        if (!isSuited || rank <= 1) return null
        return entries[ordinal - 1]
    }

    fun nextCyclicTile(): TileType {
        return when (suit) {
            TileSuit.WAN -> if (rank == 9) WAN_1 else entries[ordinal + 1]
            TileSuit.TIAO -> if (rank == 9) TIAO_1 else entries[ordinal + 1]
            TileSuit.TONG -> if (rank == 9) TONG_1 else entries[ordinal + 1]
            TileSuit.WIND -> when (this) {
                WIND_EAST -> WIND_SOUTH
                WIND_SOUTH -> WIND_WEST
                WIND_WEST -> WIND_NORTH
                else -> WIND_EAST
            }
            TileSuit.DRAGON -> when (this) {
                DRAGON_RED -> DRAGON_GREEN
                DRAGON_GREEN -> DRAGON_WHITE
                else -> DRAGON_RED
            }
            TileSuit.FLOWER -> this
        }
    }

    companion object {
        const val PLAYABLE_COUNT = 34
        val allPlayable: List<TileType> = entries.take(PLAYABLE_COUNT)
        val allFlowers: List<TileType> = entries.drop(PLAYABLE_COUNT)

        fun fromSuitAndRank(suit: TileSuit, rank: Int): TileType? {
            return when (suit) {
                TileSuit.WAN -> if (rank in 1..9) entries[rank - 1] else null
                TileSuit.TIAO -> if (rank in 1..9) entries[9 + rank - 1] else null
                TileSuit.TONG -> if (rank in 1..9) entries[18 + rank - 1] else null
                TileSuit.WIND -> if (rank in 1..4) entries[27 + rank - 1] else null
                TileSuit.DRAGON -> if (rank in 1..3) entries[31 + rank - 1] else null
                TileSuit.FLOWER -> if (rank in 1..8) entries[34 + rank - 1] else null
            }
        }
    }
}

data class TileInstance(
    val id: Int,
    val type: TileType
)

fun List<TileInstance>.sortedHand(
    wildcardType: TileType? = null,
    voidSuit: TileSuit? = null
): List<TileInstance> {
    return sortedWith(
        compareBy<TileInstance>(
            { if (wildcardType != null && it.type == wildcardType) 0 else 1 },
            { if (voidSuit != null && it.type.suit == voidSuit) 2 else 1 },
            { it.type.ordinal },
            { it.id }
        )
    )
}
