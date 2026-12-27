package com.chinamahjong.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.chinamahjong.app.model.ActionBanner
import com.chinamahjong.app.model.ActionOption
import com.chinamahjong.app.model.ActionType
import com.chinamahjong.app.model.ChiCombination
import com.chinamahjong.app.model.DongbeiConditionStatus
import com.chinamahjong.app.model.GamePhase
import com.chinamahjong.app.model.GameTableState
import com.chinamahjong.app.model.Meld
import com.chinamahjong.app.model.MeldType
import com.chinamahjong.app.model.PlayerState
import com.chinamahjong.app.model.RuleCatalog
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.Seat
import com.chinamahjong.app.model.TileInstance
import com.chinamahjong.app.model.TileSuit
import com.chinamahjong.app.model.TileType
import com.chinamahjong.app.network.LanRole
import com.chinamahjong.app.ui.components.ActionBar
import com.chinamahjong.app.ui.components.MahjongTileView
import com.chinamahjong.app.ui.components.TableCenterCompass
import com.chinamahjong.app.ui.components.TingHintOverlay
import com.chinamahjong.app.ui.theme.MahjongColors
import com.chinamahjong.app.viewmodel.DiscardSpotlight
import com.chinamahjong.app.viewmodel.MahjongUiState

@Composable
fun GameTableScreen(
    uiState: MahjongUiState,
    onBackToLobby: () -> Unit,
    onOpenRules: (RuleSetId) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleTingHints: () -> Unit,
    onTileClick: (Int) -> Unit,
    onConfirmDiscard: () -> Unit,
    onActionClick: (ActionOption) -> Unit,
    onPassClaim: () -> Unit,
    onSelectChiCombo: (ChiCombination) -> Unit,
    onSelectKongTile: (TileType) -> Unit,
    onDismissSubMenu: () -> Unit,
    onAutoPickSwap: () -> Unit,
    onConfirmSwap: () -> Unit,
    onPickVoidSuit: (TileSuit) -> Unit,
    onNextRound: () -> Unit
) {
    val state = uiState.tableState ?: return
    val ruleInfo = RuleCatalog.get(state.ruleSetId)
    val localSeat = uiState.lanState.localSeat
    val rightSeat = localSeat.nextCounterClockwise()
    val topSeat = rightSeat.nextCounterClockwise()
    val leftSeat = topSeat.nextCounterClockwise()
    val isLanMode = uiState.lanState.role != LanRole.NONE
    val human = state.player(localSeat)

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
    ) {
        val handTileW = ((maxWidth - 48.dp) / 15.2f).coerceIn(30.dp, 46.dp)
        val handTileH = handTileW * 1.38f
        val discardTileW = if (maxHeight < 380.dp) 15.5.dp else 17.5.dp
        val discardTileH = discardTileW * 1.34f
        val sideColumns = if (maxWidth >= 780.dp) 6 else 5
        val sideMaxRows = 4
        val tbColumns = if (maxWidth >= 820.dp) 12 else if (maxWidth >= 700.dp) 10 else 8
        val tbMaxRows = if (maxHeight >= 430.dp) 3 else 2
        val meldTileW = if (maxHeight < 380.dp) 20.dp else 22.dp
        val meldTileH = meldTileW * 1.34f

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            // 1. Top Compact HUD
            TableTopHud(
                state = state,
                localSeat = localSeat,
                isLanMode = isLanMode,
                ruleName = ruleInfo.chineseName,
                dongbeiStatus = uiState.dongbeiStatus,
                soundEnabled = uiState.settings.soundEnabled,
                tingHintsEnabled = uiState.settings.showTingHints,
                onBack = onBackToLobby,
                onOpenRules = { onOpenRules(state.ruleSetId) },
                onToggleSound = onToggleSound,
                onToggleTing = onToggleTingHints,
                onOpenSettings = onOpenSettings
            )

            Spacer(modifier = Modifier.height(2.dp))

            // 2. Top Opponent compact single-line header (never overlaps center discards!)
            NorthOpponentZone(
                player = state.player(topSeat),
                isDealer = state.dealerSeat == topSeat,
                isTurn = state.currentTurnSeat == topSeat,
                meldW = meldTileW * 0.82f,
                meldH = meldTileH * 0.82f,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            // 3. Middle Arena (Left, Center Rivers + Compass, Right)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                // Left Opponent
                SideOpponentZone(
                    player = state.player(leftSeat),
                    isDealer = state.dealerSeat == leftSeat,
                    isTurn = state.currentTurnSeat == leftSeat,
                    meldW = meldTileW * 0.80f,
                    meldH = meldTileH * 0.80f,
                    modifier = Modifier.align(Alignment.CenterStart)
                )

                // Right Opponent
                SideOpponentZone(
                    player = state.player(rightSeat),
                    isDealer = state.dealerSeat == rightSeat,
                    isTurn = state.currentTurnSeat == rightSeat,
                    meldW = meldTileW * 0.80f,
                    meldH = meldTileH * 0.80f,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )

                val waitingForOthers = (state.phase == GamePhase.SWAP_THREE && human.hasSubmittedSwap) ||
                    (state.phase == GamePhase.VOID_SUIT && human.hasSubmittedVoid)
                val showModalOverlay = (state.phase == GamePhase.SWAP_THREE && !human.hasSubmittedSwap) ||
                    (state.phase == GamePhase.VOID_SUIT && !human.hasSubmittedVoid) ||
                    waitingForOthers

                // Center Compass + 4 Discard Rivers
                if (!showModalOverlay) {
                    CenterDiscardArena(
                        state = state,
                        localSeat = localSeat,
                        discardW = discardTileW,
                        discardH = discardTileH,
                        sideColumns = sideColumns,
                        sideMaxRows = sideMaxRows,
                        tbColumns = tbColumns,
                        tbMaxRows = tbMaxRows,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                // Enlarged Spotlight Popup for every newly discarded tile
                val spotlight = uiState.discardSpotlight
                if (spotlight != null && !showModalOverlay && state.phase != GamePhase.ROUND_OVER) {
                    RecentDiscardSpotlightOverlay(
                        spotlight = spotlight,
                        state = state,
                        localSeat = localSeat,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Seat Action Callout Banners
                SeatActionBanners(
                    banners = uiState.actionBanners,
                    localSeat = localSeat,
                    modifier = Modifier.fillMaxSize()
                )

                // Sichuan Swap Three / Void Suit Overlays
                if (state.phase == GamePhase.SWAP_THREE && !human.hasSubmittedSwap) {
                    SwapThreeOverlay(
                        directionLabel = state.swapDirectionLabel,
                        pickedCount = uiState.swapPickedIds.size,
                        onAutoPick = onAutoPickSwap,
                        onConfirm = onConfirmSwap,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else if (state.phase == GamePhase.VOID_SUIT && !human.hasSubmittedVoid) {
                    VoidSuitOverlay(
                        hand = human.allConcealedTiles,
                        onPickSuit = onPickVoidSuit,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else if (waitingForOthers) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MahjongColors.PanelDark)
                            .border(1.5.dp, MahjongColors.ImperialGold, RoundedCornerShape(14.dp))
                            .padding(horizontal = 18.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "已提交，等待其他玩家操作...",
                            color = MahjongColors.ImperialGold,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 4. Bottom Human Area (Info + Melds + Hand)
            HumanBottomZone(
                state = state,
                uiState = uiState,
                localSeat = localSeat,
                handTileW = handTileW,
                handTileH = handTileH,
                meldTileW = meldTileW,
                meldTileH = meldTileH,
                onTileClick = onTileClick
            )
        }

        // 4. Floating Ting Hint Bar above hand
        val selectedTileType = human.allConcealedTiles.firstOrNull { it.id == uiState.selectedTileId }?.type
        val previewWaits = if (selectedTileType != null && selectedTileType in uiState.humanDiscardToTing) {
            uiState.humanDiscardToTing.getValue(selectedTileType)
        } else {
            uiState.humanCurrentWaits
        }
        if (uiState.settings.showTingHints && previewWaits.isNotEmpty() && state.phase != GamePhase.ROUND_OVER) {
            val label = if (selectedTileType != null && selectedTileType in uiState.humanDiscardToTing) {
                "打${selectedTileType.shortLabel}听"
            } else {
                "已听牌"
            }
            TingHintOverlay(
                waits = previewWaits,
                prefixLabel = label,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, bottom = handTileH + 40.dp)
                    .widthIn(max = maxWidth * 0.65f)
            )
        }

        // 5. Floating ActionBar (Chi/Pong/Kong/Ting/Hu/Pass/Discard)
        val isHumanTurn = state.phase == GamePhase.PLAYER_TURN &&
            state.currentTurnSeat == localSeat &&
            !human.hasKnocked
        val isHumanClaim = (state.phase == GamePhase.CLAIM_WINDOW || state.phase == GamePhase.ROB_KONG_WINDOW) &&
            localSeat in state.claimOptionsBySeat &&
            localSeat !in state.claimResponses

        val actionOptions: List<ActionOption> = when {
            isHumanClaim -> state.claimOptionsBySeat[localSeat].orEmpty()
            isHumanTurn -> state.selfOptions
            state.phase == GamePhase.PLAYER_TURN && state.currentTurnSeat == localSeat && human.hasKnocked ->
                state.selfOptions.filter { it.type == ActionType.HU }
            else -> emptyList()
        }

        val showDiscardBtn = isHumanTurn && uiState.selectedTileId != null
        if (actionOptions.isNotEmpty() || isHumanClaim || showDiscardBtn) {
            ActionBar(
                options = actionOptions,
                showPass = isHumanClaim,
                showDiscardButton = showDiscardBtn,
                knockArmActive = uiState.knockArmActive,
                pendingChiOption = uiState.pendingChiOption,
                pendingKongOption = uiState.pendingKongOption,
                onActionClick = onActionClick,
                onPassClick = onPassClaim,
                onDiscardClick = onConfirmDiscard,
                onSelectChiCombo = onSelectChiCombo,
                onSelectKongTile = onSelectKongTile,
                onDismissSubMenu = onDismissSubMenu,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 14.dp, bottom = handTileH + 38.dp)
            )
        }

        // 6. Round Settlement Dialog
        val settlement = state.settlement
        if (state.phase == GamePhase.ROUND_OVER && settlement != null) {
            SettlementDialog(
                state = state,
                settlement = settlement,
                humanBankroll = uiState.profile.bankroll,
                localSeat = localSeat,
                isLanClient = uiState.lanState.role == LanRole.CLIENT,
                onNextRound = onNextRound,
                onBackToLobby = onBackToLobby
            )
        }
    }
}

@Composable
private fun TableTopHud(
    state: GameTableState,
    localSeat: Seat,
    isLanMode: Boolean,
    ruleName: String,
    dongbeiStatus: DongbeiConditionStatus?,
    soundEnabled: Boolean,
    tingHintsEnabled: Boolean,
    onBack: () -> Unit,
    onOpenRules: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleTing: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HudPillButton(
                onClick = onBack
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回大厅",
                    tint = MahjongColors.TextPrimary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text("大厅", color = MahjongColors.TextPrimary, fontSize = 11.sp)
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MahjongColors.WoodMahoganyDark)
                    .border(1.dp, MahjongColors.WoodGoldTrim.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = ruleName,
                    color = MahjongColors.ImperialGold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (isLanMode) {
                InfoBadge("局域网", MahjongColors.JadeGreen)
            }

            HudPillButton(onClick = onOpenRules) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = "规则",
                    tint = MahjongColors.ImperialGold,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text("规则", color = MahjongColors.TextPrimary, fontSize = 11.sp)
            }
        }

        // Middle Rule-Specific Status Indicator
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            when (state.ruleSetId) {
                RuleSetId.DONGBEI_MAHJONG -> {
                    if (dongbeiStatus != null) {
                        ConditionPill("开门", dongbeiStatus.hasOpened)
                        ConditionPill("三门齐", dongbeiStatus.hasThreeSuits)
                        ConditionPill("带幺九", dongbeiStatus.hasYaoJiu)
                        ConditionPill("有叉", dongbeiStatus.hasCha)
                    }
                }
                RuleSetId.SICHUAN_XUEZHAN -> {
                    val humanVoid = state.player(localSeat).voidSuit
                    val text = when {
                        state.phase == GamePhase.SWAP_THREE -> state.swapDirectionLabel
                        humanVoid != null -> "定缺: ${humanVoid.chineseName}"
                        else -> "请选择定缺花色"
                    }
                    InfoBadge(text, MahjongColors.CinnabarRed)
                }
                RuleSetId.GUOBIAO -> {
                    InfoBadge("8番起胡 · 补花不计起胡", Color(0xFF174F40))
                }
                RuleSetId.SHANGHAI_QIAOMA -> {
                    val knocked = state.player(localSeat).hasKnocked
                    InfoBadge(
                        if (knocked) "已敲听 ✓" else "先敲后胡 · 补花算花",
                        if (knocked) MahjongColors.JadeGreen else MahjongColors.PurpleTing
                    )
                }
                RuleSetId.CHANGSHA_MAHJONG -> {
                    InfoBadge("平胡258将 · 大胡免258 · 扎2鸟", Color(0xFF174F40))
                }
                RuleSetId.HONGZHONG_LAIZI -> {
                    InfoBadge("红中赖子 · 只自摸 · 抓4码", MahjongColors.CinnabarRed)
                }
                RuleSetId.BEIJING_MAHJONG -> {
                    val wildLabel = state.wildcardType?.shortLabel ?: "-"
                    InfoBadge("本局混儿: $wildLabel · 素胡翻倍", MahjongColors.AmberAccent)
                }
                RuleSetId.GUANGDONG_TUIDAOHU -> {
                    InfoBadge("不可吃 · 抢杠包三家 · 买4马", Color(0xFF174F40))
                }
            }
        }

        // Right Controls
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            HudPillButton(onClick = onToggleTing) {
                Icon(
                    imageVector = Icons.Default.Lightbulb,
                    contentDescription = "听牌提示",
                    tint = if (tingHintsEnabled) MahjongColors.ImperialGold else MahjongColors.TextMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
            HudPillButton(onClick = onToggleSound) {
                Icon(
                    imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = "音效",
                    tint = if (soundEnabled) MahjongColors.ImperialGold else MahjongColors.TextMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
            HudPillButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "设置",
                    tint = MahjongColors.TextPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun HudPillButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xAA0A2A21))
            .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        content()
    }
}

@Composable
private fun ConditionPill(label: String, met: Boolean) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (met) Color(0xFF176B4C) else Color(0xAA1F2F2A))
            .border(
                1.dp,
                if (met) MahjongColors.PositiveDelta else Color(0xFF476359),
                RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = if (met) "$label✓" else label,
            color = if (met) Color.White else MahjongColors.TextMuted,
            fontSize = 10.sp,
            fontWeight = if (met) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun InfoBadge(text: String, bg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg.copy(alpha = 0.85f))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(text = text, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun NorthOpponentZone(
    player: PlayerState,
    isDealer: Boolean,
    isTurn: Boolean,
    meldW: Dp,
    meldH: Dp,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OpponentInfoPill(player = player, isDealer = isDealer, isTurn = isTurn)
        if (player.melds.isNotEmpty()) {
            MeldRow(melds = player.melds, tileW = meldW, tileH = meldH)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
            repeat(minOf(player.concealedCount, 14)) {
                MahjongTileView(
                    tileType = null,
                    width = 13.dp,
                    height = 18.dp,
                    faceDown = true
                )
            }
        }
        if (player.flowers.isNotEmpty()) {
            FlowerBadgesRow(player.flowers, 14.dp, 19.dp)
        }
    }
}

@Composable
private fun SideOpponentZone(
    player: PlayerState,
    isDealer: Boolean,
    isTurn: Boolean,
    meldW: Dp,
    meldH: Dp,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .widthIn(max = 128.dp)
            .padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OpponentInfoPill(player = player, isDealer = isDealer, isTurn = isTurn)
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = "手牌 ${player.concealedCount}张",
            color = MahjongColors.TextMuted,
            fontSize = 10.sp
        )
        if (player.melds.isNotEmpty()) {
            Spacer(modifier = Modifier.height(3.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                for (m in player.melds) {
                    SingleMeldView(meld = m, tileW = meldW, tileH = meldH)
                }
            }
        }
        if (player.flowers.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            FlowerBadgesRow(player.flowers, 15.dp, 21.dp)
        }
    }
}

@Composable
private fun OpponentInfoPill(
    player: PlayerState,
    isDealer: Boolean,
    isTurn: Boolean
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (isTurn) Color(0xFF1F5D4A) else Color(0xCC0A261E))
            .border(
                1.dp,
                if (isTurn) MahjongColors.ImperialGold else MahjongColors.CardBorder,
                RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = player.name,
            color = MahjongColors.TextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "${player.score}",
            color = MahjongColors.ImperialGold,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
        if (isDealer) MiniSeatBadge("庄", MahjongColors.CinnabarRed)
        if (player.hasWon) MiniSeatBadge("已胡", MahjongColors.JadeGreen)
        else if (player.hasKnocked) MiniSeatBadge("听", MahjongColors.PurpleTing)
        player.voidSuit?.let { MiniSeatBadge("缺${it.shortChar}", Color(0xFF7A2828)) }
    }
}

@Composable
private fun MiniSeatBadge(text: String, bg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Text(text = text, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CenterDiscardArena(
    state: GameTableState,
    localSeat: Seat,
    discardW: Dp,
    discardH: Dp,
    sideColumns: Int,
    sideMaxRows: Int,
    tbColumns: Int,
    tbMaxRows: Int,
    modifier: Modifier = Modifier
) {
    val bottomSeat = localSeat
    val rightSeat = bottomSeat.nextCounterClockwise()
    val topSeat = rightSeat.nextCounterClockwise()
    val leftSeat = topSeat.nextCounterClockwise()

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Top discards
        DiscardRiverGrid(
            tiles = state.player(topSeat).discards,
            tileW = discardW,
            tileH = discardH,
            columns = tbColumns,
            maxRows = tbMaxRows,
            lastDiscardTileId = state.lastDiscardTileId,
            wildcardType = state.wildcardType
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            // Left discards
            DiscardRiverGrid(
                tiles = state.player(leftSeat).discards,
                tileW = discardW,
                tileH = discardH,
                columns = sideColumns,
                maxRows = sideMaxRows,
                lastDiscardTileId = state.lastDiscardTileId,
                wildcardType = state.wildcardType
            )
            Spacer(modifier = Modifier.width(8.dp))
            TableCenterCompass(state = state, localSeat = localSeat)
            Spacer(modifier = Modifier.width(8.dp))
            // Right discards
            DiscardRiverGrid(
                tiles = state.player(rightSeat).discards,
                tileW = discardW,
                tileH = discardH,
                columns = sideColumns,
                maxRows = sideMaxRows,
                lastDiscardTileId = state.lastDiscardTileId,
                wildcardType = state.wildcardType
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        // Bottom discards
        DiscardRiverGrid(
            tiles = state.player(bottomSeat).discards,
            tileW = discardW,
            tileH = discardH,
            columns = tbColumns,
            maxRows = tbMaxRows,
            lastDiscardTileId = state.lastDiscardTileId,
            wildcardType = state.wildcardType
        )
    }
}

@Composable
private fun DiscardRiverGrid(
    tiles: List<TileInstance>,
    tileW: Dp,
    tileH: Dp,
    columns: Int,
    maxRows: Int,
    lastDiscardTileId: Int?,
    wildcardType: TileType?
) {
    val visible = tiles.takeLast(columns * maxRows)
    val rows = visible.chunked(columns)
    val maxW = tileW * columns + 2.dp * (columns - 1)

    Box(
        modifier = Modifier
            .width(maxW)
            .defaultMinSize(minHeight = tileH),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            for (rowTiles in rows) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (t in rowTiles) {
                        val isLatest = t.id == lastDiscardTileId
                        Box(
                            modifier = if (isLatest) Modifier.zIndex(2f) else Modifier,
                            contentAlignment = Alignment.TopCenter
                        ) {
                            MahjongTileView(
                                tileType = t.type,
                                width = tileW,
                                height = tileH,
                                isLastDiscard = isLatest,
                                isWildcard = t.type == wildcardType
                            )
                            if (isLatest) {
                                LastDiscardPointerArrow(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .offset(y = (-11).dp)
                                        .zIndex(3f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LastDiscardPointerArrow(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "pointerBounce")
    val dy by transition.animateFloat(
        initialValue = 0f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 420, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pointerOffsetY"
    )
    Canvas(
        modifier = modifier
            .offset(y = dy.dp)
            .size(width = 11.dp, height = 8.dp)
    ) {
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width / 2f, size.height)
            close()
        }
        drawPath(path, color = Color(0xFFFF3D2E))
        drawPath(path, color = Color(0xFFFFE57F), style = Stroke(width = 1.5f))
    }
}

@Composable
private fun RecentDiscardSpotlightOverlay(
    spotlight: DiscardSpotlight,
    state: GameTableState,
    localSeat: Seat,
    modifier: Modifier = Modifier
) {
    val popScale = remember(spotlight.id) { Animatable(0.68f) }
    LaunchedEffect(spotlight.id) {
        popScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        )
    }

    val relOffset = spotlight.seat.offsetFrom(localSeat)
    val alignment = when (relOffset) {
        2 -> Alignment.TopEnd
        3 -> Alignment.CenterStart
        1 -> Alignment.CenterEnd
        else -> Alignment.BottomEnd
    }
    val pad = when (relOffset) {
        2 -> Modifier.padding(top = 4.dp, end = 136.dp)
        3 -> Modifier.padding(start = 134.dp)
        1 -> Modifier.padding(end = 134.dp)
        else -> Modifier.padding(end = 136.dp, bottom = 6.dp)
    }
    val seatShort = if (relOffset == 0) "你" else state.player(spotlight.seat).name.take(4)
    val wildLabel = if (state.ruleSetId == RuleSetId.BEIJING_MAHJONG) "混" else "赖"

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .align(alignment)
                .then(pad)
                .zIndex(5f)
                .graphicsLayer {
                    scaleX = popScale.value
                    scaleY = popScale.value
                }
                .shadow(10.dp, RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xEE09261E))
                .border(2.dp, MahjongColors.ImperialGold, RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MahjongTileView(
                tileType = spotlight.tile.type,
                width = 44.dp,
                height = 60.dp,
                isWildcard = spotlight.tile.type == state.wildcardType,
                wildcardLabel = wildLabel
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "${seatShort}打出 · ${spotlight.tile.type.shortLabel}",
                color = MahjongColors.ImperialGold,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun HumanBottomZone(
    state: GameTableState,
    uiState: MahjongUiState,
    localSeat: Seat,
    handTileW: Dp,
    handTileH: Dp,
    meldTileW: Dp,
    meldTileH: Dp,
    onTileClick: (Int) -> Unit
) {
    val human = state.player(localSeat)
    val wildLabel = if (state.ruleSetId == RuleSetId.BEIJING_MAHJONG) "混" else "赖"
    val canHighlightTing = uiState.settings.showTingHints &&
        state.phase == GamePhase.PLAYER_TURN &&
        state.currentTurnSeat == localSeat

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Human compact status + melds + flowers
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OpponentInfoPill(
                player = human,
                isDealer = state.dealerSeat == localSeat,
                isTurn = state.currentTurnSeat == localSeat
            )
            if (human.melds.isNotEmpty()) {
                MeldRow(
                    melds = human.melds,
                    tileW = meldTileW,
                    tileH = meldTileH,
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                )
            }
            if (human.flowers.isNotEmpty()) {
                FlowerBadgesRow(human.flowers, 18.dp, 25.dp)
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Main Hand Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.Bottom
        ) {
            for (tile in human.hand) {
                val isSelected = when (state.phase) {
                    GamePhase.SWAP_THREE -> tile.id in uiState.swapPickedIds
                    else -> tile.id == uiState.selectedTileId
                }
                val isVoid = state.ruleSetId == RuleSetId.SICHUAN_XUEZHAN && tile.type.suit == human.voidSuit
                val isTingLead = canHighlightTing && tile.type in uiState.humanDiscardToTing
                val dimmed = uiState.knockArmActive && !isTingLead
                MahjongTileView(
                    tileType = tile.type,
                    width = handTileW,
                    height = handTileH,
                    isSelected = isSelected,
                    isWildcard = tile.type == state.wildcardType,
                    wildcardLabel = wildLabel,
                    isVoid = isVoid,
                    isTingLead = isTingLead,
                    dimmed = dimmed,
                    onClick = { onTileClick(tile.id) }
                )
                Spacer(modifier = Modifier.width(1.5.dp))
            }

            if (human.drawnTile != null) {
                Spacer(modifier = Modifier.width(8.dp))
                val drawn = human.drawnTile
                val isSelected = when (state.phase) {
                    GamePhase.SWAP_THREE -> drawn.id in uiState.swapPickedIds
                    else -> drawn.id == uiState.selectedTileId
                }
                val isVoid = state.ruleSetId == RuleSetId.SICHUAN_XUEZHAN && drawn.type.suit == human.voidSuit
                val isTingLead = canHighlightTing && drawn.type in uiState.humanDiscardToTing
                val dimmed = uiState.knockArmActive && !isTingLead
                MahjongTileView(
                    tileType = drawn.type,
                    width = handTileW,
                    height = handTileH,
                    isSelected = isSelected,
                    isWildcard = drawn.type == state.wildcardType,
                    wildcardLabel = wildLabel,
                    isVoid = isVoid,
                    isTingLead = isTingLead,
                    dimmed = dimmed,
                    onClick = { onTileClick(drawn.id) }
                )
            }
        }
    }
}

@Composable
private fun MeldRow(
    melds: List<Meld>,
    tileW: Dp,
    tileH: Dp,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (m in melds) {
            SingleMeldView(meld = m, tileW = tileW, tileH = tileH)
        }
    }
}

@Composable
private fun SingleMeldView(
    meld: Meld,
    tileW: Dp,
    tileH: Dp
) {
    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        meld.tiles.forEachIndexed { idx, tile ->
            val faceDown = meld.type == MeldType.CONCEALED_KONG && (idx == 0 || idx == 3)
            MahjongTileView(
                tileType = tile.type,
                width = tileW,
                height = tileH,
                faceDown = faceDown
            )
        }
    }
}

@Composable
private fun FlowerBadgesRow(
    flowers: List<TileInstance>,
    w: Dp,
    h: Dp
) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (f in flowers) {
            MahjongTileView(tileType = f.type, width = w, height = h)
        }
    }
}

@Composable
private fun SwapThreeOverlay(
    directionLabel: String,
    pickedCount: Int,
    onAutoPick: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MahjongColors.PanelDark)
            .border(1.5.dp, MahjongColors.ImperialGold, RoundedCornerShape(14.dp))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "换三张 · $directionLabel",
            color = MahjongColors.ImperialGold,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "请点击手牌选择3张同花色牌（已选 $pickedCount/3）",
            color = MahjongColors.TextPrimary,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onAutoPick,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("智能选牌", color = MahjongColors.ImperialGold, fontSize = 12.sp)
            }
            Button(
                onClick = onConfirm,
                enabled = pickedCount == 3,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MahjongColors.ImperialGold,
                    contentColor = Color(0xFF231604)
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text("确认换牌", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun VoidSuitOverlay(
    hand: List<TileInstance>,
    onPickSuit: (TileSuit) -> Unit,
    modifier: Modifier = Modifier
) {
    val counts = listOf(TileSuit.WAN, TileSuit.TIAO, TileSuit.TONG).map { suit ->
        suit to hand.count { it.type.suit == suit }
    }
    val recommended = counts.minBy { it.second }.first

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MahjongColors.PanelDark)
            .border(1.5.dp, MahjongColors.ImperialGold, RoundedCornerShape(14.dp))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "四川血战 · 请选择定缺一门",
            color = MahjongColors.ImperialGold,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "所选花色本局必须最先打完，否则无法胡牌",
            color = MahjongColors.TextMuted,
            fontSize = 11.sp
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((suit, cnt) in counts) {
                val isRec = suit == recommended
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isRec) Color(0xFF1F5D4A) else Color(0xFF11352B))
                        .border(
                            1.5.dp,
                            if (isRec) MahjongColors.ImperialGold else MahjongColors.CardBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onPickSuit(suit) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = suit.chineseName,
                        color = MahjongColors.ImperialGold,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${cnt}张" + if (isRec) " · 推荐" else "",
                        color = if (isRec) MahjongColors.PositiveDelta else MahjongColors.TextMuted,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SeatActionBanners(
    banners: List<ActionBanner>,
    localSeat: Seat,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        for (banner in banners) {
            val relOffset = banner.seat.offsetFrom(localSeat)
            val alignment = when (relOffset) {
                2 -> Alignment.TopCenter
                3 -> Alignment.CenterStart
                1 -> Alignment.CenterEnd
                else -> Alignment.BottomCenter
            }
            val pad = when (relOffset) {
                2 -> Modifier.padding(top = 48.dp)
                3 -> Modifier.padding(start = 110.dp)
                1 -> Modifier.padding(end = 110.dp)
                else -> Modifier.padding(bottom = 14.dp)
            }
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(alignment)
                    .then(pad)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (banner.isHighlight) MahjongColors.CinnabarRed else Color(0xDD1A3E32)
                        )
                        .border(1.5.dp, MahjongColors.ImperialGold, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = banner.text,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}
