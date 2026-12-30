package com.chinamahjong.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chinamahjong.app.model.ActionOption
import com.chinamahjong.app.model.ActionType
import com.chinamahjong.app.model.RuleCatalog
import com.chinamahjong.app.ui.components.RulesModal
import com.chinamahjong.app.ui.screens.BackupRestoreDialog
import com.chinamahjong.app.ui.screens.GameTableScreen
import com.chinamahjong.app.ui.screens.LanLobbyScreen
import com.chinamahjong.app.ui.screens.LobbyScreen
import com.chinamahjong.app.ui.screens.SettingsDialog
import com.chinamahjong.app.ui.screens.StatsHistoryScreen
import com.chinamahjong.app.ui.theme.ChinaMahjongTheme
import com.chinamahjong.app.ui.theme.MahjongColors
import com.chinamahjong.app.viewmodel.AppDestination
import com.chinamahjong.app.viewmodel.MahjongViewModel
import java.io.ByteArrayOutputStream

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideSystemBars()

        setContent {
            ChinaMahjongTheme {
                val vm: MahjongViewModel = viewModel()
                val uiState by vm.uiState.collectAsState()
                val lifecycleOwner = LocalLifecycleOwner.current

                BackHandler(enabled = uiState.destination != AppDestination.LOBBY) {
                    vm.backToLobby()
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_STOP) {
                            vm.persistInProgressGameNow()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                val exportLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                    if (uri != null) {
                        try {
                            val json = vm.buildBackupJson()
                            val stream = contentResolver.openOutputStream(uri)
                                ?: error("无法打开目标文件输出流")
                            stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                            vm.notifyBackupMessage("备份文件已成功保存！建议同步存至云盘或微信收藏", false)
                        } catch (t: Throwable) {
                            vm.notifyBackupMessage("导出失败：${t.message ?: "未知错误"}", true)
                        }
                    }
                }

                val importLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        try {
                            val stream = contentResolver.openInputStream(uri)
                                ?: error("无法读取所选文件")
                            val text = stream.use { input ->
                                val out = ByteArrayOutputStream()
                                val buf = ByteArray(4096)
                                var total = 0
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    total += n
                                    if (total > 2_097_152) {
                                        error("所选文件超过 2MB，非有效麻将备份文件")
                                    }
                                    out.write(buf, 0, n)
                                }
                                String(out.toByteArray(), Charsets.UTF_8)
                            }
                            vm.previewImportFromText(text)
                        } catch (t: Throwable) {
                            vm.notifyBackupMessage("读取备份文件失败：${t.message ?: "未知错误"}", true)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(MahjongColors.FeltEmeraldCenter, MahjongColors.FeltEmeraldDark)
                            )
                        )
                        .safeDrawingPadding()
                ) {
                    when (uiState.destination) {
                        AppDestination.LOBBY -> {
                            LobbyScreen(
                                selectedRegion = uiState.selectedRegion,
                                profile = uiState.profile,
                                settings = uiState.settings,
                                savedGame = uiState.savedGame,
                                onSelectRegion = vm::selectRegionFilter,
                                onStartGame = vm::requestStartNewGame,
                                onResumeSavedGame = vm::resumeSavedGame,
                                onAbandonSavedGame = vm::abandonSavedGame,
                                onOpenRules = vm::openRulesModal,
                                onOpenLanLobby = vm::openLanLobby,
                                onOpenStats = vm::openStats,
                                onOpenSettings = vm::openSettings,
                                onClaimRescue = vm::claimRescueChips
                            )
                        }
                        AppDestination.LAN_LOBBY -> {
                            LanLobbyScreen(
                                lanState = uiState.lanState,
                                settings = uiState.settings,
                                onBack = vm::backToLobby,
                                onUpdateNickname = vm::updatePlayerNickname,
                                onRefreshScan = vm::triggerLanScanRefresh,
                                onCreateRoom = vm::createLanRoom,
                                onJoinRoom = vm::joinLanRoom,
                                onStartMatch = vm::startLanMatch,
                                onLeaveRoom = { vm.leaveLanRoom(navigateHome = true) }
                            )
                        }
                        AppDestination.TABLE -> {
                            GameTableScreen(
                                uiState = uiState,
                                onBackToLobby = vm::backToLobby,
                                onOpenRules = vm::openRulesModal,
                                onOpenSettings = vm::openSettings,
                                onToggleSound = vm::toggleSoundQuick,
                                onToggleTingHints = vm::toggleTingHintsQuick,
                                onTileClick = vm::onHumanTileClicked,
                                onConfirmDiscard = vm::confirmHumanSelectedDiscard,
                                onActionClick = vm::onHumanActionClicked,
                                onPassClaim = { vm.onHumanActionClicked(ActionOption(ActionType.PASS)) },
                                onSelectChiCombo = vm::chooseChiCombinationFromMenu,
                                onSelectKongTile = vm::chooseKongTileFromMenu,
                                onDismissSubMenu = vm::dismissSubMenus,
                                onAutoPickSwap = vm::autoRecommendSwapThree,
                                onConfirmSwap = vm::confirmHumanSwapThree,
                                onPickVoidSuit = vm::selectHumanVoidSuit,
                                onNextRound = vm::startNextRound
                            )
                        }
                        AppDestination.STATS -> {
                            StatsHistoryScreen(
                                profile = uiState.profile,
                                onBack = vm::backToLobby,
                                onOpenBackup = vm::openBackupDialog,
                                onClearStats = vm::clearAllStats
                            )
                        }
                    }

                    uiState.rulesModalRuleId?.let { ruleId ->
                        RulesModal(
                            ruleSetId = ruleId,
                            onDismiss = vm::closeRulesModal,
                            onStartPlay = if (uiState.destination == AppDestination.LOBBY) {
                                { vm.requestStartNewGame(ruleId) }
                            } else null
                        )
                    }

                    val pendingRuleId = uiState.pendingNewGameRuleId
                    val currentSaved = uiState.savedGame
                    if (pendingRuleId != null && currentSaved != null) {
                        val targetName = RuleCatalog.get(pendingRuleId).chineseName
                        val savedName = RuleCatalog.get(currentSaved.state.ruleSetId).chineseName
                        Dialog(onDismissRequest = vm::dismissNewGameConfirm) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MahjongColors.CardDark,
                                modifier = Modifier
                                    .widthIn(min = 380.dp, max = 460.dp)
                                    .border(1.2.dp, MahjongColors.ImperialGold, RoundedCornerShape(18.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                                ) {
                                    Text(
                                        text = "存在未完成的残局",
                                        color = MahjongColors.ImperialGold,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "当前有未完成的「$savedName」（第${currentSaved.state.roundNumber}局，余 ${currentSaved.state.remainingWallCount} 张）。新开「$targetName」将覆盖该残局进度，是否继续？",
                                        color = MahjongColors.TextPrimary,
                                        fontSize = 13.sp,
                                        lineHeight = 20.sp
                                    )
                                    Spacer(modifier = Modifier.height(18.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(onClick = vm::dismissNewGameConfirm) {
                                            Text("取消", color = MahjongColors.TextMuted, fontSize = 13.sp)
                                        }
                                        OutlinedButton(
                                            onClick = vm::resumeSavedGame,
                                            border = BorderStroke(1.dp, MahjongColors.ImperialGold)
                                        ) {
                                            Text("继续残局", color = MahjongColors.ImperialGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = vm::confirmOverwriteAndStartNewGame,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MahjongColors.ImperialGold,
                                                contentColor = Color(0xFF231604)
                                            )
                                        ) {
                                            Text("新开牌局", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.showSettingsDialog) {
                        SettingsDialog(
                            settings = uiState.settings,
                            onUpdateSettings = vm::updateSettings,
                            onOpenBackup = vm::openBackupDialog,
                            onDismiss = vm::closeSettings
                        )
                    }

                    if (uiState.showBackupDialog) {
                        BackupRestoreDialog(
                            profile = uiState.profile,
                            pendingPayload = uiState.pendingImportPayload,
                            feedbackMessage = uiState.backupFeedbackMessage,
                            feedbackIsError = uiState.backupFeedbackIsError,
                            onExportFileClick = {
                                exportLauncher.launch(vm.suggestedBackupFileName())
                            },
                            onImportFileClick = {
                                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onBuildBackupCode = vm::buildBackupCode,
                            onPreviewImportText = vm::previewImportFromText,
                            onConfirmRestore = vm::confirmRestoreBackup,
                            onCancelPendingImport = vm::cancelPendingImport,
                            onNotifyMessage = vm::notifyBackupMessage,
                            onDismiss = vm::closeBackupDialog
                        )
                    }
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
