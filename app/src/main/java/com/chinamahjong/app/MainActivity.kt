package com.chinamahjong.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chinamahjong.app.model.ActionOption
import com.chinamahjong.app.model.ActionType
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
                                onSelectRegion = vm::selectRegionFilter,
                                onStartGame = vm::startNewGame,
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
                                { vm.startNewGame(ruleId) }
                            } else null
                        )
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
