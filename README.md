# 中华麻将馆 (ChinaMahjong)

[![Platform](https://img.shields.io/badge/Android-7.0%2B%20(API%2024--35)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![UI](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Mode](https://img.shields.io/badge/Offline%20%26%20LAN-Wi--Fi%20%2F%20Hotspot-0F766E)](#权限与离线隐私说明)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

一款界面典雅克制、**单机纯离线可玩、支持同一 Wi-Fi / 手机热点局域网联机**的 Android 原生横屏麻将游戏（Kotlin + Jetpack Compose）。集合 8 种中国大陆代表性地方玩法，采用纯代码矢量绘牌与离线合成音效，并提供完整的**卸载重装留存与换机迁移**对战数据保存方案，以及**单机残局自动保存与续玩**。

**[下载 Android 安装包（APK，约 10.5 MB）](https://github.com/myh1203142548-alt/Android-ChinaMahjong/releases/download/v1.1.0/ChinaMahjong-1.1.0.apk)**

支持 Android 7.0 及以上设备，无需登录 GitHub 即可下载。

---

## 界面预览

| 大厅与 8 大玩法 | 四川血战多行牌河与出牌高亮 |
| :---: | :---: |
| ![大厅与玩法](docs/screenshots/lobby.png) | ![四川血战多行牌河与出牌高亮](docs/screenshots/table_sichuan_discard.png) |

| 北京混儿麻将牌桌 | 局域网 / 热点创建与搜索房间 |
| :---: | :---: |
| ![北京混儿麻将牌桌](docs/screenshots/table_beijing_wildcard.png) | ![局域网联机大厅](docs/screenshots/lan_hub.png) |

| 四座等待室与 AI 补位 | 对战数据备份与换机迁移 |
| :---: | :---: |
| ![四座等待室](docs/screenshots/lan_waiting_room.png) | ![对战数据备份与换机迁移](docs/screenshots/backup_restore.png) |

---

## 核心特性

### 1. 8 大中国大陆地方麻将玩法

| 玩法 | 地区 | 牌张 | 核心特色规则 |
| :--- | :---: | :---: | :--- |
| **四川血战到底** | 西南 | 108张 | 换三张、定缺一门、不可吃、一炮多响、刮风下雨、血战三家胡、查花猪/查大叫 |
| **国标麻将** | 全国 | 144张 | 含 8 花补花、可吃碰杠、正统番种与不重复原则、8 番起胡（花牌不计门槛） |
| **广东推倒胡** | 华南 | 136张 | 无花不可吃、鸡胡可平胡、抢杠胡包三家、买 4 马翻倍 |
| **上海敲麻** | 华东 | 144张 | 补花算花、先敲（报听）后胡、大牌倍乘、勒子封顶 |
| **长沙麻将** | 华中 | 108张 | 可吃、258 做将、起手小胡（大四喜/板板胡/缺一色/六六顺）、大胡、扎 2 鸟 |
| **红中赖子麻将** | 华中/流行 | 112张 | 红中万能赖子、只自摸/抢杠不点炮、四红中直胡、无红中翻倍、抓 4 码 |
| **东北沈阳麻将** | 东北 | 136张 | 可吃、须满足开门/三门齐/带幺九/有叉四条件（顶部实时指示灯）、夹胡/飘胡/手把一 |
| **北京混儿麻将** | 华北 | 136张 | 开局翻引子定万能混儿牌、素胡翻倍、报听、捉五魁、一条龙、豪华七对 |

### 2. 单机残局自动保存与续玩
- **全阶段自动存档**：单机对局在每次状态变化（换三张、定缺、出牌、吃碰杠胡/抢杠响应窗口）、切到后台（`ON_STOP`）或返回大厅时，自动把完整牌局快照写入本地 `saved_game_json`，覆盖全部 8 种玩法，退出或重启应用后可继续未打完的牌局。
- **大厅残局横幅**：存在未完成残局时，大厅顶部显示「残局」横幅（玩法 · 第 N 局 · 剩余牌墙 · 当前阶段 · 保存时间），对应玩法卡片额外标注「残局中」；点击「继续残局」一键回到牌桌，或点击「放弃」经二次确认后清除进度（不影响历史战绩与银两）。
- **新开牌局覆盖确认**：存在残局时选择任意玩法新开牌局，会弹出「存在未完成的残局」确认框，可选择取消、继续残局或覆盖并新开。
- **牌局状态完整还原**：快照包含牌墙、四家手牌/摸牌/副露/弃牌/花牌、分数、听牌（敲牌）状态、待响应出牌以及 `claimResponses` 已响应记录（`LanProtocol` 状态序列化同步补充 `cr` 字段）；恢复后自动重新高亮待响应的出牌。
- **残局校验与自动清理**：仅当四座齐全、仅自己（南家）为真人、处于对局中阶段且各家仍有手牌或已胡牌时才允许保存与恢复，版本不符或数据损坏的快照会被安全忽略；牌局结算后自动清除残局。

### 3. 精致横屏牌桌与离线单机体验
- **纯代码矢量牌面与离线音效**：全部 42 种麻将牌（万、条、筒、风、箭、花）由 Compose `Canvas` 绘制，并内置离线 PCM `AudioTrack` 音效合成，无需联网下载资源。
- **多行牌河与最新出牌增强**：弃牌区按显式多行矩阵排布，避免出牌超过 4 张后被裁切；最新打出的牌叠加 **放大聚焦浮层、脉冲光环边框与跳动指示箭头**，一眼看清他家新出牌张。
- **智能 AI 与辅助提示**：三档 AI 难度、可开关的听牌与剩余张数提示、玩法规则弹窗，以及虚拟银两救济机制（低于 500 银两可在大厅领取 `+3000` 救济金）。

### 4. 局域网 / 手机热点多人联机对战
- **同 Wi-Fi 或个人热点零流量联机**：支持 2–4 名玩家各自持机对战，空缺座位自动由 AI 补位；任一客户端离线后，房主自动切换为 AI 接管继续牌局。
- **自动发现 + IP 直连**：房主创建房间（默认 TCP 端口 `28688`），局域网内通过 UDP `28689` 自动广播发现房间（客户端会同时探测网段广播与热点 `.1` 网关）；如遇路由器隔离，也可直接输入房主 IP 加入。
- **防作弊状态脱敏与相对视角**：房主对每位客户端下发的牌局状态自动隐藏他家手牌、摸牌与牌墙牌面（仅保留真实张数），并仅向目标玩家发送其待响应的吃碰杠胡选项；牌桌按各自座位动态旋转，自己始终处于画面下方。

### 5. 三重离线对战数据保存与换机迁移
完整保存全部 8 种玩法统计、银两余额、最近 50 局历史记录及偏好设置（含联机昵称与上次连接 IP）：
1. **系统级自动备份与直连换机规则**：配置 `backup_rules.xml` 与 `data_extraction_rules.xml`，支持 Android Auto Backup 与手机一键换机（`<device-transfer>`）。
2. **文件导出 / 导入（SAF）**：通过系统文件选择器导出与导入 `.json` 备份文件，不依赖运行时存储权限。
3. **离线备份码（`ZHMJ1:`）**：使用 GZIP + Base64URL 压缩并附带 SHA-256 校验，可一键复制并在新设备粘贴恢复；恢复前提供数据对比预览，支持 **覆盖恢复** 与 **合并战绩**（自动去重历史记录）。

> 注：单机残局快照仅保存在本机（`saved_game_json`），用于本机续玩，不包含在以上备份与迁移数据中。

---

## 权限与离线隐私说明

- **无云端服务器、无账号、无统计埋点、无广告**：单机模式 100% 离线运行；所有战绩、设置与对局均仅存储在本地设备。
- **零运行时弹窗权限**：仅在 `AndroidManifest.xml` 中声明以下安装时权限：
  - `VIBRATE`：出牌与操作触感反馈。
  - `INTERNET`、`ACCESS_NETWORK_STATE`、`ACCESS_WIFI_STATE`、`CHANGE_WIFI_MULTICAST_STATE`：仅用于同一 Wi-Fi / 手机热点下的局域网房间发现（UDP `28689`）与点对点联机（TCP `28688`），不访问任何外部服务器。

---

## 下载与安装

点击 [下载 ChinaMahjong-1.1.0.apk](https://github.com/myh1203142548-alt/Android-ChinaMahjong/releases/download/v1.1.0/ChinaMahjong-1.1.0.apk)，支持 Android 7.0 / API 24 及以上设备，直接安装即可，下载过程无需登录 GitHub。也可以前往 [v1.1.0 Release 发布页](https://github.com/myh1203142548-alt/Android-ChinaMahjong/releases/tag/v1.1.0) 下载。  
如需验证文件完整性，可比对 Release 附带的 [SHA256SUMS.txt](https://github.com/myh1203142548-alt/Android-ChinaMahjong/releases/download/v1.1.0/SHA256SUMS.txt)：

```bash
shasum -a 256 ChinaMahjong-1.1.0.apk
```

---

## 项目结构

```text
.
├── app/
│   ├── build.gradle.kts              # 模块构建与可选 Release 签名配置
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml   # 局域网/震动安装时权限 + 系统备份规则 + 横屏配置
│       │   ├── java/com/chinamahjong/app/
│       │   │   ├── MainActivity.kt
│       │   │   ├── audio/            # SoundManager（离线 PCM 音效合成）
│       │   │   ├── data/             # BackupCodec, LocalStorage, SavedGameCodec（残局快照编解码）
│       │   │   ├── engine/           # DeckBuilder, HandAnalyzer, FanEvaluator, SpecialRuleCheckers, TingCalculator, MahjongAI, GameEngine
│       │   │   ├── model/            # Tile, Meld, RuleSet, GameState, StatsModels
│       │   │   ├── network/          # LanModels, LanProtocol, LanNetworkUtils, LanDiscovery, LanHostServer, LanClient
│       │   │   ├── viewmodel/        # MahjongViewModel
│       │   │   └── ui/               # theme/, components/, screens/
│       │   └── res/                  # 图标、主题、backup_rules.xml、data_extraction_rules.xml
│       └── test/java/com/chinamahjong/app/
│           ├── data/BackupCodecTest.kt
│           ├── data/SavedGameCodecTest.kt
│           ├── engine/FanEvaluatorTest.kt
│           ├── engine/GameEngineSimulationTest.kt
│           ├── engine/HandAnalyzerTest.kt
│           └── network/LanMultiplayerTest.kt
├── docs/screenshots/                 # 应用运行截图
├── gradle/wrapper/
├── keystore.properties.example       # 正式签名配置模板
├── CHANGELOG.md
├── LICENSE
├── build.gradle.kts
└── settings.gradle.kts
```

---

## 本地构建与测试

### 环境要求
- JDK 17
- Android SDK（`compileSdk 35`、`minSdk 24`、`targetSdk 35`）
- Gradle 8.11.1（仓库已内置 `gradlew` Wrapper）

### 常用命令

```bash
# 运行全部 JVM 单元测试（共 27 项）
./gradlew testDebugUnitTest

# 构建 Debug 安装包
./gradlew assembleDebug

# 构建 Release 安装包（未配置 keystore.properties 时自动使用默认签名）
./gradlew assembleRelease
```

### 使用自定义正式密钥签名

1. 将 `keystore.properties.example` 复制为 `keystore.properties`（已被 `.gitignore` 忽略）。
2. 填入你的密钥文件路径、别名与密码：
   ```properties
   storeFile=release.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=YOUR_KEY_ALIAS
   keyPassword=YOUR_KEY_PASSWORD
   ```
3. 执行 `./gradlew assembleRelease`，输出产物位于 `app/build/outputs/apk/release/app-release.apk`。

---

## 开源协议

本项目基于 [MIT License](LICENSE) 开源。
