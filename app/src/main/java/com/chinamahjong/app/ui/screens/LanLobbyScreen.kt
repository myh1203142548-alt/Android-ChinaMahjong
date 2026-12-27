package com.chinamahjong.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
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
import com.chinamahjong.app.model.AppSettings
import com.chinamahjong.app.model.RuleCatalog
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.Seat
import com.chinamahjong.app.network.DiscoveredRoom
import com.chinamahjong.app.network.LanProtocol
import com.chinamahjong.app.network.LanRole
import com.chinamahjong.app.network.LanRoomSnapshot
import com.chinamahjong.app.network.LanSeatSlot
import com.chinamahjong.app.network.LanUiState
import com.chinamahjong.app.ui.theme.MahjongColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanLobbyScreen(
    lanState: LanUiState,
    settings: AppSettings,
    onBack: () -> Unit,
    onUpdateNickname: (String) -> Unit,
    onRefreshScan: () -> Unit,
    onCreateRoom: (RuleSetId, String) -> Unit,
    onJoinRoom: (String, Int) -> Unit,
    onStartMatch: () -> Unit,
    onLeaveRoom: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var selectedRule by remember { mutableStateOf(RuleSetId.SICHUAN_XUEZHAN) }
    var roomNameInput by remember { mutableStateOf("${settings.playerNickname}的牌局") }
    var hostIpInput by remember { mutableStateOf(settings.lastLanHostIp) }
    var showNicknameDialog by remember { mutableStateOf(false) }
    var copyTip by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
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
                        .clickable {
                            if (lanState.role != LanRole.NONE) onLeaveRoom() else onBack()
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = MahjongColors.TextPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("返回", color = MahjongColors.TextPrimary, fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Icon(
                    imageVector = Icons.Default.Wifi,
                    contentDescription = null,
                    tint = MahjongColors.ImperialGold,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "局域网 / 热点联机对战",
                    color = MahjongColors.ImperialGold,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF103A2E))
                    .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(12.dp))
                    .clickable { showNicknameDialog = true }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("昵称: ", color = MahjongColors.TextMuted, fontSize = 11.sp)
                Text(
                    text = settings.playerNickname,
                    color = MahjongColors.ImperialGold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "修改昵称",
                    tint = MahjongColors.TextMuted,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        val bannerText = lanState.errorMessage ?: copyTip ?: lanState.statusMessage
        if (!bannerText.isNullOrBlank()) {
            val isErr = lanState.errorMessage != null
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isErr) Color(0xFF4A1D1B) else Color(0xFF144A37))
                    .border(
                        1.dp,
                        if (isErr) MahjongColors.NegativeDelta else MahjongColors.PositiveDelta,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = bannerText,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val roomSnapshot = lanState.roomSnapshot
        if (roomSnapshot != null && lanState.role != LanRole.NONE) {
            WaitingRoomContent(
                snapshot = roomSnapshot,
                role = lanState.role,
                localSeat = lanState.localSeat,
                allIps = lanState.localIpAddresses,
                onCopyAddress = { text ->
                    clipboard.setText(AnnotatedString(text))
                    copyTip = "已复制房主地址 $text，好友粘贴直连即可加入"
                },
                onStartMatch = onStartMatch,
                onLeaveRoom = onLeaveRoom,
                modifier = Modifier.weight(1f)
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Left: Host Create Room Card
                Column(
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MahjongColors.PanelDark)
                        .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        text = "创建房间（当房主）",
                        color = MahjongColors.ImperialGold,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        for (info in RuleCatalog.allRuleSets) {
                            val active = info.id == selectedRule
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) MahjongColors.ImperialGold else Color(0xFF0E342A))
                                    .border(
                                        1.dp,
                                        if (active) MahjongColors.ImperialGold else MahjongColors.CardBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { selectedRule = info.id }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = info.chineseName.removeSuffix("麻将"),
                                    color = if (active) Color(0xFF231604) else MahjongColors.TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Normal
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = roomNameInput,
                        onValueChange = { roomNameInput = it.take(16) },
                        label = { Text("房间名称", fontSize = 10.sp) },
                        textStyle = TextStyle(fontSize = 12.sp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MahjongColors.ImperialGold,
                            unfocusedBorderColor = MahjongColors.CardBorder,
                            focusedTextColor = MahjongColors.TextPrimary,
                            unfocusedTextColor = MahjongColors.TextPrimary,
                            focusedLabelColor = MahjongColors.ImperialGold,
                            unfocusedLabelColor = MahjongColors.TextMuted
                        )
                    )

                    val ipLabel = lanState.localIpAddresses.joinToString(" / ").ifBlank { "未检测到局域网IP（请连接Wi-Fi或开热点）" }
                    Text(
                        text = "本机IP: $ipLabel",
                        color = MahjongColors.PositiveDelta,
                        fontSize = 10.sp
                    )
                    Text(
                        text = "提示：手机打开个人热点后让好友连接该热点，零流量也可局域网联机；空缺座位自动由AI补位。",
                        color = MahjongColors.TextMuted,
                        fontSize = 10.sp,
                        lineHeight = 13.sp
                    )

                    Button(
                        onClick = { onCreateRoom(selectedRule, roomNameInput) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MahjongColors.ImperialGold,
                            contentColor = Color(0xFF231604)
                        )
                    ) {
                        Text("创建房间 (端口 ${LanProtocol.DEFAULT_TCP_PORT})", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }

                // Right: Join Room Card
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MahjongColors.PanelDark)
                        .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "附近房间（自动搜索）",
                            color = MahjongColors.ImperialGold,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF103A2E))
                                .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(8.dp))
                                .clickable { onRefreshScan() }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "刷新",
                                tint = MahjongColors.ImperialGold,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("刷新", color = MahjongColors.TextPrimary, fontSize = 11.sp)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0A241C))
                            .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(10.dp))
                            .padding(8.dp)
                    ) {
                        if (lanState.discoveredRooms.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (lanState.isScanning) "正在搜索同一Wi-Fi/热点下的房间...\n未搜到时可使用下方房主IP直连" else "暂无发现的房间",
                                    color = MahjongColors.TextMuted,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(lanState.discoveredRooms, key = { "${it.hostIp}:${it.hostPort}" }) { room ->
                                    DiscoveredRoomRow(
                                        room = room,
                                        enabled = !room.inGame && room.humanCount < room.maxPlayers && !lanState.isConnecting,
                                        onJoin = { onJoinRoom(room.hostIp, room.hostPort) }
                                    )
                                }
                            }
                        }
                    }

                    // Manual Direct Connect Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = hostIpInput,
                            onValueChange = { hostIpInput = it.trim() },
                            placeholder = { Text("输入房主IP 如 192.168.43.1", fontSize = 10.sp, color = MahjongColors.TextMuted) },
                            textStyle = TextStyle(fontSize = 12.sp),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MahjongColors.ImperialGold,
                                unfocusedBorderColor = MahjongColors.CardBorder,
                                focusedTextColor = MahjongColors.TextPrimary,
                                unfocusedTextColor = MahjongColors.TextPrimary
                            )
                        )
                        Button(
                            onClick = { onJoinRoom(hostIpInput, LanProtocol.DEFAULT_TCP_PORT) },
                            enabled = !lanState.isConnecting,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MahjongColors.JadeGreen,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(if (lanState.isConnecting) "连接中" else "直连加入", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showNicknameDialog) {
        var tempNick by remember { mutableStateOf(settings.playerNickname) }
        AlertDialog(
            onDismissRequest = { showNicknameDialog = false },
            containerColor = MahjongColors.CardDark,
            title = { Text("设置联机昵称", color = MahjongColors.ImperialGold, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = tempNick,
                    onValueChange = { tempNick = it.take(10) },
                    singleLine = true,
                    placeholder = { Text("最多 10 个字") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MahjongColors.ImperialGold,
                        unfocusedBorderColor = MahjongColors.CardBorder,
                        focusedTextColor = MahjongColors.TextPrimary,
                        unfocusedTextColor = MahjongColors.TextPrimary
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateNickname(tempNick)
                    showNicknameDialog = false
                }) {
                    Text("保存", color = MahjongColors.ImperialGold, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNicknameDialog = false }) {
                    Text("取消", color = MahjongColors.TextMuted)
                }
            }
        )
    }
}

