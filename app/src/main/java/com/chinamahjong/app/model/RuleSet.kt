package com.chinamahjong.app.model

enum class RuleSetId(val id: String) {
    SICHUAN_XUEZHAN("sichuan"),
    GUOBIAO("guobiao"),
    GUANGDONG_TUIDAOHU("guangdong"),
    SHANGHAI_QIAOMA("shanghai"),
    CHANGSHA_MAHJONG("changsha"),
    HONGZHONG_LAIZI("hongzhong"),
    DONGBEI_MAHJONG("dongbei"),
    BEIJING_MAHJONG("beijing")
}

data class RuleSetInfo(
    val id: RuleSetId,
    val chineseName: String,
    val regionLabel: String,
    val tagline: String,
    val deckSize: Int,
    val allowsChi: Boolean,
    val allowsDotPao: Boolean,
    val requiresKnockToWin: Boolean,
    val usesVoidSuit: Boolean,
    val usesSwapThree: Boolean,
    val usesFlowers: Boolean,
    val usesWildcard: Boolean,
    val horseCount: Int,
    val minFanToWin: Int,
    val baseScoreDefault: Int,
    val highlightBadges: List<String>,
    val overviewParagraph: String,
    val coreRulesBullets: List<String>,
    val fanTable: List<Pair<String, String>>
)

