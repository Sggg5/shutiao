package com.friescraft.spatial.game

import com.pico.spatial.core.math.Vector3

enum class GameMode { GALLERY, SANDBOX, TOWER }

enum class Lang { ZH, EN }

enum class BlockKind(val isFry: Boolean, val fryLength: Float = 0f, val mass: Float = 0.03f) {
    FRY_S(isFry = true, fryLength = 0.24f, mass = 0.03f),
    FRY_M(isFry = true, fryLength = 0.40f, mass = 0.03f),
    FRY_L(isFry = true, fryLength = 0.56f, mass = 0.03f),
    NUGGET(isFry = false, fryLength = 0f, mass = 0.09f),
    PATTY(isFry = false, fryLength = 0f, mass = 0.12f)
}

enum class PresetId(val icon: String) {
    TRICERATOPS("🦖"),
    MAIDADLONG("🦕"),
    TURTLE("🐢"),
    CRAB("🦀"),
    ARCHES("🟡"),
    HEART("❤️"),
    ROCKET("🚀"),
    OCTOPUS("🐙"),
    CACTUS("🌵"),
    CAKE("🎂"),
    SNOWMAN("⛄"),
    CROWN("👑")
}

data class DifficultyLevel(
    val index: Int,
    val key: String,
    val goal: Float,
    val budget: Int,
    val wind: Boolean,
    val windMax: Float,
    val friction: Float
)

val DIFFICULTY_LEVELS = listOf(
    DifficultyLevel(index = 0, key = "easy", goal = 0.55f, budget = 20, wind = false, windMax = 0f, friction = 0.60f),
    DifficultyLevel(index = 1, key = "pro", goal = 0.80f, budget = 16, wind = true, windMax = 0.05f, friction = 0.50f),
    DifficultyLevel(index = 2, key = "wild", goal = 1.05f, budget = 14, wind = true, windMax = 0.14f, friction = 0.42f)
)

val FRY_COLOR_HEX = listOf(
    "0xF2C14EFF",
    "0xEFBB40FF",
    "0xF5CA63FF",
    "0xEDB53AFF",
    "0xF7D27AFF"
)

data class PresetPiece(
    val kind: BlockKind,
    val center: Vector3,
    val dir: Vector3 = Vector3(0f, 1f, 0f),
    val length: Float = 0.40f,
    val scale: Vector3 = Vector3(1f, 1f, 1f)
)

data class BestRecord(
    val fries: Int,
    val height: Float
)

data class GameUiState(
    val lang: Lang = Lang.ZH,
    val mode: GameMode = GameMode.GALLERY,
    val selectedPreset: PresetId = PresetId.TRICERATOPS,
    val spawnKind: BlockKind = BlockKind.FRY_M,
    val blueprintPreset: PresetId = PresetId.TRICERATOPS,
    val blueprintVisible: Boolean = false,
    val levelIndex: Int = 0,
    val towerRunning: Boolean = false,
    val windActive: Boolean = false,
    val muted: Boolean = false,
    val blockCount: Int = 0,
    val fryCount: Int = 0,
    val otherCount: Int = 0,
    val towerHeight: Float = 0f,
    val stabilityPct: Int = 100,
    val stableTime: Float = 0f,
    val bestRecords: Map<Int, BestRecord> = emptyMap(),
    val hasSelectedGalleryBlock: Boolean = false,
    val selectedGalleryIsFry: Boolean = false,
    val toastMessage: String? = null,
    val toastId: Long = 0L,
    val ghostYawDeg: Int = 0,
    val ghostTiltDeg: Int = 0,
    val trayYawDeg: Int = 0
)

object GameStrings {
    fun appTitle(lang: Lang) = if (lang == Lang.ZH) "薯条建筑师" else "FriesCraft"
    fun subtitle(lang: Lang) = if (lang == Lang.ZH) "真物理重力 · 会倒、会滑、会塌" else "Real gravity physics · tip, slide & collapse"

    fun tabLabel(lang: Lang, mode: GameMode): String = when (mode) {
        GameMode.GALLERY -> if (lang == Lang.ZH) "📖 图鉴" else "📖 Gallery"
        GameMode.SANDBOX -> if (lang == Lang.ZH) "🖐️ 自由搭" else "🖐️ Sandbox"
        GameMode.TOWER -> if (lang == Lang.ZH) "🗼 挑战" else "🗼 Challenge"
    }

    fun presetName(lang: Lang, id: PresetId): String = if (lang == Lang.ZH) when (id) {
        PresetId.TRICERATOPS -> "官方三角龙"
        PresetId.MAIDADLONG -> "网红麦当龙"
        PresetId.TURTLE -> "薯条小乌龟"
        PresetId.CRAB -> "麦当大闸蟹"
        PresetId.ARCHES -> "金拱门 M"
        PresetId.HEART -> "薯条爱心"
        PresetId.ROCKET -> "薯条火箭"
        PresetId.OCTOPUS -> "薯条章鱼"
        PresetId.CACTUS -> "仙人掌盆栽"
        PresetId.CAKE -> "生日蜡烛蛋糕"
        PresetId.SNOWMAN -> "麦乐鸡雪人"
        PresetId.CROWN -> "麦门皇冠"
    } else when (id) {
        PresetId.TRICERATOPS -> "Triceratops"
        PresetId.MAIDADLONG -> "Fry Dragon"
        PresetId.TURTLE -> "Fry Turtle"
        PresetId.CRAB -> "McCrab"
        PresetId.ARCHES -> "Golden Arches"
        PresetId.HEART -> "Fry Heart"
        PresetId.ROCKET -> "Fry Rocket"
        PresetId.OCTOPUS -> "Fry Octopus"
        PresetId.CACTUS -> "Cactus Pot"
        PresetId.CAKE -> "Birthday Cake"
        PresetId.SNOWMAN -> "Nugget Snowman"
        PresetId.CROWN -> "McCrown"
    }

