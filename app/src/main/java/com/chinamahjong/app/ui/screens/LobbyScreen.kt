package com.chinamahjong.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chinamahjong.app.data.SavedGameCodec
import com.chinamahjong.app.data.SavedGameSnapshot
import com.chinamahjong.app.model.AppSettings
import com.chinamahjong.app.model.PlayerProfile
import com.chinamahjong.app.model.RuleCatalog
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.RuleSetInfo
import com.chinamahjong.app.model.RuleStats
import com.chinamahjong.app.model.TileType
import com.chinamahjong.app.ui.components.MahjongTileView
import com.chinamahjong.app.ui.theme.MahjongColors

private val regionFilters = listOf("全部", "西南", "全国", "华南", "华东", "华中", "东北", "华北")

@Composable
fun LobbyScreen(
    selectedRegion: String,
    profile: PlayerProfile,
    settings: AppSettings,
    savedGame: SavedGameSnapshot? = null,
    onSelectRegion: (String) -> Unit,
    onStartGame: (RuleSetId) -> Unit,
    onResumeSavedGame: () -> Unit = {},
    onAbandonSavedGame: () -> Unit = {},
    onOpenRules: (RuleSetId) -> Unit,
    onOpenLanLobby: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenSettings: () -> Unit,
    onClaimRescue: () -> Unit
) {
    val filteredRules = if (selectedRegion == "全部") {
        RuleCatalog.allRuleSets
    } else {
        RuleCatalog.allRuleSets.filter { it.regionLabel.contains(selectedRegion) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MahjongTileView(
                    tileType = TileType.DRAGON_RED,
                    width = 28.dp,
                    height = 38.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "中华麻将馆",
                            color = MahjongColors.ImperialGold,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF164F3E))
                                .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "单机 · 局域网联机",
                                color = MahjongColors.PositiveDelta,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        text = "AI难度: ${settings.aiDifficulty.chineseName} · 底分倍数: ${settings.baseStakeMultiplier}x · 胜率 ${profile.overallWinRatePercent}%",
                        color = MahjongColors.TextMuted,
                        fontSize = 11.sp
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Bankroll pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(MahjongColors.WoodMahoganyDark)
                        .border(1.dp, MahjongColors.WoodGoldTrim, RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("银两 ", color = MahjongColors.TextMuted, fontSize = 11.sp)
                    Text(
                        text = "${profile.bankroll}",
                        color = MahjongColors.ImperialGold,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (profile.bankroll < 500) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MahjongColors.CinnabarRed)
                                .clickable { onClaimRescue() }
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text("领救济+3000", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                HeaderIconButton(
                    icon = Icons.Default.Wifi,
                    label = "局域网",
                    onClick = onOpenLanLobby
                )
                HeaderIconButton(
                    icon = Icons.Default.BarChart,
                    label = "战绩",
                    onClick = onOpenStats
                )
                HeaderIconButton(
                    icon = Icons.Default.Settings,
                    label = "设置",
                    onClick = onOpenSettings
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Region Filter Bar
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(regionFilters) { region ->
                val selected = region == selectedRegion
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (selected) MahjongColors.ImperialGold else Color(0xFF0C362B)
                        )
                        .border(
                            1.dp,
                            if (selected) MahjongColors.ImperialGold else MahjongColors.CardBorder,
                            RoundedCornerShape(16.dp)
                        )
                        .clickable { onSelectRegion(region) }
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = region,
                        color = if (selected) Color(0xFF231604) else MahjongColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (savedGame != null) {
            SavedGameBanner(
                savedGame = savedGame,
                onResume = onResumeSavedGame,
                onAbandon = onAbandonSavedGame
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Regional Rulesets Grid
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 270.dp),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filteredRules, key = { it.id.name }) { info ->
                val stats = profile.statsByRule[info.id] ?: RuleStats(info.id)
                RuleSetCard(
                    info = info,
                    stats = stats,
                    hasSavedMatch = savedGame?.state?.ruleSetId == info.id,
                    onStart = { onStartGame(info.id) },
                    onOpenRules = { onOpenRules(info.id) }
                )
            }
        }
    }
}

@Composable
private fun SavedGameBanner(
    savedGame: SavedGameSnapshot,
    onResume: () -> Unit,
    onAbandon: () -> Unit
) {
    val state = savedGame.state
    val ruleInfo = RuleCatalog.get(state.ruleSetId)
    val savedTime = SavedGameCodec.formatSavedTime(savedGame.savedAtMs)
    val detailParts = buildList {
        add("余 ${state.remainingWallCount} 张")
        add(SavedGameCodec.phaseDisplayLabel(state))
        if (savedTime.isNotEmpty()) add(savedTime)
    }.joinToString(" · ")

    var showAbandonConfirm by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF2F210A), Color(0xFF143C30))
                )
            )
            .border(1.2.dp, MahjongColors.ImperialGold, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(MahjongColors.CinnabarRed)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "残局",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${ruleInfo.chineseName} · 第${state.roundNumber}局",
                color = MahjongColors.ImperialGold,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = detailParts,
                color = MahjongColors.TextMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { showAbandonConfirm = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MahjongColors.CardBorder)
            ) {
                Text("放弃", color = MahjongColors.TextMuted, fontSize = 11.sp)
            }
            Button(
                onClick = onResume,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MahjongColors.ImperialGold,
                    contentColor = Color(0xFF231604)
                )
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text("继续残局", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }

    if (showAbandonConfirm) {
        AlertDialog(
            onDismissRequest = { showAbandonConfirm = false },
            containerColor = MahjongColors.CardDark,
            titleContentColor = MahjongColors.ImperialGold,
            textContentColor = MahjongColors.TextPrimary,
            title = { Text("确定放弃当前残局？", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "放弃后将清除「${ruleInfo.chineseName} · 第${state.roundNumber}局」的进度（不影响历史战绩与银两）。",
                    fontSize = 13.sp,
                    color = MahjongColors.TextMuted
                )
            },
            dismissButton = {
                TextButton(onClick = { showAbandonConfirm = false }) {
                    Text("取消", color = MahjongColors.TextPrimary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAbandonConfirm = false
                        onAbandon()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MahjongColors.CrimsonButton,
                        contentColor = Color.White
                    )
                ) {
                    Text("确认放弃", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun HeaderIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF103B2F))
            .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MahjongColors.ImperialGold,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, color = MahjongColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleSetCard(
    info: RuleSetInfo,
    stats: RuleStats,
    hasSavedMatch: Boolean = false,
    onStart: () -> Unit,
    onOpenRules: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF124033), Color(0xFF0A2A21))
                )
            )
            .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(MahjongColors.CinnabarRed)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = info.regionLabel,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = info.chineseName,
                        color = MahjongColors.ImperialGold,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (hasSavedMatch) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(MahjongColors.ImperialGoldSoft)
                                .border(1.dp, MahjongColors.ImperialGold, RoundedCornerShape(5.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "残局中",
                                color = MahjongColors.ImperialGold,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        text = "底分 ${info.baseScoreDefault}",
                        color = MahjongColors.TextMuted,
                        fontSize = 10.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = info.tagline,
                color = MahjongColors.TextPrimary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(7.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (badge in info.highlightBadges) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF1A5242))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(text = badge, color = Color(0xFFD7EDE2), fontSize = 10.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(9.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (stats.gamesPlayed == 0) {
                    "尚未开局"
                } else {
                    "${stats.gamesPlayed}局 · 胜率${stats.winRatePercent}% · 最高${stats.highestFan}番"
                },
                color = MahjongColors.TextMuted,
                fontSize = 10.sp
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = onOpenRules,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MahjongColors.CardBorder)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MahjongColors.TextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("规则", color = MahjongColors.TextPrimary, fontSize = 11.sp)
                }

                Button(
                    onClick = onStart,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MahjongColors.ImperialGold,
                        contentColor = Color(0xFF231604)
                    )
                ) {
                    Text("开局", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}
