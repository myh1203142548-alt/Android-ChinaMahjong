package com.chinamahjong.app.engine

import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.TileInstance
import com.chinamahjong.app.model.TileType
import kotlin.random.Random

object DeckBuilder {

    fun buildDeck(ruleSetId: RuleSetId, seed: Long? = null): List<TileInstance> {
        val types = mutableListOf<TileType>()
        when (ruleSetId) {
            RuleSetId.SICHUAN_XUEZHAN,
            RuleSetId.CHANGSHA_MAHJONG -> {
                for (i in 0 until 27) {
                    repeat(4) { types.add(TileType.entries[i]) }
                }
            }
            RuleSetId.HONGZHONG_LAIZI -> {
                for (i in 0 until 27) {
                    repeat(4) { types.add(TileType.entries[i]) }
                }
                repeat(4) { types.add(TileType.DRAGON_RED) }
            }
            RuleSetId.GUANGDONG_TUIDAOHU,
            RuleSetId.DONGBEI_MAHJONG,
            RuleSetId.BEIJING_MAHJONG -> {
                for (type in TileType.allPlayable) {
                    repeat(4) { types.add(type) }
                }
            }
            RuleSetId.GUOBIAO,
            RuleSetId.SHANGHAI_QIAOMA -> {
                for (type in TileType.allPlayable) {
                    repeat(4) { types.add(type) }
                }
                for (flower in TileType.allFlowers) {
                    types.add(flower)
                }
            }
        }

        val instances = types.mapIndexed { index, type -> TileInstance(id = index, type = type) }
        val rng = if (seed != null) Random(seed) else Random.Default
        return instances.shuffled(rng)
    }

    fun determineWildcardType(ruleSetId: RuleSetId, indicatorTile: TileType?): TileType? {
        return when (ruleSetId) {
            RuleSetId.HONGZHONG_LAIZI -> TileType.DRAGON_RED
            RuleSetId.BEIJING_MAHJONG -> indicatorTile?.nextCyclicTile()
            else -> null
        }
    }
}
