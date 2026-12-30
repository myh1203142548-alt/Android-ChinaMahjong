package com.chinamahjong.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chinamahjong.app.audio.SoundManager
import com.chinamahjong.app.data.BackupCodec
import com.chinamahjong.app.data.BackupParseResult
import com.chinamahjong.app.data.BackupPayload
import com.chinamahjong.app.data.LocalStorage
import com.chinamahjong.app.data.RestoreMode
import com.chinamahjong.app.data.SavedGameCodec
import com.chinamahjong.app.data.SavedGameSnapshot
import com.chinamahjong.app.engine.ChangshaOpeningChecker
import com.chinamahjong.app.engine.FanEvaluator
import com.chinamahjong.app.engine.GameEngine
import com.chinamahjong.app.engine.MahjongAI
import com.chinamahjong.app.engine.TingCalculator
import com.chinamahjong.app.model.ActionBanner
import com.chinamahjong.app.model.ActionOption
import com.chinamahjong.app.model.ActionType
import com.chinamahjong.app.model.AppSettings
import com.chinamahjong.app.model.ChiCombination
import com.chinamahjong.app.model.DongbeiConditionStatus
import com.chinamahjong.app.model.GamePhase
import com.chinamahjong.app.model.GameTableState
import com.chinamahjong.app.model.PlayerProfile
import com.chinamahjong.app.model.RoundHistoryRecord
import com.chinamahjong.app.model.RuleCatalog
import com.chinamahjong.app.model.RuleSetId
import com.chinamahjong.app.model.RuleStats
import com.chinamahjong.app.model.Seat
import com.chinamahjong.app.model.TileInstance
import com.chinamahjong.app.model.TileSuit
import com.chinamahjong.app.model.TileType
import com.chinamahjong.app.model.TingTileInfo
import com.chinamahjong.app.network.LanClient
import com.chinamahjong.app.network.LanDiscovery
import com.chinamahjong.app.network.LanHostServer
import com.chinamahjong.app.network.LanMessage
import com.chinamahjong.app.network.LanNetworkUtils
import com.chinamahjong.app.network.LanProtocol
import com.chinamahjong.app.network.LanRole
import com.chinamahjong.app.network.LanUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppDestination {
    LOBBY,
    LAN_LOBBY,
    TABLE,
    STATS
}

data class DiscardSpotlight(
    val id: Long,
    val seat: Seat,
    val tile: TileInstance
)

data class MahjongUiState(
    val destination: AppDestination = AppDestination.LOBBY,
    val selectedRegion: String = "全部",
    val tableState: GameTableState? = null,
    val profile: PlayerProfile = PlayerProfile(),
    val settings: AppSettings = AppSettings(),
    val selectedTileId: Int? = null,
    val swapPickedIds: Set<Int> = emptySet(),
    val knockArmActive: Boolean = false,
    val pendingChiOption: ActionOption? = null,
    val pendingKongOption: ActionOption? = null,
    val rulesModalRuleId: RuleSetId? = null,
    val showSettingsDialog: Boolean = false,
    val showBackupDialog: Boolean = false,
    val pendingImportPayload: BackupPayload? = null,
    val backupFeedbackMessage: String? = null,
    val backupFeedbackIsError: Boolean = false,
    val actionBanners: List<ActionBanner> = emptyList(),
    val discardSpotlight: DiscardSpotlight? = null,
    val humanCurrentWaits: List<TingTileInfo> = emptyList(),
    val humanDiscardToTing: Map<TileType, List<TingTileInfo>> = emptyMap(),
    val dongbeiStatus: DongbeiConditionStatus? = null,
    val lanState: LanUiState = LanUiState(),
    val savedGame: SavedGameSnapshot? = null,
    val pendingNewGameRuleId: RuleSetId? = null
)

class MahjongViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = LocalStorage(application)
    private val soundManager = SoundManager(application)

    private val _uiState = MutableStateFlow(
        MahjongUiState(
            profile = storage.loadProfile(),
            settings = storage.loadSettings(),
            savedGame = storage.loadSavedGame()
        )
    )
    val uiState: StateFlow<MahjongUiState> = _uiState.asStateFlow()

    private var loopJob: Job? = null
    private var tingJob: Job? = null
    private var spotlightJob: Job? = null
    private var bannerCounter = 1L
    private var spotlightCounter = 1L
    private var settledRoundId: Int? = null

    private val lanDiscovery = LanDiscovery()
    private var lanHostServer: LanHostServer? = null
    private var lanClient: LanClient? = null

    private val localSeat: Seat
        get() = _uiState.value.lanState.localSeat

    init {
        val s = _uiState.value.settings
        soundManager.soundEnabled = s.soundEnabled
        soundManager.hapticsEnabled = s.hapticsEnabled
    }

    fun selectRegionFilter(region: String) {
        _uiState.update { it.copy(selectedRegion = region) }
    }

    fun openRulesModal(ruleSetId: RuleSetId) {
        _uiState.update { it.copy(rulesModalRuleId = ruleSetId) }
    }

    fun closeRulesModal() {
        _uiState.update { it.copy(rulesModalRuleId = null) }
    }

    fun openSettings() {
        _uiState.update { it.copy(showSettingsDialog = true) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettingsDialog = false) }
    }

    fun openBackupDialog() {
        _uiState.update {
            it.copy(
                showBackupDialog = true,
                showSettingsDialog = false,
                pendingImportPayload = null,
                backupFeedbackMessage = null,
                backupFeedbackIsError = false
            )
        }
    }

    fun closeBackupDialog() {
        _uiState.update {
            it.copy(
                showBackupDialog = false,
                pendingImportPayload = null,
                backupFeedbackMessage = null,
                backupFeedbackIsError = false
            )
        }
    }

    fun buildBackupJson(): String {
        val s = _uiState.value
        return BackupCodec.exportToJson(s.profile, s.settings)
    }

    fun buildBackupCode(): String {
        val s = _uiState.value
        return BackupCodec.encodeToBackupCode(s.profile, s.settings)
    }

    fun suggestedBackupFileName(): String = BackupCodec.suggestBackupFileName()

    fun notifyBackupMessage(message: String, isError: Boolean = false) {
        _uiState.update {
            it.copy(
                backupFeedbackMessage = message,
                backupFeedbackIsError = isError
            )
        }
    }

    fun previewImportFromText(raw: String) {
        when (val result = BackupCodec.decodeFromBackupCode(raw)) {
            is BackupParseResult.Success -> {
                _uiState.update {
                    it.copy(
                        pendingImportPayload = result.payload,
                        backupFeedbackMessage = null,
                        backupFeedbackIsError = false
                    )
                }
            }
            is BackupParseResult.Error -> {
                _uiState.update {
                    it.copy(
                        pendingImportPayload = null,
                        backupFeedbackMessage = result.message,
                        backupFeedbackIsError = true
                    )
                }
            }
        }
    }

    fun cancelPendingImport() {
        _uiState.update {
            it.copy(
                pendingImportPayload = null,
                backupFeedbackMessage = null,
                backupFeedbackIsError = false
            )
        }
    }

    fun confirmRestoreBackup(mode: RestoreMode) {
        val payload = _uiState.value.pendingImportPayload ?: return
        val current = _uiState.value
        val newProfile = when (mode) {
            RestoreMode.REPLACE -> payload.profile
            RestoreMode.MERGE -> BackupCodec.mergeProfiles(current.profile, payload.profile)
        }
        val newSettings = when (mode) {
            RestoreMode.REPLACE -> payload.settings
            RestoreMode.MERGE -> current.settings
        }
        storage.saveProfile(newProfile)
        storage.saveSettings(newSettings)
        soundManager.soundEnabled = newSettings.soundEnabled
        soundManager.hapticsEnabled = newSettings.hapticsEnabled

        val modeLabel = if (mode == RestoreMode.REPLACE) "覆盖恢复" else "合并战绩"
        _uiState.update {
            it.copy(
                profile = newProfile,
                settings = newSettings,
                pendingImportPayload = null,
                backupFeedbackMessage = "数据恢复成功（$modeLabel）：共 ${newProfile.totalGames} 局，银两 ${newProfile.bankroll}",
                backupFeedbackIsError = false
            )
        }
    }

    fun openStats() {
        _uiState.update { it.copy(destination = AppDestination.STATS) }
    }

    fun openLanLobby() {
        refreshLocalIps()
        _uiState.update {
            it.copy(
                destination = AppDestination.LAN_LOBBY,
                lanState = it.lanState.copy(errorMessage = null)
            )
        }
        if (_uiState.value.lanState.role == LanRole.NONE) {
            startLanDiscovery()
        }
    }

    fun refreshLocalIps() {
        val ips = LanNetworkUtils.getLocalIpv4Candidates()
        _uiState.update {
            it.copy(lanState = it.lanState.copy(localIpAddresses = ips))
        }
    }

    fun startLanDiscovery() {
        _uiState.update { it.copy(lanState = it.lanState.copy(isScanning = true)) }
        lanDiscovery.startClientScan(
            context = getApplication(),
            scope = viewModelScope
        ) { rooms ->
            viewModelScope.launch {
                _uiState.update {
                    it.copy(lanState = it.lanState.copy(discoveredRooms = rooms))
                }
            }
        }
    }

    fun triggerLanScanRefresh() {
        refreshLocalIps()
        if (_uiState.value.lanState.isScanning) {
            lanDiscovery.triggerImmediateProbe()
        } else {
            startLanDiscovery()
        }
    }

    fun stopLanDiscovery() {
        lanDiscovery.stopClientScan()
        _uiState.update { it.copy(lanState = it.lanState.copy(isScanning = false)) }
    }

    fun updatePlayerNickname(nickname: String) {
        val clean = nickname.trim().ifBlank { "雀友" }.take(10)
        updateSettings { it.copy(playerNickname = clean) }
    }

    fun createLanRoom(ruleSetId: RuleSetId, roomNameInput: String) {
        leaveLanRoom(navigateHome = false)
        stopLanDiscovery()
        val settings = _uiState.value.settings
        val nickname = settings.playerNickname.ifBlank { "房主" }.take(10)
        val roomName = roomNameInput.trim().ifBlank { "${nickname}的牌局" }.take(16)
        val ips = LanNetworkUtils.getLocalIpv4Candidates()
        val primaryIp = ips.firstOrNull() ?: "127.0.0.1"

        val server = LanHostServer(
            scope = viewModelScope,
            roomName = roomName,
            hostNickname = nickname,
            ruleSetId = ruleSetId,
            baseStakeMultiplier = settings.baseStakeMultiplier,
            aiDifficulty = settings.aiDifficulty,
            hostIp = primaryIp,
            onRoomChanged = { snap ->
                viewModelScope.launch {
                    _uiState.update {
                        it.copy(lanState = it.lanState.copy(roomSnapshot = snap, localIpAddresses = ips))
                    }
                }
            },
            onClientMessage = { seat, msg ->
                viewModelScope.launch { handleHostClientMessage(seat, msg) }
            },
            onClientDisconnected = { seat, name ->
                viewModelScope.launch { handleHostClientDisconnected(seat, name) }
            }
        )

        val result = server.start()
        if (result.isFailure) {
            _uiState.update {
                it.copy(
                    lanState = it.lanState.copy(
                        errorMessage = "创建房间失败：${result.exceptionOrNull()?.message ?: "端口被占用"}"
                    )
                )
            }
            return
        }

        lanHostServer = server
        lanDiscovery.startHostBeacon(viewModelScope) { lanHostServer?.buildSnapshot() }
        _uiState.update {
            it.copy(
                destination = AppDestination.LAN_LOBBY,
                lanState = LanUiState(
                    role = LanRole.HOST,
                    localSeat = Seat.SOUTH,
                    roomSnapshot = server.buildSnapshot(),
                    localIpAddresses = ips,
                    statusMessage = "房间已创建，好友连上同一Wi-Fi或热点即可加入"
                )
            )
        }
    }

    fun joinLanRoom(hostIpInput: String, port: Int = LanProtocol.DEFAULT_TCP_PORT) {
        val ip = hostIpInput.trim()
        if (ip.isBlank()) {
            _uiState.update {
                it.copy(lanState = it.lanState.copy(errorMessage = "请输入房主 IP 地址"))
            }
            return
        }
        leaveLanRoom(navigateHome = false)
        stopLanDiscovery()
        updateSettings { it.copy(lastLanHostIp = ip) }
        val nickname = _uiState.value.settings.playerNickname.ifBlank { "雀友" }.take(10)

        _uiState.update {
            it.copy(
                lanState = it.lanState.copy(
                    isConnecting = true,
                    errorMessage = null,
                    statusMessage = "正在连接 $ip:$port ..."
                )
            )
        }

        val client = LanClient(
            scope = viewModelScope,
            onMessage = { msg -> viewModelScope.launch { handleClientMessage(msg) } },
            onDisconnected = { reason ->
                viewModelScope.launch {
                    loopJob?.cancel()
                    tingJob?.cancel()
                    spotlightJob?.cancel()
                    lanClient = null
                    _uiState.update {
                        it.copy(
                            destination = AppDestination.LAN_LOBBY,
                            tableState = null,
                            lanState = it.lanState.copy(
                                role = LanRole.NONE,
                                localSeat = Seat.SOUTH,
                                roomSnapshot = null,
                                isConnecting = false,
                                statusMessage = null,
                                errorMessage = reason
                            )
                        )
                    }
                    startLanDiscovery()
                }
            }
        )
        lanClient = client
        client.connect(ip, port, nickname)
    }

    fun startLanMatch() {
        val server = lanHostServer ?: return
        if (_uiState.value.lanState.role != LanRole.HOST) return
        loopJob?.cancel()
        tingJob?.cancel()
        spotlightJob?.cancel()
        settledRoundId = null

        val snap = server.buildSnapshot()
        server.setInGame(true)
        val ruleInfo = RuleCatalog.get(snap.ruleSetId)
        val stake = ruleInfo.baseScoreDefault * snap.baseStakeMultiplier
        val scores = Seat.entries.associateWith { 10000 }

        soundManager.playShuffle()
        val state = GameEngine.startNewRound(
            ruleSetId = snap.ruleSetId,
            dealerSeat = Seat.SOUTH,
            roundNumber = 1,
            baseStake = stake,
            scoresBySeat = scores,
            humanSeats = server.connectedHumanSeats(),
            customNames = server.customNames()
        )

        _uiState.update {
            it.copy(
                destination = AppDestination.TABLE,
                tableState = state,
                selectedTileId = null,
                swapPickedIds = emptySet(),
                knockArmActive = false,
                pendingChiOption = null,
                pendingKongOption = null,
                actionBanners = emptyList(),
                discardSpotlight = null,
                humanCurrentWaits = emptyList(),
                humanDiscardToTing = emptyMap()
            )
        }
        announceOpeningSpecials(state)
        server.broadcastGameState(state, soundHint = "shuffle")
        onTableStateChanged(state)
    }

    fun leaveLanRoom(navigateHome: Boolean = true) {
        loopJob?.cancel()
        tingJob?.cancel()
        spotlightJob?.cancel()
        lanDiscovery.stopHostBeacon()
        lanDiscovery.stopClientScan()
        lanHostServer?.stop()
        lanHostServer = null
        lanClient?.disconnect(sendLeave = true)
        lanClient = null

        if (navigateHome) {
            _uiState.update {
                it.copy(
                    destination = AppDestination.LOBBY,
                    tableState = null,
                    selectedTileId = null,
                    swapPickedIds = emptySet(),
                    knockArmActive = false,
                    pendingChiOption = null,
                    pendingKongOption = null,
                    actionBanners = emptyList(),
                    discardSpotlight = null,
                    humanCurrentWaits = emptyList(),
                    humanDiscardToTing = emptyMap(),
                    dongbeiStatus = null,
                    lanState = LanUiState(localIpAddresses = LanNetworkUtils.getLocalIpv4Candidates())
                )
            }
        }
    }

    private fun handleClientMessage(msg: LanMessage) {
        when (msg) {
            is LanMessage.Welcome -> {
                _uiState.update {
                    it.copy(
                        destination = AppDestination.LAN_LOBBY,
                        lanState = it.lanState.copy(
                            role = LanRole.CLIENT,
                            localSeat = msg.assignedSeat,
                            roomSnapshot = msg.room,
                            isConnecting = false,
                            errorMessage = null,
                            statusMessage = "已加入房间（座位：${msg.assignedSeat.windLabel}）"
                        )
                    )
                }
            }
            is LanMessage.RoomUpdate -> {
                _uiState.update {
                    it.copy(lanState = it.lanState.copy(roomSnapshot = msg.room))
                }
            }
            is LanMessage.GameStateSync -> {
                val mySeat = _uiState.value.lanState.localSeat
                val prev = _uiState.value.tableState
                if (prev != null && prev.roundNumber != msg.state.roundNumber) {
                    settledRoundId = null
                }
                if (msg.state.phase != GamePhase.ROUND_OVER) {
                    settledRoundId = null
                }
                playSoundHint(msg.soundHint)
                if (msg.bannerText != null && msg.bannerSeat != null) {
                    pushBanner(msg.bannerSeat, msg.bannerText, msg.bannerHighlight)
                }
                if (msg.spotlightTile != null && msg.spotlightSeat != null) {
                    val holdForClaim = msg.state.phase == GamePhase.CLAIM_WINDOW &&
                        mySeat in msg.state.claimOptionsBySeat
                    pushDiscardSpotlight(
                        seat = msg.spotlightSeat,
                        tile = msg.spotlightTile,
                        holdForClaim = holdForClaim,
                        fastForward = msg.state.player(mySeat).hasWon
                    )
                } else if (msg.state.lastDiscardTileId == null && msg.state.phase != GamePhase.CLAIM_WINDOW) {
                    clearDiscardSpotlight()
                }

                val isMyTurn = msg.state.phase == GamePhase.PLAYER_TURN && msg.state.currentTurnSeat == mySeat
                _uiState.update {
                    it.copy(
                        destination = AppDestination.TABLE,
                        tableState = msg.state,
                        selectedTileId = if (isMyTurn) it.selectedTileId else null,
                        knockArmActive = if (isMyTurn) it.knockArmActive else false,
                        swapPickedIds = if (msg.state.phase == GamePhase.SWAP_THREE && !msg.state.player(mySeat).hasSubmittedSwap) it.swapPickedIds else emptySet(),
                        pendingChiOption = null,
                        pendingKongOption = null
                    )
                }
                onTableStateChanged(msg.state)
            }
            is LanMessage.ErrorMsg -> {
                lanClient?.disconnect(sendLeave = false)
                lanClient = null
                _uiState.update {
                    it.copy(
                        lanState = it.lanState.copy(
                            role = LanRole.NONE,
                            localSeat = Seat.SOUTH,
                            roomSnapshot = null,
                            isConnecting = false,
                            statusMessage = null,
                            errorMessage = msg.message
                        )
                    )
                }
                startLanDiscovery()
            }
            is LanMessage.HostClosed -> {
                lanClient?.disconnect(sendLeave = false)
                lanClient = null
                _uiState.update {
                    it.copy(
                        destination = AppDestination.LAN_LOBBY,
                        tableState = null,
                        lanState = it.lanState.copy(
                            role = LanRole.NONE,
                            localSeat = Seat.SOUTH,
                            roomSnapshot = null,
                            isConnecting = false,
                            statusMessage = null,
                            errorMessage = msg.reason.ifBlank { "房主已关闭房间" }
                        )
                    )
                }
                startLanDiscovery()
            }
            else -> {}
        }
    }

    private fun handleHostClientMessage(seat: Seat, msg: LanMessage) {
        val state = _uiState.value.tableState ?: return
        val server = lanHostServer ?: return
        if (!state.player(seat).isHuman) return

        when (msg) {
            is LanMessage.SwapThree -> {
                val next = GameEngine.submitSwapThree(state, seat, msg.tileIds)
                if (next === state) return
                soundManager.playDiscard()
                _uiState.update { it.copy(tableState = next) }
                server.broadcastGameState(next, soundHint = "discard")
                onTableStateChanged(next)
            }
            is LanMessage.VoidSuit -> {
                val next = GameEngine.submitVoidSuit(state, seat, msg.suit)
                if (next === state) return
                val bannerText = "定缺${msg.suit.chineseName}"
                soundManager.playAction(ActionType.PONG)
                pushBanner(seat, bannerText, highlight = false)
                _uiState.update { it.copy(tableState = next) }
                server.broadcastGameState(
                    next,
                    bannerSeat = seat,
                    bannerText = bannerText,
                    bannerHighlight = false,
                    soundHint = "PONG"
                )
                onTableStateChanged(next)
            }
            is LanMessage.Discard -> {
                val discardedTile = state.player(seat).allConcealedTiles.firstOrNull { it.id == msg.tileId }
                val next = GameEngine.discardTile(state, seat, msg.tileId, msg.declareKnock)
                if (next === state) return
                val bText = if (msg.declareKnock) {
                    if (state.ruleSetId == RuleSetId.SHANGHAI_QIAOMA) "敲!" else "报听!"
                } else null
                val snd = if (msg.declareKnock) "TING" else "discard"
                if (msg.declareKnock) {
                    soundManager.playAction(ActionType.TING)
                    pushBanner(seat, bText!!, highlight = true)
                } else {
                    soundManager.playDiscard()
                }
                val holdForClaim = next.phase == GamePhase.CLAIM_WINDOW &&
                    localSeat in next.claimOptionsBySeat
                _uiState.update { it.copy(tableState = next) }
                if (discardedTile != null) {
                    pushDiscardSpotlight(seat, discardedTile, holdForClaim = holdForClaim, fastForward = state.player(localSeat).hasWon)
                }
                server.broadcastGameState(
                    next,
                    bannerSeat = if (bText != null) seat else null,
                    bannerText = bText,
                    bannerHighlight = bText != null,
                    spotlightSeat = seat,
                    spotlightTile = discardedTile,
                    soundHint = snd
                )
                onTableStateChanged(next)
            }
            is LanMessage.SelfAction -> {
                val option = state.selfOptions.firstOrNull { it.type == msg.actionType } ?: return
                val resolved = if (msg.kongTile != null && option.kongTiles.contains(msg.kongTile)) {
                    option.copy(kongTiles = listOf(msg.kongTile))
                } else {
                    option
                }
                val next = GameEngine.performSelfAction(state, seat, resolved)
                if (next === state) return
                soundManager.playAction(resolved.type)
                pushBanner(seat, "${resolved.label}!", highlight = true)
                _uiState.update { it.copy(tableState = next) }
                server.broadcastGameState(
                    next,
                    bannerSeat = seat,
                    bannerText = "${resolved.label}!",
                    bannerHighlight = true,
                    soundHint = resolved.type.name
                )
                onTableStateChanged(next)
            }
            is LanMessage.ClaimAction -> {
                val chosenOption = if (msg.actionType == ActionType.PASS) {
                    ActionOption(ActionType.PASS)
                } else {
                    val opt = state.claimOptionsBySeat[seat]?.firstOrNull { it.type == msg.actionType } ?: return
                    if (msg.actionType == ActionType.CHI && msg.chiTileIds.isNotEmpty()) {
                        val matchCombo = opt.chiCombinations.firstOrNull { c ->
                            c.tilesInHand.map { it.id }.toSet() == msg.chiTileIds.toSet()
                        } ?: opt.chiCombinations.firstOrNull()
                        if (matchCombo != null) opt.copy(chiCombinations = listOf(matchCombo)) else opt
                    } else opt
                }
                val next = GameEngine.submitClaimResponse(state, seat, chosenOption)
                if (next === state) return
                val didResolve = next.phase != GamePhase.CLAIM_WINDOW && next.phase != GamePhase.ROB_KONG_WINDOW
                val announcement = if (didResolve) {
                    clearDiscardSpotlight()
                    detectClaimAnnouncement(state, next)?.also { ann ->
                        playSoundHint(ann.soundHint)
                        pushBanner(ann.seat, ann.text, highlight = true)
                    }
                } else null
                _uiState.update { it.copy(tableState = next) }
                server.broadcastGameState(
                    next,
                    bannerSeat = announcement?.seat,
                    bannerText = announcement?.text,
                    bannerHighlight = announcement != null,
                    soundHint = announcement?.soundHint
                )
                onTableStateChanged(next)
            }
            else -> {}
        }
    }

    private data class ClaimAnnouncement(
        val seat: Seat,
        val text: String,
        val soundHint: String?
    )

    private fun detectClaimAnnouncement(before: GameTableState, after: GameTableState): ClaimAnnouncement? {
        if (after.activeWinners.size > before.activeWinners.size) {
            val newWinner = after.activeWinners.last()
            val snd = if (after.phase != GamePhase.ROUND_OVER) "HU" else null
            return ClaimAnnouncement(newWinner.seat, "胡!", snd)
        }
        if (after.phase == GamePhase.PLAYER_TURN) {
            val claimSeat = after.currentTurnSeat
            val lastMeld = after.player(claimSeat).melds.lastOrNull()
            if (lastMeld != null && after.player(claimSeat).drawnTile == null) {
                val act = if (lastMeld.type.name.contains("PONG")) ActionType.PONG else ActionType.CHI
                return ClaimAnnouncement(claimSeat, "${lastMeld.type.chineseLabel}!", act.name)
            } else if (lastMeld != null && after.player(claimSeat).lastActionWasKongDraw) {
                return ClaimAnnouncement(claimSeat, "杠!", "EXPOSED_KONG")
            }
        }
        return null
    }

    private fun handleHostClientDisconnected(seat: Seat, nickname: String) {
        val state = _uiState.value.tableState ?: return
        val server = lanHostServer ?: return
        if (state.phase == GamePhase.ROUND_OVER) return
        val player = state.player(seat)
        if (!player.isHuman) return

        val aiPlayer = player.copy(isHuman = false, name = "${nickname}(AI)")
        val updated = state.copy(players = state.players + (seat to aiPlayer))
        val msg = "${nickname}离线，AI已接管"
        pushBanner(seat, msg, highlight = false)
        _uiState.update { it.copy(tableState = updated) }
        server.broadcastGameState(
            updated,
            bannerSeat = seat,
            bannerText = msg,
            bannerHighlight = false
        )
        onTableStateChanged(updated)
    }

    private fun playSoundHint(hint: String?) {
        when (hint) {
            null -> {}
            "discard" -> soundManager.playDiscard()
            "shuffle" -> soundManager.playShuffle()
            else -> ActionType.entries.firstOrNull { it.name == hint }?.let { soundManager.playAction(it) }
        }
    }

    fun backToLobby() {
        if (_uiState.value.lanState.role != LanRole.NONE) {
            leaveLanRoom(navigateHome = true)
            return
        }
        persistSinglePlayerState(_uiState.value.tableState)
        lanDiscovery.stopClientScan()
        loopJob?.cancel()
        tingJob?.cancel()
        spotlightJob?.cancel()
        _uiState.update {
            it.copy(
                destination = AppDestination.LOBBY,
                tableState = null,
                selectedTileId = null,
                swapPickedIds = emptySet(),
                knockArmActive = false,
                pendingChiOption = null,
                pendingKongOption = null,
                actionBanners = emptyList(),
                discardSpotlight = null,
                humanCurrentWaits = emptyList(),
                humanDiscardToTing = emptyMap(),
                dongbeiStatus = null,
                lanState = it.lanState.copy(isScanning = false, errorMessage = null)
            )
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_uiState.value.settings)
        storage.saveSettings(updated)
        soundManager.soundEnabled = updated.soundEnabled
        soundManager.hapticsEnabled = updated.hapticsEnabled
        _uiState.update { it.copy(settings = updated) }
    }

    fun toggleSoundQuick() {
        updateSettings { it.copy(soundEnabled = !it.soundEnabled) }
    }

    fun toggleTingHintsQuick() {
        updateSettings { it.copy(showTingHints = !it.showTingHints) }
    }

    fun claimRescueChips() {
        val profile = _uiState.value.profile
        if (profile.bankroll >= 500) return
        val updated = profile.copy(
            bankroll = profile.bankroll + 3000,
            rescueCount = profile.rescueCount + 1
        )
        storage.saveProfile(updated)
        _uiState.update { it.copy(profile = updated) }
    }

    fun clearAllStats() {
        storage.clearStats()
        _uiState.update { it.copy(profile = PlayerProfile()) }
    }

    private fun persistSinglePlayerState(state: GameTableState?) {
        if (_uiState.value.lanState.role != LanRole.NONE) return
        if (state == null) return
        if (state.phase == GamePhase.ROUND_OVER) {
            clearSavedGameInternal()
            return
        }
        if (SavedGameCodec.isResumable(state)) {
            val snap = SavedGameSnapshot(savedAtMs = System.currentTimeMillis(), state = state)
            storage.saveSavedGame(snap)
            _uiState.update { it.copy(savedGame = snap) }
        }
    }

    private fun clearSavedGameInternal() {
        storage.clearSavedGame()
        _uiState.update { it.copy(savedGame = null) }
    }

    fun persistInProgressGameNow() {
        val s = _uiState.value
        if (s.lanState.role == LanRole.NONE && s.destination == AppDestination.TABLE) {
            persistSinglePlayerState(s.tableState)
        }
    }

    fun requestStartNewGame(ruleSetId: RuleSetId) {
        if (_uiState.value.savedGame != null) {
            _uiState.update {
                it.copy(
                    rulesModalRuleId = null,
                    pendingNewGameRuleId = ruleSetId
                )
            }
        } else {
            startNewGame(ruleSetId)
        }
    }

    fun dismissNewGameConfirm() {
        _uiState.update { it.copy(pendingNewGameRuleId = null) }
    }

    fun confirmOverwriteAndStartNewGame() {
        val ruleId = _uiState.value.pendingNewGameRuleId ?: return
        _uiState.update { it.copy(pendingNewGameRuleId = null) }
        startNewGame(ruleId)
    }

    fun abandonSavedGame() {
        clearSavedGameInternal()
        _uiState.update { it.copy(pendingNewGameRuleId = null) }
    }

    fun resumeSavedGame() {
        val saved = _uiState.value.savedGame ?: storage.loadSavedGame() ?: return
        loopJob?.cancel()
        tingJob?.cancel()
        spotlightJob?.cancel()
        lanDiscovery.stopClientScan()
        settledRoundId = null

        _uiState.update {
            it.copy(
                destination = AppDestination.TABLE,
                tableState = saved.state,
                selectedTileId = null,
                swapPickedIds = emptySet(),
                knockArmActive = false,
                pendingChiOption = null,
                pendingKongOption = null,
                actionBanners = emptyList(),
                discardSpotlight = null,
                humanCurrentWaits = emptyList(),
                humanDiscardToTing = emptyMap(),
                rulesModalRuleId = null,
                pendingNewGameRuleId = null,
                savedGame = saved,
                lanState = it.lanState.copy(role = LanRole.NONE, localSeat = Seat.SOUTH, isScanning = false, errorMessage = null)
            )
        }
        val st = saved.state
        if ((st.phase == GamePhase.CLAIM_WINDOW || st.phase == GamePhase.ROB_KONG_WINDOW) &&
            st.pendingDiscard != null &&
            Seat.SOUTH in st.claimOptionsBySeat &&
            Seat.SOUTH !in st.claimResponses
        ) {
            pushDiscardSpotlight(
                seat = st.pendingDiscard.fromSeat,
                tile = st.pendingDiscard.tile,
                holdForClaim = true,
                fastForward = false
            )
        }
        onTableStateChanged(st)
    }

    fun startNewGame(ruleSetId: RuleSetId) {
        loopJob?.cancel()
        tingJob?.cancel()
        spotlightJob?.cancel()
        settledRoundId = null
        val settings = _uiState.value.settings
        val profile = _uiState.value.profile
        val ruleInfo = RuleCatalog.get(ruleSetId)
        val stake = ruleInfo.baseScoreDefault * settings.baseStakeMultiplier

        val scores = mapOf(
            Seat.SOUTH to profile.bankroll,
            Seat.EAST to 10000,
            Seat.NORTH to 10000,
            Seat.WEST to 10000
        )

        soundManager.playShuffle()
        val state = GameEngine.startNewRound(
            ruleSetId = ruleSetId,
            dealerSeat = Seat.SOUTH,
            roundNumber = 1,
            baseStake = stake,
            scoresBySeat = scores
        )

        _uiState.update {
            it.copy(
                destination = AppDestination.TABLE,
                tableState = state,
                selectedTileId = null,
                swapPickedIds = emptySet(),
                knockArmActive = false,
                pendingChiOption = null,
                pendingKongOption = null,
                actionBanners = emptyList(),
                discardSpotlight = null,
                humanCurrentWaits = emptyList(),
                humanDiscardToTing = emptyMap(),
                rulesModalRuleId = null,
                pendingNewGameRuleId = null
            )
        }
        announceOpeningSpecials(state)
        onTableStateChanged(state)
    }

    fun startNextRound() {
        val role = _uiState.value.lanState.role
        if (role == LanRole.CLIENT) return
        val prev = _uiState.value.tableState ?: return
        loopJob?.cancel()
        tingJob?.cancel()
        spotlightJob?.cancel()
        settledRoundId = null

        val nextDealer = prev.settlement?.winners?.firstOrNull()?.seat ?: prev.dealerSeat.nextCounterClockwise()
        val server = lanHostServer
        val isHost = role == LanRole.HOST && server != null

        val nextScores = prev.players.mapValues { (seat, p) ->
            if (!isHost && seat == Seat.SOUTH) _uiState.value.profile.bankroll else p.score
        }

        soundManager.playShuffle()
        val state = GameEngine.startNewRound(
            ruleSetId = prev.ruleSetId,
            dealerSeat = nextDealer,
            roundNumber = prev.roundNumber + 1,
            baseStake = prev.baseStake,
            scoresBySeat = nextScores,
            humanSeats = if (isHost) server!!.connectedHumanSeats() else setOf(Seat.SOUTH),
            customNames = if (isHost) server!!.customNames() else emptyMap()
        )

        _uiState.update {
            it.copy(
                tableState = state,
                selectedTileId = null,
                swapPickedIds = emptySet(),
                knockArmActive = false,
                pendingChiOption = null,
                pendingKongOption = null,
                actionBanners = emptyList(),
                discardSpotlight = null,
                humanCurrentWaits = emptyList(),
                humanDiscardToTing = emptyMap()
            )
        }
        announceOpeningSpecials(state)
        if (isHost) server!!.broadcastGameState(state, soundHint = "shuffle")
        onTableStateChanged(state)
    }

    private fun announceOpeningSpecials(state: GameTableState) {
        if (state.openingSpecials.isNotEmpty()) {
            for (sp in state.openingSpecials) {
                pushBanner(sp.seat, "${sp.name}!", highlight = true)
            }
        }
    }

    // ==================== Human Tile Interactions ====================

    fun onHumanTileClicked(tileId: Int) {
        val state = _uiState.value.tableState ?: return
        val mySeat = localSeat
        val human = state.player(mySeat)

        if (state.phase == GamePhase.SWAP_THREE && !human.hasSubmittedSwap) {
            val picked = _uiState.value.swapPickedIds.toMutableSet()
            val clickedTile = human.allConcealedTiles.firstOrNull { it.id == tileId } ?: return
            if (tileId in picked) {
                picked.remove(tileId)
            } else {
                val existingSuit = picked.firstOrNull()?.let { id ->
                    human.allConcealedTiles.firstOrNull { it.id == id }?.type?.suit
                }
                if (existingSuit != null && existingSuit != clickedTile.type.suit) {
                    // Start fresh selection with this suit
                    picked.clear()
                }
                if (picked.size < 3) {
                    picked.add(tileId)
                }
            }
            soundManager.playSelect()
            _uiState.update { it.copy(swapPickedIds = picked) }
            return
        }

        if (state.phase == GamePhase.PLAYER_TURN &&
            state.currentTurnSeat == mySeat &&
            !human.hasKnocked
        ) {
            val tile = human.allConcealedTiles.firstOrNull { it.id == tileId } ?: return
            if (state.wildcardType != null && tile.type == state.wildcardType) {
                pushBanner(mySeat, "赖子牌建议保留", highlight = false)
                return
            }

            if (_uiState.value.knockArmActive) {
                val candidates = _uiState.value.humanDiscardToTing.keys
                if (tile.type in candidates) {
                    discardHumanTile(tileId, declareKnock = true)
                } else {
                    pushBanner(mySeat, "打出此牌无法听牌", highlight = false)
                }
                return
            }

            if (_uiState.value.selectedTileId == tileId) {
                discardHumanTile(tileId, declareKnock = false)
            } else {
                soundManager.playSelect()
                _uiState.update { it.copy(selectedTileId = tileId) }
            }
        }
    }

    fun confirmHumanSelectedDiscard() {
        val id = _uiState.value.selectedTileId ?: return
        discardHumanTile(id, declareKnock = _uiState.value.knockArmActive)
    }

    private fun discardHumanTile(tileId: Int, declareKnock: Boolean) {
        val state = _uiState.value.tableState ?: return
        val mySeat = localSeat
        if (state.phase != GamePhase.PLAYER_TURN || state.currentTurnSeat != mySeat) return

        if (_uiState.value.lanState.role == LanRole.CLIENT) {
            lanClient?.send(LanMessage.Discard(tileId, declareKnock))
            _uiState.update { it.copy(selectedTileId = null, knockArmActive = false) }
            return
        }

        val discardedTile = state.player(mySeat).allConcealedTiles.firstOrNull { it.id == tileId }
        val next = GameEngine.discardTile(state, mySeat, tileId, declareKnock)
        if (next === state) return

        val bText = if (declareKnock) {
            if (state.ruleSetId == RuleSetId.SHANGHAI_QIAOMA) "敲!" else "报听!"
        } else null
        if (declareKnock) {
            soundManager.playAction(ActionType.TING)
            pushBanner(mySeat, bText!!, highlight = true)
        } else {
            soundManager.playDiscard()
        }

        _uiState.update {
            it.copy(
                tableState = next,
                selectedTileId = null,
                knockArmActive = false
            )
        }
        if (discardedTile != null) {
            pushDiscardSpotlight(mySeat, discardedTile, holdForClaim = false, fastForward = false)
        }
        lanHostServer?.broadcastGameState(
            next,
            bannerSeat = if (bText != null) mySeat else null,
            bannerText = bText,
            bannerHighlight = bText != null,
            spotlightSeat = mySeat,
            spotlightTile = discardedTile,
            soundHint = if (declareKnock) "TING" else "discard"
        )
        onTableStateChanged(next)
    }

    fun autoRecommendSwapThree() {
        val state = _uiState.value.tableState ?: return
        if (state.phase != GamePhase.SWAP_THREE) return
        val ids = MahjongAI.chooseSwapThree(state.player(localSeat).allConcealedTiles).toSet()
        soundManager.playSelect()
        _uiState.update { it.copy(swapPickedIds = ids) }
    }

    fun confirmHumanSwapThree() {
        val state = _uiState.value.tableState ?: return
        val mySeat = localSeat
        val picked = _uiState.value.swapPickedIds.toList()
        if (picked.size != 3) return
        if (_uiState.value.lanState.role == LanRole.CLIENT) {
            lanClient?.send(LanMessage.SwapThree(picked))
            _uiState.update { it.copy(swapPickedIds = emptySet()) }
            return
        }
        val next = GameEngine.submitSwapThree(state, mySeat, picked)
        soundManager.playDiscard()
        _uiState.update { it.copy(tableState = next, swapPickedIds = emptySet()) }
        lanHostServer?.broadcastGameState(next, soundHint = "discard")
        onTableStateChanged(next)
    }

    fun selectHumanVoidSuit(suit: TileSuit) {
        val state = _uiState.value.tableState ?: return
        val mySeat = localSeat
        if (state.phase != GamePhase.VOID_SUIT) return
        if (_uiState.value.lanState.role == LanRole.CLIENT) {
            lanClient?.send(LanMessage.VoidSuit(suit))
            return
        }
        val next = GameEngine.submitVoidSuit(state, mySeat, suit)
        val bannerText = "定缺${suit.chineseName}"
        soundManager.playAction(ActionType.PONG)
        pushBanner(mySeat, bannerText, highlight = false)
        _uiState.update { it.copy(tableState = next) }
        lanHostServer?.broadcastGameState(
            next,
            bannerSeat = mySeat,
            bannerText = bannerText,
            bannerHighlight = false,
            soundHint = "PONG"
        )
        onTableStateChanged(next)
    }

    // ==================== Human Action Buttons ====================

    fun onHumanActionClicked(option: ActionOption) {
        val state = _uiState.value.tableState ?: return
        val mySeat = localSeat
        when (state.phase) {
            GamePhase.PLAYER_TURN -> {
                if (state.currentTurnSeat != mySeat) return
                when (option.type) {
                    ActionType.TING -> {
                        val toggled = !_uiState.value.knockArmActive
                        soundManager.playSelect()
                        _uiState.update {
                            it.copy(
                                knockArmActive = toggled,
                                selectedTileId = null
                            )
                        }
                    }
                    ActionType.CONCEALED_KONG, ActionType.ADDED_KONG -> {
                        if (option.kongTiles.size > 1) {
                            _uiState.update { it.copy(pendingKongOption = option) }
                        } else {
                            executeHumanSelfAction(option)
                        }
                    }
                    ActionType.HU -> executeHumanSelfAction(option)
                    else -> {}
                }
            }
            GamePhase.CLAIM_WINDOW, GamePhase.ROB_KONG_WINDOW -> {
                if (mySeat !in state.claimOptionsBySeat) return
                if (option.type == ActionType.CHI && option.chiCombinations.size > 1) {
                    _uiState.update { it.copy(pendingChiOption = option) }
                    return
                }
                executeHumanClaim(option)
            }
            else -> {}
        }
    }

    fun chooseKongTileFromMenu(tileType: TileType) {
        val opt = _uiState.value.pendingKongOption ?: return
        _uiState.update { it.copy(pendingKongOption = null) }
        executeHumanSelfAction(opt.copy(kongTiles = listOf(tileType)))
    }

    fun chooseChiCombinationFromMenu(combo: ChiCombination) {
        val opt = _uiState.value.pendingChiOption ?: return
        _uiState.update { it.copy(pendingChiOption = null) }
        executeHumanClaim(opt.copy(chiCombinations = listOf(combo)))
    }

    fun dismissSubMenus() {
        _uiState.update { it.copy(pendingChiOption = null, pendingKongOption = null) }
    }

    private fun executeHumanSelfAction(option: ActionOption) {
        val state = _uiState.value.tableState ?: return
        val mySeat = localSeat
        if (_uiState.value.lanState.role == LanRole.CLIENT) {
            lanClient?.send(LanMessage.SelfAction(option.type, option.kongTiles.firstOrNull()))
            _uiState.update {
                it.copy(selectedTileId = null, knockArmActive = false, pendingKongOption = null)
            }
            return
        }
        val next = GameEngine.performSelfAction(state, mySeat, option)
        soundManager.playAction(option.type)
        pushBanner(mySeat, "${option.label}!", highlight = true)
        _uiState.update {
            it.copy(
                tableState = next,
                selectedTileId = null,
                knockArmActive = false,
                pendingKongOption = null
            )
        }
        lanHostServer?.broadcastGameState(
            next,
            bannerSeat = mySeat,
            bannerText = "${option.label}!",
            bannerHighlight = true,
            soundHint = option.type.name
        )
        onTableStateChanged(next)
    }

    private fun executeHumanClaim(option: ActionOption) {
        val state = _uiState.value.tableState ?: return
        val mySeat = localSeat
        if (_uiState.value.lanState.role == LanRole.CLIENT) {
            val chiIds = option.chiCombinations.firstOrNull()?.tilesInHand?.map { it.id }.orEmpty()
            lanClient?.send(LanMessage.ClaimAction(option.type, chiIds))
            _uiState.update { it.copy(pendingChiOption = null) }
            return
        }
        val next = GameEngine.submitClaimResponse(state, mySeat, option)
        val didResolve = next.phase != GamePhase.CLAIM_WINDOW && next.phase != GamePhase.ROB_KONG_WINDOW
        val announcement = if (didResolve) {
            clearDiscardSpotlight()
            detectClaimAnnouncement(state, next)?.also { ann ->
                playSoundHint(ann.soundHint)
                pushBanner(ann.seat, ann.text, highlight = true)
            }
        } else null
        _uiState.update {
            it.copy(
                tableState = next,
                pendingChiOption = null
            )
        }
        lanHostServer?.broadcastGameState(
            next,
            bannerSeat = announcement?.seat,
            bannerText = announcement?.text,
            bannerHighlight = announcement != null,
            soundHint = announcement?.soundHint
        )
        onTableStateChanged(next)
    }

    // ==================== Reactive Game Loop & AI Driver ====================

    private fun onTableStateChanged(state: GameTableState) {
        val mySeat = localSeat
        val dongbeiStatus = if (state.ruleSetId == RuleSetId.DONGBEI_MAHJONG) {
            FanEvaluator.inspectDongbeiStatus(state.player(mySeat))
        } else null
        _uiState.update { it.copy(dongbeiStatus = dongbeiStatus) }

        recomputeHumanTingHints(state)

        if (state.phase == GamePhase.ROUND_OVER) {
            if (_uiState.value.lanState.role == LanRole.NONE) {
                clearSavedGameInternal()
            }
            clearDiscardSpotlight()
            handleRoundOver(state)
            return
        }

        if (_uiState.value.lanState.role == LanRole.CLIENT) return
        if (_uiState.value.lanState.role == LanRole.NONE) {
            persistSinglePlayerState(state)
        }

        loopJob?.cancel()
        loopJob = viewModelScope.launch {
            driveStateAsync(state)
        }
    }

    private fun recomputeHumanTingHints(state: GameTableState) {
        tingJob?.cancel()
        if (!_uiState.value.settings.showTingHints) {
            _uiState.update { it.copy(humanCurrentWaits = emptyList(), humanDiscardToTing = emptyMap()) }
            return
        }
        val mySeat = localSeat
        val human = state.player(mySeat)
        if (human.hasWon || state.phase == GamePhase.SWAP_THREE || state.phase == GamePhase.VOID_SUIT || state.phase == GamePhase.ROUND_OVER) {
            _uiState.update { it.copy(humanCurrentWaits = emptyList(), humanDiscardToTing = emptyMap()) }
            return
        }

        tingJob = viewModelScope.launch {
            val (curWaits, discardMap) = withContext(Dispatchers.Default) {
                if (state.phase == GamePhase.PLAYER_TURN && state.currentTurnSeat == mySeat) {
                    val map = TingCalculator.getDiscardToTingMap(state, mySeat, ignoreKnockRequirement = true)
                    emptyList<TingTileInfo>() to map
                } else if (human.hand.size % 3 == 1) {
                    val waits = TingCalculator.getWaitingTiles(state, mySeat, ignoreKnockRequirement = true)
                    waits to emptyMap<TileType, List<TingTileInfo>>()
                } else {
                    emptyList<TingTileInfo>() to emptyMap<TileType, List<TingTileInfo>>()
                }
            }
            _uiState.update {
                it.copy(
                    humanCurrentWaits = curWaits,
                    humanDiscardToTing = discardMap
                )
            }
        }
    }

    private suspend fun driveStateAsync(initial: GameTableState) {
        var cur = initial
        val mySeat = localSeat
        val settings = _uiState.value.settings
        val speedDelay = if (cur.player(mySeat).hasWon) 140L else settings.gameSpeed.aiDelayMs
        val server = lanHostServer

        when (cur.phase) {
            GamePhase.SWAP_THREE -> {
                var changed = false
                for (seat in Seat.entries) {
                    val p = cur.player(seat)
                    if (!p.isHuman && !p.hasSubmittedSwap) {
                        val ids = withContext(Dispatchers.Default) {
                            MahjongAI.chooseSwapThree(p.allConcealedTiles)
                        }
                        cur = GameEngine.submitSwapThree(cur, seat, ids)
                        changed = true
                    }
                }
                if (changed) {
                    _uiState.update { it.copy(tableState = cur) }
                    server?.broadcastGameState(cur)
                    if (cur.phase != GamePhase.SWAP_THREE) onTableStateChanged(cur)
                }
            }

            GamePhase.VOID_SUIT -> {
                var changed = false
                for (seat in Seat.entries) {
                    val p = cur.player(seat)
                    if (!p.isHuman && !p.hasSubmittedVoid) {
                        val suit = withContext(Dispatchers.Default) {
                            MahjongAI.chooseVoidSuit(p.allConcealedTiles)
                        }
                        cur = GameEngine.submitVoidSuit(cur, seat, suit)
                        changed = true
                    }
                }
                if (changed) {
                    _uiState.update { it.copy(tableState = cur) }
                    server?.broadcastGameState(cur)
                    if (cur.phase != GamePhase.VOID_SUIT) onTableStateChanged(cur)
                }
            }

            GamePhase.PLAYER_TURN -> {
                val seat = cur.currentTurnSeat
                val player = cur.player(seat)

                if (player.isHuman) {
                    if (player.hasKnocked) {
                        val hasHu = cur.selfOptions.any { it.type == ActionType.HU }
                        if (!hasHu && player.drawnTile != null) {
                            delay(420L)
                            if (seat == mySeat) {
                                discardHumanTile(player.drawnTile.id, declareKnock = false)
                            } else {
                                handleHostClientMessage(seat, LanMessage.Discard(player.drawnTile.id, false))
                            }
                        }
                    }
                    return
                }

                // AI turn
                delay(speedDelay)
                val selfChoice = withContext(Dispatchers.Default) {
                    MahjongAI.chooseSelfAction(cur, seat, cur.selfOptions, settings.aiDifficulty)
                }
                if (selfChoice != null) {
                    val next = GameEngine.performSelfAction(cur, seat, selfChoice)
                    soundManager.playAction(selfChoice.type)
                    pushBanner(seat, "${selfChoice.label}!", highlight = true)
                    _uiState.update { it.copy(tableState = next) }
                    server?.broadcastGameState(
                        next,
                        bannerSeat = seat,
                        bannerText = "${selfChoice.label}!",
                        bannerHighlight = true,
                        soundHint = selfChoice.type.name
                    )
                    onTableStateChanged(next)
                } else {
                    val (discard, knock) = withContext(Dispatchers.Default) {
                        val d = MahjongAI.chooseDiscard(cur, seat, settings.aiDifficulty)
                        val k = MahjongAI.shouldKnock(cur, seat, d, settings.aiDifficulty)
                        d to k
                    }
                    val next = GameEngine.discardTile(cur, seat, discard.id, declareKnock = knock)
                    val bText = if (knock) {
                        if (cur.ruleSetId == RuleSetId.SHANGHAI_QIAOMA) "敲!" else "报听!"
                    } else null
                    if (knock) {
                        soundManager.playAction(ActionType.TING)
                        pushBanner(seat, bText!!, highlight = true)
                    } else {
                        soundManager.playDiscard()
                    }
                    val holdForClaim = next.phase == GamePhase.CLAIM_WINDOW &&
                        mySeat in next.claimOptionsBySeat
                    _uiState.update { it.copy(tableState = next) }
                    pushDiscardSpotlight(
                        seat = seat,
                        tile = discard,
                        holdForClaim = holdForClaim,
                        fastForward = cur.player(mySeat).hasWon
                    )
                    server?.broadcastGameState(
                        next,
                        bannerSeat = if (bText != null) seat else null,
                        bannerText = bText,
                        bannerHighlight = bText != null,
                        spotlightSeat = seat,
                        spotlightTile = discard,
                        soundHint = if (knock) "TING" else "discard"
                    )
                    onTableStateChanged(next)
                }
            }

            GamePhase.CLAIM_WINDOW, GamePhase.ROB_KONG_WINDOW -> {
                // Submit all AI responses first
                var updated = cur
                for ((seat, opts) in cur.claimOptionsBySeat) {
                    if (!cur.player(seat).isHuman && seat !in updated.claimResponses) {
                        val choice = withContext(Dispatchers.Default) {
                            if (cur.phase == GamePhase.ROB_KONG_WINDOW) {
                                opts.firstOrNull { it.type == ActionType.HU } ?: ActionOption(ActionType.PASS)
                            } else {
                                MahjongAI.chooseClaim(updated, seat, opts, settings.aiDifficulty)
                            }
                        }
                        updated = GameEngine.submitClaimResponse(updated, seat, choice)
                    }
                }

                val anyHumanPending = cur.claimOptionsBySeat.keys.any { seat ->
                    cur.player(seat).isHuman && seat !in cur.claimResponses
                }

                if (anyHumanPending) {
                    if (updated !== cur) {
                        _uiState.update { it.copy(tableState = updated) }
                        server?.broadcastGameState(updated)
                    }
                } else {
                    delay(speedDelay / 2)
                    val didResolve = updated.phase != GamePhase.CLAIM_WINDOW && updated.phase != GamePhase.ROB_KONG_WINDOW
                    val announcement = if (didResolve) {
                        clearDiscardSpotlight()
                        detectClaimAnnouncement(cur, updated)?.also { ann ->
                            playSoundHint(ann.soundHint)
                            pushBanner(ann.seat, ann.text, highlight = true)
                        }
                    } else null
                    _uiState.update { it.copy(tableState = updated) }
                    server?.broadcastGameState(
                        updated,
                        bannerSeat = announcement?.seat,
                        bannerText = announcement?.text,
                        bannerHighlight = announcement != null,
                        soundHint = announcement?.soundHint
                    )
                    onTableStateChanged(updated)
                }
            }

            GamePhase.LOBBY, GamePhase.ROUND_OVER -> {}
        }
    }

    private fun handleRoundOver(state: GameTableState) {
        val settlement = state.settlement ?: return
        if (settledRoundId == state.roundNumber) return
        settledRoundId = state.roundNumber

        if (!settlement.isDraw) {
            soundManager.playHuFanfare()
        }

        val mySeat = localSeat
        val profile = _uiState.value.profile
        val humanWinner = settlement.winners.firstOrNull { it.seat == mySeat }
        val delta = settlement.totalDeltaBySeat[mySeat] ?: 0
        val newBankroll = maxOf(0, profile.bankroll + delta)

        val curStats = profile.statsByRule[state.ruleSetId] ?: RuleStats(state.ruleSetId)
        val newHighestFan = maxOf(curStats.highestFan, humanWinner?.totalFan ?: 0)
        val updatedRuleStats = curStats.copy(
            gamesPlayed = curStats.gamesPlayed + 1,
            wins = curStats.wins + if (humanWinner != null) 1 else 0,
            ziMoWins = curStats.ziMoWins + if (humanWinner?.isZiMo == true) 1 else 0,
            highestFan = newHighestFan,
            netScore = curStats.netScore + delta
        )

        val outcomeLabel = when {
            humanWinner != null && humanWinner.isZiMo -> "自摸胡"
            humanWinner != null -> "接炮胡"
            settlement.isDraw -> "流局"
            else -> "${state.player(settlement.winners.first().seat).name}胡"
        }
        val topFanName = humanWinner?.fans?.maxByOrNull { it.fan }?.name
            ?: settlement.winners.firstOrNull()?.fans?.maxByOrNull { it.fan }?.name
            ?: "流局"

        val historyItem = RoundHistoryRecord(
            timestampMs = System.currentTimeMillis(),
            ruleSetId = state.ruleSetId,
            outcomeLabel = outcomeLabel,
            topFanName = topFanName,
            totalFan = humanWinner?.totalFan ?: settlement.winners.firstOrNull()?.totalFan ?: 0,
            scoreDelta = delta,
            remainingBankroll = newBankroll
        )

        val updatedProfile = profile.copy(
            bankroll = newBankroll,
            statsByRule = profile.statsByRule + (state.ruleSetId to updatedRuleStats),
            recentHistory = (listOf(historyItem) + profile.recentHistory).take(BackupCodec.MAX_HISTORY_RECORDS)
        )
        storage.saveProfile(updatedProfile)
        _uiState.update { it.copy(profile = updatedProfile) }
    }

    private fun pushBanner(seat: Seat, text: String, highlight: Boolean) {
        val id = bannerCounter++
        val banner = ActionBanner(id, seat, text, highlight)
        _uiState.update { it.copy(actionBanners = it.actionBanners + banner) }
        viewModelScope.launch {
            delay(1300L)
            _uiState.update { state ->
                state.copy(actionBanners = state.actionBanners.filterNot { it.id == id })
            }
        }
    }

    private fun pushDiscardSpotlight(
        seat: Seat,
        tile: TileInstance,
        holdForClaim: Boolean,
        fastForward: Boolean
    ) {
        spotlightJob?.cancel()
        val id = spotlightCounter++
        val spotlight = DiscardSpotlight(id = id, seat = seat, tile = tile)
        _uiState.update { it.copy(discardSpotlight = spotlight) }
        if (!holdForClaim) {
            spotlightJob = viewModelScope.launch {
                delay(if (fastForward) 500L else 1150L)
                _uiState.update { state ->
                    if (state.discardSpotlight?.id == id) state.copy(discardSpotlight = null) else state
                }
            }
        }
    }

    private fun clearDiscardSpotlight() {
        spotlightJob?.cancel()
        _uiState.update { state ->
            if (state.discardSpotlight != null) state.copy(discardSpotlight = null) else state
        }
    }

    override fun onCleared() {
        super.onCleared()
        loopJob?.cancel()
        tingJob?.cancel()
        spotlightJob?.cancel()
        lanDiscovery.releaseAll()
        lanHostServer?.stop()
        lanClient?.disconnect(sendLeave = false)
        soundManager.release()
    }
}
