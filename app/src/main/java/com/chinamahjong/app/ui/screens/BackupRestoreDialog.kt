package com.chinamahjong.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chinamahjong.app.data.BackupCodec
import com.chinamahjong.app.data.BackupPayload
import com.chinamahjong.app.data.RestoreMode
import com.chinamahjong.app.model.PlayerProfile
import com.chinamahjong.app.ui.theme.MahjongColors

@Composable
fun BackupRestoreDialog(
    profile: PlayerProfile,
    pendingPayload: BackupPayload?,
    feedbackMessage: String?,
    feedbackIsError: Boolean,
    onExportFileClick: () -> Unit,
    onImportFileClick: () -> Unit,
    onBuildBackupCode: () -> String,
    onPreviewImportText: (String) -> Unit,
    onConfirmRestore: (RestoreMode) -> Unit,
    onCancelPendingImport: () -> Unit,
    onNotifyMessage: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var pasteInput by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .fillMaxHeight(0.92f)
                .clip(RoundedCornerShape(18.dp))
                .background(MahjongColors.CardDark)
                .border(1.5.dp, MahjongColors.ImperialGold.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp)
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
                            text = "对战数据备份与换机迁移",
                            color = MahjongColors.ImperialGold,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF0B2920))
                                .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(10.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "当前: ${profile.totalGames}局 · 银两 ${profile.bankroll}",
                                color = MahjongColors.TextMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                    TextButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("关闭", color = MahjongColors.TextMuted, fontSize = 12.sp)
                    }
                }

                // Compact Feedback Banner
                if (!feedbackMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (feedbackIsError) Color(0xFF4A1D1B) else Color(0xFF144A37)
                            )
                            .border(
                                1.dp,
                                if (feedbackIsError) MahjongColors.NegativeDelta else MahjongColors.PositiveDelta,
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = feedbackMessage,
                            color = Color.White,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (pendingPayload != null) {
                    ImportPreviewContent(
                        currentProfile = profile,
                        incoming = pendingPayload,
                        onConfirm = onConfirmRestore,
                        onCancel = onCancelPendingImport,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Left: Export / Backup Card
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MahjongColors.PanelDark)
                                .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(14.dp))
                                .padding(10.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "备份 / 导出数据",
                                color = MahjongColors.ImperialGold,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "保存全部 8 种玩法统计、银两、最近 ${BackupCodec.MAX_HISTORY_RECORDS} 局战绩及偏好设置，卸载重装或换手机可完整还原。",
                                color = MahjongColors.TextMuted,
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            )

                            Button(
                                onClick = onExportFileClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(36.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MahjongColors.ImperialGold,
                                    contentColor = Color(0xFF231604)
                                ),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FileUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("导出备份文件 (.json)", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            }

                            OutlinedButton(
                                onClick = {
                                    val code = onBuildBackupCode()
                                    clipboard.setText(AnnotatedString(code))
                                    onNotifyMessage(
                                        "已复制备份码（${code.length} 字符）到剪贴板，可发送至微信文件传输助手或备忘录保存",
                                        false
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(36.dp),
                                border = BorderStroke(1.dp, MahjongColors.ImperialGold.copy(alpha = 0.7f)),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = null,
                                    tint = MahjongColors.ImperialGold,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "一键复制备份码 (ZHMJ1)",
                                    color = MahjongColors.ImperialGold,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF0C2E24))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudDone,
                                    contentDescription = null,
                                    tint = MahjongColors.PositiveDelta,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "已开启 Android 自动云备份与手机一键换机；跨品牌换机或卸载前建议另存备份文件或备份码。",
                                    color = MahjongColors.TextMuted,
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp
                                )
                            }
                        }

                        // Right: Import / Restore Card
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MahjongColors.PanelDark)
                                .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(14.dp))
                                .padding(10.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text(
                                text = "恢复 / 导入数据",
                                color = MahjongColors.ImperialGold,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )

                            OutlinedButton(
                                onClick = onImportFileClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(36.dp),
                                border = BorderStroke(1.dp, MahjongColors.CardBorder),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FileDownload,
                                    contentDescription = null,
                                    tint = MahjongColors.PositiveDelta,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("从备份文件导入 (.json)", color = MahjongColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedTextField(
                                value = pasteInput,
                                onValueChange = { pasteInput = it },
                                textStyle = TextStyle(fontSize = 11.sp, lineHeight = 14.sp),
                                placeholder = {
                                    Text(
                                        "粘贴 ZHMJ1:... 备份码或 JSON 文本",
                                        color = MahjongColors.TextMuted,
                                        fontSize = 11.sp
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(64.dp),
                                maxLines = 2,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MahjongColors.ImperialGold,
                                    unfocusedBorderColor = MahjongColors.CardBorder,
                                    focusedTextColor = MahjongColors.TextPrimary,
                                    unfocusedTextColor = MahjongColors.TextPrimary
                                )
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val clip = clipboard.getText()?.text
                                        if (clip.isNullOrBlank()) {
                                            onNotifyMessage("剪贴板为空，请先复制备份码", true)
                                        } else {
                                            pasteInput = clip
                                            onNotifyMessage("已从剪贴板粘贴，请点击「解析并恢复」", false)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp),
                                    border = BorderStroke(1.dp, MahjongColors.CardBorder),
                                    contentPadding = PaddingValues(vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentPaste,
                                        contentDescription = null,
                                        tint = MahjongColors.TextPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("粘贴剪贴板", color = MahjongColors.TextPrimary, fontSize = 11.sp)
                                }

                                Button(
                                    onClick = { onPreviewImportText(pasteInput) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MahjongColors.ImperialGold,
                                        contentColor = Color(0xFF231604)
                                    ),
                                    contentPadding = PaddingValues(vertical = 4.dp)
                                ) {
                                    Text("解析并恢复", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportPreviewContent(
    currentProfile: PlayerProfile,
    incoming: BackupPayload,
    onConfirm: (RestoreMode) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "校验通过！请确认恢复方式",
            color = MahjongColors.PositiveDelta,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = "导出时间：${BackupCodec.formatExportTime(incoming.exportedAtMs)}  ·  数据格式 v${incoming.schemaVersion}",
            color = MahjongColors.TextMuted,
            fontSize = 11.sp
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SummaryCompareCard(
                title = "当前设备数据",
                bankroll = currentProfile.bankroll,
                totalGames = currentProfile.totalGames,
                totalWins = currentProfile.totalWins,
                historyCount = currentProfile.recentHistory.size,
                highlight = false,
                modifier = Modifier.weight(1f)
            )
            SummaryCompareCard(
                title = "备份包数据",
                bankroll = incoming.profile.bankroll,
                totalGames = incoming.profile.totalGames,
                totalWins = incoming.profile.totalWins,
                historyCount = incoming.profile.recentHistory.size,
                highlight = true,
                modifier = Modifier.weight(1f)
            )
        }

        Text(
            text = "说明：覆盖恢复将完全采用备份包的战绩、银两与设置（推荐用于卸载重装或换手机）；合并战绩将累加各玩法局数与胜局、保留较高银两并去重历史记录。",
            color = MahjongColors.TextMuted,
            fontSize = 11.sp,
            lineHeight = 15.sp
        )

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
        ) {
            OutlinedButton(onClick = onCancel) {
                Text("取消", color = MahjongColors.TextMuted)
            }
            OutlinedButton(
                onClick = { onConfirm(RestoreMode.MERGE) },
                border = BorderStroke(1.dp, MahjongColors.ImperialGold.copy(alpha = 0.7f))
            ) {
                Text("合并战绩", color = MahjongColors.ImperialGold, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = { onConfirm(RestoreMode.REPLACE) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MahjongColors.ImperialGold,
                    contentColor = Color(0xFF231604)
                )
            ) {
                Text("覆盖恢复（推荐）", fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun SummaryCompareCard(
    title: String,
    bankroll: Int,
    totalGames: Int,
    totalWins: Int,
    historyCount: Int,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MahjongColors.PanelDark)
            .border(
                1.5.dp,
                if (highlight) MahjongColors.ImperialGold else MahjongColors.CardBorder,
                RoundedCornerShape(12.dp)
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = title,
            color = if (highlight) MahjongColors.ImperialGold else MahjongColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Text("银两：$bankroll", color = MahjongColors.TextPrimary, fontSize = 12.sp)
        Text("总局数：$totalGames  ·  胜局：$totalWins", color = MahjongColors.TextPrimary, fontSize = 12.sp)
        Text("对局记录：$historyCount 条", color = MahjongColors.TextMuted, fontSize = 11.sp)
    }
}
