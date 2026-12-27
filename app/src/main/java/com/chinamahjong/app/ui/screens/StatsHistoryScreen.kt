package com.chinamahjong.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chinamahjong.app.model.PlayerProfile
import com.chinamahjong.app.model.RuleCatalog
import com.chinamahjong.app.model.RuleStats
import com.chinamahjong.app.ui.theme.MahjongColors

@Composable
fun StatsHistoryScreen(
    profile: PlayerProfile,
    onBack: () -> Unit,
    onOpenBackup: () -> Unit,
    onClearStats: () -> Unit
) {
    var showClearConfirm by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0E382D))
                        .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(10.dp))
                        .clickable { onBack() }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = MahjongColors.TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("返回", color = MahjongColors.TextPrimary, fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "战绩与对局记录",
                    color = MahjongColors.ImperialGold,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "总局数 ${profile.totalGames} · 胜局 ${profile.totalWins} (${profile.overallWinRatePercent}%) · 银两 ${profile.bankroll}",
                    color = MahjongColors.TextPrimary,
                    fontSize = 11.sp
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MahjongColors.ImperialGold)
                        .clickable { onOpenBackup() }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudUpload,
                        contentDescription = "备份与迁移",
                        tint = Color(0xFF231604),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("备份/迁移", color = Color(0xFF231604), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
                TextButton(onClick = { showClearConfirm = true }) {
                    Text("重置战绩", color = MahjongColors.NegativeDelta, fontSize = 12.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left: Per-Ruleset Stats
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MahjongColors.PanelDark)
                    .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = "各地区玩法统计",
                    color = MahjongColors.ImperialGold,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(RuleCatalog.allRuleSets) { info ->
                        val st = profile.statsByRule[info.id] ?: RuleStats(info.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF0E342A))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(info.chineseName, color = MahjongColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${st.gamesPlayed}局 · 胜${st.wins}(自摸${st.ziMoWins}) · 最高${st.highestFan}番",
                                    color = MahjongColors.TextMuted,
                                    fontSize = 10.sp
                                )
                            }
                            val netStr = if (st.netScore > 0) "+${st.netScore}" else "${st.netScore}"
                            Text(
                                text = netStr,
                                color = when {
                                    st.netScore > 0 -> MahjongColors.PositiveDelta
                                    st.netScore < 0 -> MahjongColors.NegativeDelta
                                    else -> MahjongColors.TextMuted
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }

            // Right: Recent 20 Rounds History
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MahjongColors.PanelDark)
                    .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = "最近对局明细",
                    color = MahjongColors.ImperialGold,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (profile.recentHistory.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("暂无对局记录，快去开一局吧！", color = MahjongColors.TextMuted, fontSize = 13.sp)
                    }
                } else {
                    LazyColumn {
                        items(profile.recentHistory) { rec ->
                            val rName = RuleCatalog.get(rec.ruleSetId).chineseName
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "$rName · ${rec.outcomeLabel}",
                                        color = MahjongColors.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${rec.topFanName} (${rec.totalFan}番)",
                                        color = MahjongColors.TextMuted,
                                        fontSize = 10.sp
                                    )
                                }
                                val dStr = if (rec.scoreDelta > 0) "+${rec.scoreDelta}" else "${rec.scoreDelta}"
                                Text(
                                    text = dStr,
                                    color = when {
                                        rec.scoreDelta > 0 -> MahjongColors.PositiveDelta
                                        rec.scoreDelta < 0 -> MahjongColors.NegativeDelta
                                        else -> MahjongColors.TextMuted
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            HorizontalDivider(color = Color(0xFF194538))
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = MahjongColors.CardDark,
            title = {
                Text("确认重置战绩？", color = MahjongColors.ImperialGold, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "重置将清空所有玩法统计和对局记录，并将银两恢复为 10000。建议重置前先导出备份。",
                    color = MahjongColors.TextPrimary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearStats()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MahjongColors.NegativeDelta)
                ) {
                    Text("确认重置", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("取消", color = MahjongColors.TextMuted)
                }
            }
        )
    }
}