@Composable
private fun DiscoveredRoomRow(
    room: DiscoveredRoom,
    enabled: Boolean,
    onJoin: () -> Unit
) {
    val ruleName = RuleCatalog.get(room.ruleSetId).chineseName
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF103A2E))
            .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(room.roomName, color = MahjongColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(
                text = "$ruleName · ${room.humanCount}/${room.maxPlayers}真人 · ${room.hostIp}" + if (room.inGame) " (对局中)" else "",
                color = MahjongColors.TextMuted,
                fontSize = 10.sp
            )
        }
        Button(
            onClick = onJoin,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier.height(28.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MahjongColors.ImperialGold,
                contentColor = Color(0xFF231604)
            )
        ) {
            Text(if (room.inGame) "对局中" else "加入", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun WaitingRoomContent(
    snapshot: LanRoomSnapshot,
    role: LanRole,
    localSeat: Seat,
    allIps: List<String>,
    onCopyAddress: (String) -> Unit,
    onStartMatch: () -> Unit,
    onLeaveRoom: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ruleInfo = RuleCatalog.get(snapshot.ruleSetId)
    val addressText = "${snapshot.hostIp}:${snapshot.hostPort}"
    val humanCount = snapshot.humanCount
    val aiCount = 4 - humanCount

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MahjongColors.PanelDark)
            .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${snapshot.roomName} · ${ruleInfo.chineseName}",
                        color = MahjongColors.ImperialGold,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    val extraIps = if (allIps.size > 1) "（备选IP: ${allIps.drop(1).joinToString(", ")}）" else ""
                    Text(
                        text = "房主连接地址: $addressText $extraIps",
                        color = MahjongColors.PositiveDelta,
                        fontSize = 11.sp
                    )
                }

                OutlinedButton(
                    onClick = { onCopyAddress(snapshot.hostIp) },
                    border = BorderStroke(1.dp, MahjongColors.ImperialGold.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        tint = MahjongColors.ImperialGold,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("复制IP", color = MahjongColors.ImperialGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            // 2x2 Seat Grid
            val rows = snapshot.slots.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        for (slot in row) {
                            SeatSlotCard(
                                slot = slot,
                                isMe = slot.seat == localSeat,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "当前：${humanCount} 位真人玩家 + ${aiCount} 位 AI 电脑补位",
                color = MahjongColors.TextMuted,
                fontSize = 12.sp
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onLeaveRoom) {
                    Text(if (role == LanRole.HOST) "解散房间" else "离开房间", color = MahjongColors.NegativeDelta)
                }
                if (role == LanRole.HOST) {
                    Button(
                        onClick = onStartMatch,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MahjongColors.ImperialGold,
                            contentColor = Color(0xFF231604)
                        )
                    ) {
                        Text("开始对局", fontWeight = FontWeight.ExtraBold)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF133F32))
                            .border(1.dp, MahjongColors.CardBorder, RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text("等待房主开始对局...", color = MahjongColors.ImperialGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SeatSlotCard(
    slot: LanSeatSlot,
    isMe: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (slot.isHuman) Color(0xFF124637) else Color(0xFF0B271F))
            .border(
                1.5.dp,
                when {
                    isMe -> MahjongColors.ImperialGold
                    slot.isHuman -> MahjongColors.PositiveDelta.copy(alpha = 0.7f)
                    else -> MahjongColors.CardBorder
                },
                RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (slot.isHuman) Icons.Default.Person else Icons.Default.SmartToy,
                contentDescription = null,
                tint = if (slot.isHuman) MahjongColors.ImperialGold else MahjongColors.TextMuted,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = "${slot.seat.windLabel}座 · ${slot.nickname}" + if (isMe) " (你)" else "",
                    color = MahjongColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when {
                        slot.isHost -> "房主 · 已就座"
                        slot.isHuman -> "真人玩家 · 已连接"
                        else -> "空座 · 开局由AI补位"
                    },
                    color = if (slot.isHuman) MahjongColors.PositiveDelta else MahjongColors.TextMuted,
                    fontSize = 10.sp
                )
            }
        }
        if (slot.isHost) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(MahjongColors.CinnabarRed)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("房主", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