object RuleCatalog {
    val allRuleSets: List<RuleSetInfo> = listOf(
        RuleSetInfo(
            id = RuleSetId.SICHUAN_XUEZHAN,
            chineseName = "四川血战到底",
            regionLabel = "西南",
            tagline = "换三张·定缺一门·血战三家胡",
            deckSize = 108,
            allowsChi = false,
            allowsDotPao = true,
            requiresKnockToWin = false,
            usesVoidSuit = true,
            usesSwapThree = true,
            usesFlowers = false,
            usesWildcard = false,
            horseCount = 0,
            minFanToWin = 0,
            baseScoreDefault = 50,
            highlightBadges = listOf("108张", "换三张", "定缺", "血战到底"),
            overviewParagraph = "流行于川渝地区的国民玩法，仅使用万、条、筒共108张牌。开局换三张、定缺一门，胡牌后牌局继续，直至三家胡牌或摸完牌墙，节奏极快且翻倍刺激。",
            coreRulesBullets = listOf(
                "仅万条筒108张，无风牌、箭牌、花牌，不可吃牌。",
                "开局必选同花色3张牌进行【换三张】，随后【定缺】一门花色。",
                "手牌与副露中含有定缺花色牌时不可胡牌（未打完缺牌流局算花猪）。",
                "一家胡牌后退出本轮但牌局不结束，直到三家胡牌或摸空牌墙（血战到底）。",
                "支持一炮多响；明杠、暗杠、补杠触发【刮风下雨】即时结算。",
                "流局查花猪（赔三家封顶）、查大叫（未听牌赔听牌者最大番）。"
            ),
            fanTable = listOf(
                "平胡" to "0番（1倍）",
                "对对胡 / 金钩钓" to "1番（2倍）",
                "清一色 / 七对 / 带幺九" to "2番（4倍）",
                "龙七对 / 将对" to "3番（8倍）",
                "清七对 / 清对" to "3~4番",
                "自摸 / 杠上花 / 杠上炮 / 抢杠胡 / 海底" to "+1番",
                "根（四归一或杠牌）" to "每根+1番（6番封顶）"
            )
        ),
        RuleSetInfo(
            id = RuleSetId.GUOBIAO,
            chineseName = "国标麻将",
            regionLabel = "全国",
            tagline = "144张全牌·88种正统番种·8番起胡",
            deckSize = 144,
            allowsChi = true,
            allowsDotPao = true,
            requiresKnockToWin = false,
            usesVoidSuit = false,
            usesSwapThree = false,
            usesFlowers = true,
            usesWildcard = false,
            horseCount = 0,
            minFanToWin = 8,
            baseScoreDefault = 20,
            highlightBadges = listOf("144张", "8番起胡", "可吃", "补花"),
            overviewParagraph = "中国国家体育总局制定的竞技麻将标准（MCR），使用144张全牌（含春夏秋冬梅兰竹菊8花）。核心规则为“8番起胡”，鼓励做大牌与多种番种组合，花牌番不计入8番门槛。",
            coreRulesBullets = listOf(
                "144张全牌，摸到花牌自动放至明区并从牌尾补牌（补花）。",
                "可吃、碰、杠，必须满足主番种合计 ≥ 8番方可胡牌（花牌不计入起胡番）。",
                "遵循不重复原则（如清一色不计无字与缺一门，碰碰和不计平和）。",
                "点炮时点炮者赔（8+番数）×底分，其余两家各付8×底分；自摸三家均付（8+番数）×底分。"
            ),
            fanTable = listOf(
                "大四喜 / 大三元 / 绿一色 / 九莲宝灯 / 十三幺" to "88番",
                "清幺九 / 小四喜 / 小三元 / 字一色 / 四暗刻" to "64番",
                "一色四同顺 / 一色四节高" to "48番",
                "一色四步高 / 三杠 / 混幺九" to "32番",
                "七对 / 七星不靠 / 清一色 / 一色三同顺 / 一色三节高" to "24番",
                "清龙 / 三色双龙会 / 全大 / 全中 / 全小" to "16番",
                "妙手回春 / 海底捞月 / 杠上开花 / 抢杠和 / 组合龙" to "8番",
                "碰碰和 / 混一色 / 三色三步高 / 五门齐 / 箭刻" to "6~2番",
                "门前清 / 平和 / 断幺 / 边张 / 嵌张 / 单钓 / 自摸" to "2~1番"
            )
        ),
        RuleSetInfo(
            id = RuleSetId.GUANGDONG_TUIDAOHU,
            chineseName = "广东推倒胡",
            regionLabel = "华南",
            tagline = "136张无花·不可吃·抢杠包三家·买4马",
            deckSize = 136,
            allowsChi = false,
            allowsDotPao = true,
            requiresKnockToWin = false,
            usesVoidSuit = false,
            usesSwapThree = false,
            usesFlowers = false,
            usesWildcard = false,
            horseCount = 4,
            minFanToWin = 1,
            baseScoreDefault = 50,
            highlightBadges = listOf("136张", "买马4张", "不可吃", "抢杠包赔"),
            overviewParagraph = "风靡岭南的快节奏经典玩法，136张无花牌、不可吃牌，可平胡鸡胡。亮点在于“买马”翻牌博倍率与“抢杠胡包三家”，牌局紧凑爽快。",
            coreRulesBullets = listOf(
                "136张牌（万条筒+东南西北中发白），只可碰、杠，不可吃牌。",
                "支持普通平胡（鸡胡）、碰碰胡、混一色、清一色、七对、十三幺等番型。",
                "明杠、暗杠、补杠即时结算杠分；抢杠胡由被抢杠者一人包赔三家分数！",
                "胡牌后翻开牌尾4张【马牌】，按赢家门风对应牌面中马（东1/5/9/东/中，南2/6/南/发，西3/7/西/白，北4/8/北），每中一马加1倍。"
            ),
            fanTable = listOf(
                "鸡胡（普通平胡）" to "1番（1倍）",
                "碰碰胡 / 混一色" to "2~3番",
                "清一色 / 七小对" to "4番",
                "字一色 / 清碰 / 豪华七对" to "6番",
                "十三幺 / 天胡 / 地胡" to "8番",
                "自摸 / 杠上开花 / 抢杠胡" to "自摸翻倍 / 抢杠包三家",
                "买马（4张）" to "每中1马 总分+1倍"
            )
        ),
        RuleSetInfo(
            id = RuleSetId.SHANGHAI_QIAOMA,
            chineseName = "上海敲麻",
            regionLabel = "华东",
            tagline = "先敲后胡·补花算花·大牌翻倍·勒子封顶",
            deckSize = 144,
            allowsChi = true,
            allowsDotPao = true,
            requiresKnockToWin = true,
            usesVoidSuit = false,
            usesSwapThree = false,
            usesFlowers = true,
            usesWildcard = false,
            horseCount = 0,
            minFanToWin = 0,
            baseScoreDefault = 30,
            highlightBadges = listOf("144张", "先敲后胡", "算花", "勒子封顶"),
            overviewParagraph = "极具海派特色的经典麻将，144张带花牌。特色在于听牌后必须先“敲（报听）”才拥有胡牌资格，并以“花数×牌型翻倍”计分，高牌触发勒子封顶。",
            coreRulesBullets = listOf(
                "144张全牌含8张花牌，摸花自动补花。支持吃、碰、杠。",
                "【敲麻铁律】听牌打出牌时必须声明【敲】（报听），未敲不可胡牌（天胡除外）。",
                "敲听后进入自动摸打状态，不可再换手牌（可暗杠不改听张）。",
                "按底花+花牌+杠花+风箭刻算花，碰碰胡/混一色/清一色/七对等大牌按倍乘算，单家最多赔付1个“勒子”封顶。"
            ),
            fanTable = listOf(
                "底花 + 花牌" to "底1花 + 每花牌1花",
                "风/箭刻子与杠" to "风箭刻+1花，明杠+1花，暗杠+2花",
                "门清 / 杠开 / 大吊车" to "×2倍",
                "碰碰胡 / 混一色" to "×2倍",
                "七对 / 清一色" to "×4倍",
                "勒子封顶" to "大牌封顶20~40倍底分"
            )
        ),
        RuleSetInfo(
            id = RuleSetId.CHANGSHA_MAHJONG,
            chineseName = "长沙麻将",
            regionLabel = "华中",
            tagline = "258做将·起手小胡·七大胡·扎2鸟",
            deckSize = 108,
            allowsChi = true,
            allowsDotPao = true,
            requiresKnockToWin = false,
            usesVoidSuit = false,
            usesSwapThree = false,
            usesFlowers = false,
            usesWildcard = false,
            horseCount = 2,
            minFanToWin = 0,
            baseScoreDefault = 40,
            highlightBadges = listOf("108张", "258做将", "起手胡", "扎2鸟"),
            overviewParagraph = "湖湘代表玩法，108张万条筒且可吃牌。最大特点是平胡（小胡）必须用二/五/八做将，但大胡不受258限制；发牌即查“板板胡、缺一色、六六顺、大四喜”起手小胡，胡后还扎2鸟翻倍！",
            coreRulesBullets = listOf(
                "108张万条筒，可吃、碰、杠。平胡必须以 2、5、8 为将牌。",
                "发牌完毕立即检测起手小胡：【大四喜】（四张同牌）、【板板胡】（无258）、【缺一色】（缺一门）、【六六顺】（两副刻子），即时加分。",
                "【大胡】不受258做将限制：碰碰胡、将将胡（全258）、清一色、七小对、豪华七对、杠上开花、抢杠胡、海底捞月、全求人。",
                "胡牌后从牌尾翻2张【鸟牌】，凡1、5、9即中鸟，每中1鸟总分+1倍！"
            ),
            fanTable = listOf(
                "起手小胡（大四喜/板板胡/缺一色/六六顺）" to "每项即时 +1~2倍底分",
                "平胡（须258做将）" to "1番（1倍）",
                "碰碰胡 / 清一色 / 七小对 / 将将胡" to "大胡 3~4番",
                "豪华七小对 / 双豪华" to "大胡 5~6番",
                "海底捞月 / 杠上开花 / 抢杠胡 / 全求人" to "大胡 +2~3番",
                "扎鸟（2张）" to "1/5/9中鸟，每只+1倍"
            )
        ),
        RuleSetInfo(
            id = RuleSetId.HONGZHONG_LAIZI,
            chineseName = "红中赖子麻将",
            regionLabel = "华中/流行",
            tagline = "红中万能·只自摸不点炮·四红中秒胡·抓4码",
            deckSize = 112,
            allowsChi = false,
            allowsDotPao = false,
            requiresKnockToWin = false,
            usesVoidSuit = false,
            usesSwapThree = false,
            usesFlowers = false,
            usesWildcard = true,
            horseCount = 4,
            minFanToWin = 0,
            baseScoreDefault = 50,
            highlightBadges = listOf("112张", "红中赖子", "只自摸", "抓4码"),
            overviewParagraph = "全国线上线下最火爆的赖子玩法！108张万条筒加上4张红中作为万能赖子，手握4个红中直接胡牌；平时只能自摸或抢杠胡，不能平放点炮，配合无红中翻倍与抓4码，胡牌率高又充满博弈。",
            coreRulesBullets = listOf(
                "牌库112张（万条筒+4张红中），不可吃牌，可碰、杠。",
                "【红中】为万能赖子，可替代任意牌组成顺子、刻子或对子（不可打出，不可碰杠）。",
                "起手或摸齐4张红中直接判定胡牌（四红中大满贯）！",
                "常规对局仅限【自摸】或【抢杠胡】（不可点炮平胡）。",
                "无红中硬胡总分翻倍（×2）；胡后翻4张码牌（1/5/9/红中中码，每码+1倍）。"
            ),
            fanTable = listOf(
                "平胡自摸" to "1倍基础分",
                "无红中硬胡" to "×2倍",
                "碰碰胡 / 七对 / 清一色" to "2~4番",
                "四红中直接胡" to "4番（高额直胡）",
                "杠上开花 / 抢杠胡" to "+1~2番",
                "抓码（4张）" to "1、5、9、红中中码，每码+1倍"
            )
        ),
        RuleSetInfo(
            id = RuleSetId.DONGBEI_MAHJONG,
            chineseName = "东北沈阳麻将",
            regionLabel = "东北",
            tagline = "开门·三门齐·带幺九·有叉·飘胡夹胡",
            deckSize = 136,
            allowsChi = true,
            allowsDotPao = true,
            requiresKnockToWin = false,
            usesVoidSuit = false,
            usesSwapThree = false,
            usesFlowers = false,
            usesWildcard = false,
            horseCount = 0,
            minFanToWin = 0,
            baseScoreDefault = 40,
            highlightBadges = listOf("136张", "须开门", "三门齐", "夹胡飘胡"),
            overviewParagraph = "经典沈阳东北麻将，讲究“规则严明、条件缺一不可”：胡牌必须同时满足【开门、三门齐、带幺九、有叉】四大条件（牌桌顶部提供实时4项达标指示灯！），以夹胡、飘胡、手把一极具东北豪气。",
            coreRulesBullets = listOf(
                "136张牌，可吃、碰、杠。",
                "胡牌四大硬条件（清一色/七对除外部分条件）：①【开门】至少1组明牌副露；②【三门齐】万条筒三门全有；③【带幺九】手牌或副露含1/9或字牌；④【有叉】至少1组刻子/杠（或中发白作将）。",
                "【夹胡】胡嵌张（如四六胡五）或边张（一二胡三、八九胡七）翻倍（×2）。",
                "【飘胡】全部由刻子/杠+将组成（碰碰胡）4倍（×4）！【手把一】单吊最后1张翻倍；庄家赢/输翻倍。"
            ),
            fanTable = listOf(
                "平胡（满足四条件）" to "1番（1倍）",
                "夹胡（嵌张/边张）" to "+1番（×2）",
                "手把一（单吊）" to "+1番（×2）",
                "飘胡（碰碰胡）" to "+2番（×4）",
                "清一色 / 七对" to "+3番（×8）",
                "杠上开花 / 自摸 / 庄家" to "各+1番"
            )
        ),
        RuleSetInfo(
            id = RuleSetId.BEIJING_MAHJONG,
            chineseName = "北京混儿麻将",
            regionLabel = "华北",
            tagline = "翻定混儿牌·素胡翻倍·捉五魁·一条龙",
            deckSize = 136,
            allowsChi = true,
            allowsDotPao = true,
            requiresKnockToWin = false,
            usesVoidSuit = false,
            usesSwapThree = false,
            usesFlowers = false,
            usesWildcard = true,
            horseCount = 0,
            minFanToWin = 0,
            baseScoreDefault = 40,
            highlightBadges = listOf("136张", "翻混儿", "捉五魁", "素胡×2"),
            overviewParagraph = "地道老北京京味儿玩法！每局发牌后从牌墙翻出1张牌作为混儿引子，其顺位下一张牌即成为本局万能【混儿牌】。支持报听、捉五魁、一条龙、混吊与素胡翻倍，算张精妙有趣。",
            coreRulesBullets = listOf(
                "136张牌，可吃、碰、杠、报听。",
                "每局开局翻开1张引子牌，顺延下一张为万能【混儿】（如翻八万则九万为混儿，九万翻出则一万为混儿，东→南→西→北→东，中→发→白→中）。",
                "混儿牌可当任意牌使用（不可用于吃碰杠）。不带混儿（或无混儿替代）胡牌叫【素胡】，番数翻倍！",
                "特色大番：【捉五魁】（门前4万6万单卡胡5万，+2番）、【一条龙】（同花色1~9连顺）、【七小对】、【豪华七对】。"
            ),
            fanTable = listOf(
                "平胡" to "1番",
                "素胡（未用混儿替代）" to "+1番（×2）",
                "门前清 / 报听 / 自摸" to "各+1番",
                "捉五魁（四六万卡五万）" to "+2番",
                "一条龙 / 混一色 / 碰碰胡" to "+2~3番",
                "七小对 / 清一色 / 杠上开花" to "+3~4番",
                "豪华七对" to "+5番"
            )
        )
    )

    fun get(id: RuleSetId): RuleSetInfo = allRuleSets.first { it.id == id }
}
