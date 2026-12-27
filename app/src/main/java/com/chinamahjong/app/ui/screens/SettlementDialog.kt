package com.chinamahjong.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chinamahjong.app.model.GameTableState
import com.chinamahjong.app.model.MeldType
import com.chinamahjong.app.model.RoundSettlement
import com.chinamahjong.app.model.RuleCatalog
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.Seat
import com.chinamahjong.app.ui.components.MahjongTileView
import com.chinamahjong.app.ui.theme.MahjongColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettlementDialog(
    state: GameTableState,
    settlement: RoundSettlement,
    humanBankroll: Int,
    localSeat: Seat = Seat.SOUTH,
    isLanClient: Boolean = false,
    onNextRound: () -> Unit,
    onBackToLobby: () -> Unit
) {
    val ruleInfo = RuleCatalog.get(settlement.ruleSetId)
    val humanDelta = settlement.totalDeltaBySeat[localSeat] ?: 0
    val headerText = when {
        settlement.isDraw -> settlement.drawReason ?: "流局"
        settlement.winners.any { it.seat == localSeat } -> "恭喜胡牌!"
        else -> "本局结算"
    }
    val headerColor = when {
        humanDelta > 0 -> MahjongColors.ImperialGold
        humanDelta < 0 -> MahjongColors.NegativeDelta
        else -> MahjongColors.TextPrimary
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .fillMaxHeight(0.88f)
                .clip(RoundedCornerShape(18.dp))
                .background(MahjongColors.CardDark)
                .border(2.dp, MahjongColors.ImperialGold.copy(alpha = 0.8f), RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = headerText,
                            color = headerColor,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "${ruleInfo.chineseName} · 第${settlement.roundNumber}局",
                            color = MahjongColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = "当前银两: $humanBankroll",
                        color = MahjongColors.ImperialGold,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Winners Showcase
                    for (winner in settlement.winners) {
                        val seatName = state.player(winner.seat).name
                        val winTag = buildString {
                            if (settlement.ruleSetId == RuleSetId.SICHUAN_XUEZHAN) append("第${winner.winOrder}胡 · ")
                            append(if (winner.isZiMo) "自摸" else "接炮(${winner.fromSeat?.let { state.player(it).name } ?: ""})")
                            if (winner.isRobKong) append(" · 抢杠胡")
                            if (winner.isKongFlower) append(" · 杠上花")
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0B2920))
                                .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(12.dp))
                                .padding(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$seatName  [$winTag]",
                                    color = MahjongColors.ImperialGold,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${winner.totalFan}番",
                                    color = MahjongColors.PositiveDelta,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Winning Hand + Melds + Winning Tile
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                for (m in winner.melds) {
                                    for (t in m.tiles) {
                                        MahjongTileView(
                                            tileType = t.type,
                                            width = 23.dp,
                                            height = 32.dp,
                                            dimmed = m.type == MeldType.CONCEALED_KONG
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                for (t in winner.handTiles) {
                                    MahjongTileView(
                                        tileType = t.type,
                                        width = 25.dp,
                                        height = 35.dp,
                                        isWildcard = t.type == state.wildcardType
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                MahjongTileView(
                                    tileType = winner.winningTile.type,
                                    width = 27.dp,
                                    height = 37.dp,
                                    isSelected = true,
                                    isWildcard = winner.winningTile.type == state.wildcardType
                                )
                            }

                            Spacer(modifier = Modifier.height(7.dp))

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                for (fan in winner.fans) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFF164A3B))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        val txt = if (fan.fan > 0) "${fan.name} +${fan.fan}番" else fan.name
                                        Text(txt, color = MahjongColors.TextPrimary, fontSize = 11.sp)
                                    }
                                }
                            }

                            // Horse / Bird results
                            if (winner.horseResults.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val label = if (settlement.ruleSetId == RuleSetId.CHANGSHA_MAHJONG) "扎鸟:" else "买马:"
                                    Text(label, color = MahjongColors.ImperialGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    for (hr in winner.horseResults) {
                                        MahjongTileView(
                                            tileType = hr.tile.type,
                                            width = 22.dp,
                                            height = 30.dp,
                                            isSelected = hr.isHit,
                                            dimmed = !hr.isHit
                                        )
                                    }
                                    val hitCnt = winner.horseResults.count { it.isHit }
                                    Text(
                                        text = if (hitCnt > 0) "中${hitCnt}张!" else "未中",
                                        color = if (hitCnt > 0) MahjongColors.PositiveDelta else MahjongColors.TextMuted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Kong settlements & Opening specials & Sichuan endgame adjustments
                    if (settlement.kongSettlements.isNotEmpty() ||
                        settlement.openingSpecials.isNotEmpty() ||
                        settlement.endgameAdjustments.isNotEmpty()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF0A241D))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text("附加结算", color = MahjongColors.ImperialGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            for (sp in settlement.openingSpecials) {
                                Text(
                                    text = "• ${state.player(sp.seat).name} ${sp.name} (+${sp.bonusPoints * 3}分)",
                                    color = MahjongColors.TextPrimary,
                                    fontSize = 11.sp
                                )
                            }
                            for (k in settlement.kongSettlements) {
                                val gain = k.deltaBySeat[k.kongSeat] ?: 0
                                Text(
                                    text = "• ${state.player(k.kongSeat).name} ${k.label} (+$gain 分)",
                                    color = MahjongColors.TextPrimary,
                                    fontSize = 11.sp
                                )
                            }
                            for (msg in settlement.endgameAdjustments) {
                                Text("• $msg", color = MahjongColors.TextMuted, fontSize = 11.sp)
                            }
                        }
                    }

                    // 4-Seat Score Table
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0B2920))
                            .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(10.dp))
                    ) {
                        Seat.entries.forEachIndexed { idx, seat ->
                            val delta = settlement.totalDeltaBySeat[seat] ?: 0
                            val total = settlement.finalScores[seat] ?: 0
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = state.player(seat).name,
                                    color = if (seat == localSeat) MahjongColors.ImperialGold else MahjongColors.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    val deltaStr = if (delta > 0) "+$delta" else "$delta"
                                    val deltaCol = when {
                                        delta > 0 -> MahjongColors.PositiveDelta
                                        delta < 0 -> MahjongColors.NegativeDelta
                                        else -> MahjongColors.TextMuted
                                    }
                                    Text(
                                        text = deltaStr,
                                        color = deltaCol,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "总分 $total",
                                        color = MahjongColors.TextMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            if (idx < 3) HorizontalDivider(color = Color(0xFF194538))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Footer Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = onBackToLobby) {
                        Text(if (isLanClient) "离开房间" else "返回大厅", color = MahjongColors.TextPrimary)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    if (isLanClient) {
                        Text(
                            text = "等待房主开始下一局...",
                            color = MahjongColors.ImperialGold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Button(
                            onClick = onNextRound,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MahjongColors.ImperialGold,
                                contentColor = Color(0xFF231604)
                            )
                        ) {
                            Text("再来一局", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}
