package com.chinamahjong.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chinamahjong.app.model.ActionOption
import com.chinamahjong.app.model.ActionType
import com.chinamahjong.app.model.ChiCombination
import com.chinamahjong.app.model.TileType
import com.chinamahjong.app.ui.theme.MahjongColors

@Composable
fun ActionBar(
    options: List<ActionOption>,
    showPass: Boolean,
    showDiscardButton: Boolean,
    knockArmActive: Boolean,
    pendingChiOption: ActionOption?,
    pendingKongOption: ActionOption?,
    onActionClick: (ActionOption) -> Unit,
    onPassClick: () -> Unit,
    onDiscardClick: () -> Unit,
    onSelectChiCombo: (ChiCombination) -> Unit,
    onSelectKongTile: (TileType) -> Unit,
    onDismissSubMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End
    ) {
        if (pendingChiOption != null) {
            ChiCombinationSelector(
                combinations = pendingChiOption.chiCombinations,
                onPick = onSelectChiCombo,
                onCancel = onDismissSubMenu
            )
            Spacer(modifier = Modifier.height(6.dp))
        } else if (pendingKongOption != null) {
            KongTileSelector(
                kongTypes = pendingKongOption.kongTiles,
                onPick = onSelectKongTile,
                onCancel = onDismissSubMenu
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showDiscardButton) {
                Box(
                    modifier = Modifier
                        .shadow(6.dp, RoundedCornerShape(22.dp))
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(MahjongColors.ImperialGold, Color(0xFFB88329))
                            )
                        )
                        .border(1.dp, Color(0xFFFFE59E), RoundedCornerShape(22.dp))
                        .clickable { onDiscardClick() }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (knockArmActive) "打出并听" else "出牌",
                        color = Color(0xFF231604),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            for (opt in options) {
                val (topCol, botCol, borderCol) = when (opt.type) {
                    ActionType.HU -> Triple(Color(0xFFE03E36), Color(0xFF941D18), Color(0xFFFFD480))
                    ActionType.EXPOSED_KONG,
                    ActionType.CONCEALED_KONG,
                    ActionType.ADDED_KONG -> Triple(Color(0xFFE89A2E), Color(0xFFA6610C), Color(0xFFFFDE9E))
                    ActionType.PONG -> Triple(Color(0xFF239E72), Color(0xFF106344), Color(0xFF8BE8C3))
                    ActionType.CHI -> Triple(Color(0xFF2196A6), Color(0xFF115E6B), Color(0xFF8CE7F2))
                    ActionType.TING -> {
                        if (knockArmActive) {
                            Triple(Color(0xFF9E64E8), Color(0xFF5D2DA3), MahjongColors.ImperialGold)
                        } else {
                            Triple(Color(0xFF7D4CCB), Color(0xFF4A2585), Color(0xFFD2B2FF))
                        }
                    }
                    ActionType.PASS -> Triple(Color(0xFF4D5E58), Color(0xFF2C3834), Color(0xFF7D918A))
                }

                Box(
                    modifier = Modifier
                        .size(if (opt.type == ActionType.HU) 54.dp else 46.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(topCol, botCol)))
                        .border(2.dp, borderCol, CircleShape)
                        .clickable { onActionClick(opt) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = opt.label,
                        color = Color.White,
                        fontSize = if (opt.label.length >= 2) 12.sp else 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            if (showPass) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .shadow(5.dp, CircleShape)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(listOf(Color(0xFF53635E), Color(0xFF2D3834)))
                        )
                        .border(1.5.dp, Color(0xFF8DA19A), CircleShape)
                        .clickable { onPassClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "过",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ChiCombinationSelector(
    combinations: List<ChiCombination>,
    onPick: (ChiCombination) -> Unit,
    onCancel: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MahjongColors.PanelDark)
            .border(1.5.dp, MahjongColors.ImperialGold, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "选择吃法:",
            color = MahjongColors.ImperialGold,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        for (combo in combinations) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF154739))
                    .border(1.dp, Color(0xFF397D69), RoundedCornerShape(8.dp))
                    .clickable { onPick(combo) }
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (t in combo.sequenceTypes.sortedBy { it.ordinal }) {
                    MahjongTileView(
                        tileType = t,
                        width = 24.dp,
                        height = 34.dp,
                        isSelected = t == combo.targetTile
                    )
                }
            }
        }
        Text(
            text = "取消",
            color = MahjongColors.TextMuted,
            fontSize = 11.sp,
            modifier = Modifier
                .clickable { onCancel() }
                .padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun KongTileSelector(
    kongTypes: List<TileType>,
    onPick: (TileType) -> Unit,
    onCancel: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MahjongColors.PanelDark)
            .border(1.5.dp, MahjongColors.ImperialGold, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "选择杠牌:",
            color = MahjongColors.ImperialGold,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        for (t in kongTypes) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onPick(t) }
                    .padding(2.dp)
            ) {
                MahjongTileView(tileType = t, width = 26.dp, height = 36.dp)
            }
        }
        Spacer(modifier = Modifier.width(2.dp))
        Text(
            text = "取消",
            color = MahjongColors.TextMuted,
            fontSize = 11.sp,
            modifier = Modifier.clickable { onCancel() }
        )
    }
}
