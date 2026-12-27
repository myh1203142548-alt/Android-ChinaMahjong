package com.chinamahjong.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chinamahjong.app.model.TingTileInfo
import com.chinamahjong.app.ui.theme.MahjongColors

@Composable
fun TingHintOverlay(
    waits: List<TingTileInfo>,
    prefixLabel: String,
    modifier: Modifier = Modifier
) {
    if (waits.isEmpty()) return

    val totalRemain = waits.sumOf { it.remainingCount }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xE608241C))
            .border(1.dp, MahjongColors.ImperialGold.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Column {
            Text(
                text = prefixLabel,
                color = MahjongColors.ImperialGold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "共剩${totalRemain}张",
                color = MahjongColors.TextMuted,
                fontSize = 9.sp
            )
        }
        Spacer(modifier = Modifier.width(2.dp))
        for (wait in waits.take(10)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF10382D))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                MahjongTileView(
                    tileType = wait.tileType,
                    width = 22.dp,
                    height = 30.dp
                )
                Column {
                    Text(
                        text = "${wait.maxFan}番",
                        color = MahjongColors.ImperialGold,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "剩${wait.remainingCount}",
                        color = if (wait.remainingCount > 0) MahjongColors.TextPrimary else MahjongColors.NegativeDelta,
                        fontSize = 9.sp
                    )
                }
            }
        }
        if (waits.size > 10) {
            Text(
                text = "+${waits.size - 10}种",
                color = MahjongColors.ImperialGold,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