    fun spawnLabel(lang: Lang, kind: BlockKind): String = if (lang == Lang.ZH) when (kind) {
        BlockKind.FRY_S -> "短薯条"
        BlockKind.FRY_M -> "中薯条"
        BlockKind.FRY_L -> "长薯条"
        BlockKind.NUGGET -> "麦乐鸡"
        BlockKind.PATTY -> "肉饼"
    } else when (kind) {
        BlockKind.FRY_S -> "Short Fry"
        BlockKind.FRY_M -> "Med Fry"
        BlockKind.FRY_L -> "Long Fry"
        BlockKind.NUGGET -> "Nugget"
        BlockKind.PATTY -> "Patty"
    }

    fun levelName(lang: Lang, index: Int): String = if (lang == Lang.ZH) {
        listOf("新手", "老手", "妖风").getOrElse(index) { "新手" }
    } else {
        listOf("Easy", "Pro", "Wild Wind").getOrElse(index) { "Easy" }
    }

    fun sectionGallery(lang: Lang) = if (lang == Lang.ZH) "灵感图鉴 · 12 种造型" else "Inspiration Gallery · 12 Shapes"
    fun sectionSelected(lang: Lang) = if (lang == Lang.ZH) "微调选中积木" else "Adjust Selected Piece"
    fun sectionSpawn(lang: Lang) = if (lang == Lang.ZH) "选积木 · 点餐盘放置" else "Pick Piece · Tap Tray to Drop"
    fun sectionPose(lang: Lang) = if (lang == Lang.ZH) "角度与放置" else "Pose & Drop"
    fun sectionBlueprint(lang: Lang) = if (lang == Lang.ZH) "蓝图模式 · 照着拼" else "Blueprint Overlay"
    fun sectionStats(lang: Lang) = if (lang == Lang.ZH) "物理数据" else "Physics Stats"
    fun sectionDifficulty(lang: Lang) = if (lang == Lang.ZH) "选难度" else "Difficulty"

    fun dropHere(lang: Lang) = if (lang == Lang.ZH) "🍟 放下积木" else "🍟 Drop Piece"
    fun undo(lang: Lang) = if (lang == Lang.ZH) "↩︎ 撤销" else "↩︎ Undo"
    fun clear(lang: Lang) = if (lang == Lang.ZH) "🧹 清空" else "🧹 Clear"
    fun showBlueprint(lang: Lang, visible: Boolean) = if (visible) {
        if (lang == Lang.ZH) "🙈 隐藏蓝图" else "🙈 Hide Blueprint"
    } else {
        if (lang == Lang.ZH) "👁️ 显示蓝图" else "👁️ Show Blueprint"
    }
    fun startChallenge(lang: Lang) = if (lang == Lang.ZH) "▶️ 开始挑战" else "▶️ Start Challenge"
    fun restart(lang: Lang) = if (lang == Lang.ZH) "🔄 重来" else "🔄 Restart"
    fun resetView(lang: Lang) = if (lang == Lang.ZH) "🎥 复位" else "🎥 Reset"
    fun muteLabel(lang: Lang, muted: Boolean) = if (muted) {
        if (lang == Lang.ZH) "🔇 静音" else "🔇 Muted"
    } else {
        if (lang == Lang.ZH) "🔊 音效" else "🔊 Sound"
    }
    fun delete(lang: Lang) = if (lang == Lang.ZH) "🗑️ 删除" else "🗑️ Delete"
    fun statsEmpty(lang: Lang) = if (lang == Lang.ZH) "餐盘空空如也，点餐盘放下积木" else "Tray is empty. Tap the tray to place a piece."
    fun windTag(lang: Lang) = if (lang == Lang.ZH) "💨 妖风来袭！扶稳你的塔！" else "💨 Wind gust! Hold your tower!"
    fun galleryHint(lang: Lang) = if (lang == Lang.ZH)
        "点选积木可旋转、缩放、删除。切到「自由搭」或「挑战」体验真实重力物理！"
    else
        "Tap a piece to nudge, resize, or delete. Switch to Sandbox or Challenge for live gravity!"
    fun sandboxHint(lang: Lang) = if (lang == Lang.ZH)
        "技巧：单根立不住，三根斜靠成「帐篷」最稳；重物铺底。"
    else
        "Tip: one fry tips over. Lean 3 into a tent base and put heavy pieces low."
    fun towerHint(lang: Lang) = if (lang == Lang.ZH)
        "限定薯条搭塔，达标且稳住 5 秒获胜。新手 20 根无风 · 老手 16 根轻风 · 妖风 14 根强风 💨"
    else
        "Reach target height with fries only and hold steady 5s. Easy 20 · Pro 16 (light wind) · Wild 14 (strong gusts)."
}
