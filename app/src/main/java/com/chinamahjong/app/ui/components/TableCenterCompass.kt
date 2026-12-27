package com.chinamahjong.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chinamahjong.app.model.GameTableState
import com.chinamahjong.app.model.RuleCatalog
import com.chinamahjong.app.model.Seat
import com.chinamahjong.app.ui.theme.MahjongColors

@Composable
fun TableCenterCompass(
    state: GameTableState,
    localSeat: Seat = Seat.SOUTH,
    modifier: Modifier = Modifier
) {
    val ruleInfo = RuleCatalog.get(state.ruleSetId)
    val bottomSeat = localSeat
    val rightSeat = bottomSeat.nextCounterClockwise()
    val topSeat = rightSeat.nextCounterClockwise()
    val leftSeat = topSeat.nextCounterClockwise()
    Box(
        modifier = modifier
            .size(146.dp, 106.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.verticalGradient(
                    listOf(MahjongColors.WoodMahogany, MahjongColors.WoodMahoganyDark)
                )
            )
            .border(1.5.dp, MahjongColors.WoodGoldTrim.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(4.dp)
    ) {
        // Top edge indicator
        SeatEdgeChip(
            label = topSeat.windLabel,
            isTurn = state.currentTurnSeat == topSeat,
            isDealer = state.dealerSeat == topSeat,
            modifier = Modifier.align(Alignment.TopCenter)
        )
        // Bottom edge indicator
        SeatEdgeChip(
            label = bottomSeat.windLabel,
            isTurn = state.currentTurnSeat == bottomSeat,
            isDealer = state.dealerSeat == bottomSeat,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
        // Left edge indicator
        SeatEdgeChip(
            label = leftSeat.windLabel,
            isTurn = state.currentTurnSeat == leftSeat,
            isDealer = state.dealerSeat == leftSeat,
            modifier = Modifier.align(Alignment.CenterStart)
        )
        // Right edge indicator
        SeatEdgeChip(
            label = rightSeat.windLabel,
            isTurn = state.currentTurnSeat == rightSeat,
            isDealer = state.dealerSeat == rightSeat,
            modifier = Modifier.align(Alignment.CenterEnd)
        )

        // Center inner well
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .clip(RoundedCornerShape(7.dp))
                .background(Color(0xFF0A241C))
                .border(1.dp, Color(0xFF285848), RoundedCornerShape(7.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "余 ${state.remainingWallCount} 张",
                color = MahjongColors.ImperialGold,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${ruleInfo.regionLabel}·第${state.roundNumber}局",
                color = MahjongColors.TextMuted,
                fontSize = 8.sp,
                lineHeight = 10.sp
            )
            if (state.indicatorTile != null && state.wildcardType != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "混",
                        color = Color(0xFFFF8A80),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    MahjongTileView(
                        tileType = state.wildcardType,
                        width = 15.dp,
                        height = 20.dp,
                        isWildcard = true,
                        wildcardLabel = "混"
                    )
                }
            }
        }
    }
}

@Composable
private fun SeatEdgeChip(
    label: String,
    isTurn: Boolean,
    isDealer: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = when {
        isTurn -> MahjongColors.ImperialGold
        isDealer -> Color(0xFF8C2D25)
        else -> Color(0xFF1A3A30)
    }
    val fg = if (isTurn) Color(0xFF231604) else Color.White
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (isDealer) "$label·庄" else label,
            color = fg,
            fontSize = 8.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
