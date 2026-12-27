package com.chinamahjong.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.chinamahjong.app.model.AiDifficulty
import com.chinamahjong.app.model.AppSettings
import com.chinamahjong.app.model.GameSpeed
import com.chinamahjong.app.ui.theme.MahjongColors

@Composable
fun SettingsDialog(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onOpenBackup: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.68f)
                .clip(RoundedCornerShape(18.dp))
                .background(MahjongColors.CardDark)
                .border(1.5.dp, MahjongColors.ImperialGold.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                .padding(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "牌局设置",
                    color = MahjongColors.ImperialGold,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                // AI Difficulty
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("AI 对手强度", color = MahjongColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (diff in AiDifficulty.entries) {
                            OptionChip(
                                label = diff.chineseName,
                                selected = settings.aiDifficulty == diff,
                                onClick = { onUpdateSettings { it.copy(aiDifficulty = diff) } }
                            )
                        }
                    }
                    Text(
                        text = settings.aiDifficulty.description,
                        color = MahjongColors.TextMuted,
                        fontSize = 11.sp
                    )
                }

                // Game Speed & Stake Multiplier
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("出牌节奏", color = MahjongColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (sp in GameSpeed.entries) {
                                OptionChip(
                                    label = sp.chineseName,
                                    selected = settings.gameSpeed == sp,
                                    onClick = { onUpdateSettings { it.copy(gameSpeed = sp) } }
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("底分倍率", color = MahjongColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (mult in listOf(1, 2, 3, 5)) {
                                OptionChip(
                                    label = "${mult}x",
                                    selected = settings.baseStakeMultiplier == mult,
                                    onClick = { onUpdateSettings { it.copy(baseStakeMultiplier = mult) } }
                                )
                            }
                        }
                    }
                }

                // Toggles
                SettingToggleRow(
                    label = "牌桌音效（离线合成竹牌碰撞声）",
                    checked = settings.soundEnabled,
                    onCheckedChange = { onUpdateSettings { s -> s.copy(soundEnabled = it) } }
                )
                SettingToggleRow(
                    label = "震动触感反馈",
                    checked = settings.hapticsEnabled,
                    onCheckedChange = { onUpdateSettings { s -> s.copy(hapticsEnabled = it) } }
                )
                SettingToggleRow(
                    label = "智能听牌提示（高亮可听出牌与剩余张数）",
                    checked = settings.showTingHints,
                    onCheckedChange = { onUpdateSettings { s -> s.copy(showTingHints = it) } }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "卸载重装与换手机保留战绩",
                        color = MahjongColors.TextMuted,
                        fontSize = 12.sp
                    )
                    OutlinedButton(
                        onClick = onOpenBackup,
                        border = BorderStroke(1.dp, MahjongColors.ImperialGold.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = "对战数据备份 / 迁移",
                            color = MahjongColors.ImperialGold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MahjongColors.ImperialGold,
                        contentColor = Color(0xFF231604)
                    )
                ) {
                    Text("完成", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MahjongColors.ImperialGold else Color(0xFF0B2920))
            .border(
                1.dp,
                if (selected) MahjongColors.ImperialGold else MahjongColors.CardBorder,
                RoundedCornerShape(10.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF231604) else MahjongColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
        )
    }
}

@Composable
private fun SettingToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = MahjongColors.TextPrimary, fontSize = 12.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF231604),
                checkedTrackColor = MahjongColors.ImperialGold
            )
        )
    }
}
