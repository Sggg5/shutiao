package com.friescraft.spatial.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.friescraft.spatial.game.DIFFICULTY_LEVELS
import com.friescraft.spatial.game.FriesSceneController
import com.friescraft.spatial.game.GameMode
import com.friescraft.spatial.game.GameStrings
import com.friescraft.spatial.game.GameUiState
import com.friescraft.spatial.game.Lang
import com.friescraft.spatial.game.PresetId
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialRotateGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import com.pico.spatial.ui.platform.Material
import kotlinx.coroutines.delay

// PICO OS 6 SpatialUI glass palette: frosted dark/regular glass + crisp white text + soft pill controls
private val GlassTextPrimary = Color(0xF5FFFFFF)
private val GlassTextSecondary = Color(0xB3FFFFFF)
private val GlassSurface = Color(0x24FFFFFF)
private val GlassSurfaceActive = Color(0x47FFFFFF)
private val GlassBorder = Color(0x33FFFFFF)
private val AccentGold = Color(0xFFFFC72C)
private val AccentRed = Color(0xFFDA291C)
private val GoodGreen = Color(0xFF6FBF73)

private const val ATTACHMENT_PANEL = 101
private const val ATTACHMENT_HUD = 102

@Composable
fun FriesCraftScreen() {
    val context = LocalContext.current
    val converter = LocalPhysicalLengthConverter.current
    val density = LocalDensity.current
    val controller = remember { FriesSceneController(context) }
    val state by controller.uiState.collectAsState()

    var visibleToast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.toastId) {
        if (state.toastMessage != null) {
            visibleToast = state.toastMessage
            delay(3200L)
            visibleToast = null
        }
    }

    DisposableEffect(Unit) {
        onDispose { controller.dispose() }
    }

    SpatialView(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectSpatialTapGesture(context, TargetEntity.any()) { tap ->
                    val pos = Vector3(tap.position.x, tap.position.y, tap.position.z)
                    controller.onEntityTapped(tap.targetEntity, pos)
                }
            }
            .pointerInput(Unit) {
                detectSpatialDragGesture(
                    context = context,
                    targetedToEntity = TargetEntity.any(),
                    onDragEnd = { controller.releaseDraggedBlock() },
                    onDragCancel = { controller.releaseDraggedBlock() }
                ) { drag ->
                    val dx = with(density) {
                        converter.dpToLength(drag.dragAmount.x.toDp(), LengthUnit.Meters)
                    }
                    val dy = with(density) {
                        converter.dpToLength(drag.dragAmount.y.toDp(), LengthUnit.Meters)
                    }
                    val dz = with(density) {
                        converter.dpToLength(drag.dragAmount.z.toDp(), LengthUnit.Meters)
                    }
                    val rawPos = drag.inputDevicePose.rawPosition
                    val handPosPx = Vector3(rawPos.x, rawPos.y, rawPos.z)
                    val handRot = drag.inputDevicePose.rawRotation.toQuaternion()
                    val isDirect = drag.interactionKind.name.equals("Direct", ignoreCase = true)
                    controller.onSpatialDrag(
                        target = drag.targetEntity,
                        deltaMetersFallback = Vector3(dx, -dy, dz),
                        handGlobalPosPx = handPosPx,
                        handGlobalRot = handRot,
                        isDirectTouch = isDirect
                    )
                }
            }
            .pointerInput(Unit) {
                detectSpatialRotateGesture(
                    context = context,
                    targetedToEntity = TargetEntity.any(),
                    onRotateStart = { controller.onTwoHandRotateStart() },
                    onRotateEnd = { controller.onTwoHandRotateEnd() }
                ) { rotateValue ->
                    controller.onTwoHandRotate(rotateValue.rotation.toQuaternion())
                }
            },
        initial = { content, attachments ->
            controller.attachTo(content)

            // Compact PICO OS 6 glass panel neatly tucked in the user's comfortable left FOV (ZERO clipping!)
            attachments.entity(ATTACHMENT_PANEL)?.let { panelEntity ->
                panelEntity.components[TransformComponent::class.java]?.apply {
                    position = Vector3(-0.31f, 0.14f, 0.08f)
                    eulerAngles = EulerAngles(0f, 0.24f, 0f)
                }
                content.addEntity(panelEntity)
            }

            // Floating HUD + toast directly above the tray
            attachments.entity(ATTACHMENT_HUD)?.let { hudEntity ->
                hudEntity.components[TransformComponent::class.java]?.position =
                    Vector3(0.06f, 0.30f, 0.02f)
                content.addEntity(hudEntity)
            }
        },
        attachments = {
            AttachmentPanel(id = ATTACHMENT_PANEL) {
                SpatialGlassPanel(
                    state = state,
                    onSetLang = controller::setLanguage,
                    onSelectMode = controller::enterMode,
                    onSelectPreset = controller::loadPreset,
                    onUndo = controller::undoLast,
                    onClear = controller::clearAll,
                    onSelectBlueprint = controller::setBlueprintPreset,
                    onToggleBlueprint = controller::toggleBlueprint,
                    onSelectDifficulty = controller::setDifficulty,
                    onStartTower = controller::startTower,
                    onRotateTray = controller::rotateTray,
                    onResetView = controller::resetView,
                    onToggleMute = controller::toggleMute,
                    onRotateSelected = controller::rotateSelected,
                    onResizeSelected = controller::resizeSelectedFry,
                    onDeleteSelected = controller::deleteSelected
                )
            }

            AttachmentPanel(id = ATTACHMENT_HUD) {
                FloatingGlassHud(state = state, toastMessage = visibleToast)
            }
        }
    )
}

@Composable
private fun FloatingGlassHud(state: GameUiState, toastMessage: String?) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(300.dp)
    ) {
        if (state.mode == GameMode.TOWER && state.towerRunning) {
            val level = DIFFICULTY_LEVELS[state.levelIndex]
            val best = state.bestRecords[state.levelIndex]
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .backgroundMaterial(enable = true, style = Material.Regular)
                    .border(1.dp, GlassBorder, RoundedCornerShape(22.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${GameStrings.levelName(state.lang, state.levelIndex)} · ${"%.2f".format(level.goal)} m",
                        color = AccentGold,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${"%.1f".format(state.stableTime)} / 5.0 s",
                        color = GlassTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${if (state.lang == Lang.ZH) "高度" else "Height"} ${"%.2f".format(state.towerHeight)}m",
                        color = GlassTextSecondary,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "${if (state.lang == Lang.ZH) "薯条" else "Fries"} ${state.fryCount}/${level.budget}",
                        color = GlassTextSecondary,
                        fontSize = 11.sp
                    )
                    if (best != null) {
                        Text(
                            text = "🏆 ${best.fries}",
                            color = AccentGold,
                            fontSize = 11.sp
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(GlassSurface)
                ) {
                    val frac = (state.stabilityPct / 100f).coerceIn(0f, 1f)
                    val barColor = when {
                        state.stabilityPct > 85 -> GoodGreen
                        state.stabilityPct > 55 -> AccentGold
                        else -> AccentRed
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(frac)
                            .clip(RoundedCornerShape(3.dp))
                            .background(barColor)
                    )
                }
                if (state.windActive) {
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = GameStrings.windTag(state.lang),
                        color = Color(0xFFFF8A80),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (toastMessage != null) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .backgroundMaterial(enable = true, style = Material.Thick)
                    .border(1.dp, GlassBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = toastMessage,
                    color = GlassTextPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun SpatialGlassPanel(
    state: GameUiState,
    onSetLang: (Lang) -> Unit,
    onSelectMode: (GameMode) -> Unit,
    onSelectPreset: (PresetId) -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onSelectBlueprint: (PresetId) -> Unit,
    onToggleBlueprint: () -> Unit,
    onSelectDifficulty: (Int) -> Unit,
    onStartTower: () -> Unit,
    onRotateTray: (Float) -> Unit,
    onResetView: () -> Unit,
    onToggleMute: () -> Unit,
    onRotateSelected: (Float, Float, Float, Float) -> Unit,
    onResizeSelected: (Float) -> Unit,
    onDeleteSelected: () -> Unit
) {
    val lang = state.lang
    Column(
        modifier = Modifier
            .width(268.dp)
            .height(456.dp)
            .clip(RoundedCornerShape(28.dp))
            .backgroundMaterial(enable = true, style = Material.Regular)
            .border(1.dp, GlassBorder, RoundedCornerShape(28.dp))
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // Minimal PICO OS 6 Spatial header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(AccentRed),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "M",
                        color = AccentGold,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = GameStrings.appTitle(lang),
                    color = GlassTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            GlassPillButton(
                text = if (lang == Lang.ZH) "EN" else "中",
                active = false,
                modifier = Modifier.height(26.dp).width(38.dp),
                onClick = { onSetLang(if (lang == Lang.ZH) Lang.EN else Lang.ZH) }
            )
        }

        Spacer(Modifier.height(12.dp))

        // Segmented capsule tabs (native PICO OS 6 look)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(GlassSurface)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            GameMode.entries.forEach { m ->
                val active = state.mode == m
                val label = when (m) {
                    GameMode.GALLERY -> if (lang == Lang.ZH) "图鉴" else "Gallery"
                    GameMode.SANDBOX -> if (lang == Lang.ZH) "自由搭" else "Sandbox"
                    GameMode.TOWER -> if (lang == Lang.ZH) "挑战" else "Tower"
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (active) GlassSurfaceActive else Color.Transparent)
                        .clickable { onSelectMode(m) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) Color.White else GlassTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        when (state.mode) {
            GameMode.GALLERY -> {
                Text(
                    text = if (lang == Lang.ZH) "12 种预设造型" else "12 Preset Builds",
                    color = GlassTextSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                PresetId.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        pair.forEach { id ->
                            GlassPillButton(
                                text = "${id.icon} ${GameStrings.presetName(lang, id)}",
                                active = id == state.selectedPreset,
                                modifier = Modifier.weight(1f).height(34.dp),
                                onClick = { onSelectPreset(id) }
                            )
                        }
                    }
                }
                if (state.hasSelectedGalleryBlock) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        GlassPillButton("↺", false, Modifier.weight(1f).height(30.dp)) {
                            onRotateSelected(0f, 1f, 0f, 0.22f)
                        }
                        GlassPillButton("↻", false, Modifier.weight(1f).height(30.dp)) {
                            onRotateSelected(0f, 1f, 0f, -0.22f)
                        }
                        if (state.selectedGalleryIsFry) {
                            GlassPillButton("+", false, Modifier.weight(1f).height(30.dp)) {
                                onResizeSelected(0.04f)
                            }
                            GlassPillButton("-", false, Modifier.weight(1f).height(30.dp)) {
                                onResizeSelected(-0.04f)
                            }
                        }
                        GlassPillButton("🗑", false, Modifier.weight(1f).height(30.dp), onClick = onDeleteSelected)
                    }
                }
            }

            GameMode.SANDBOX -> {
                GlassHint(
                    if (lang == Lang.ZH)
                        "👀 看向右侧小盘子中的食物，捏合即可直接抓取并放到餐盘上，松手触发真实重力。"
                    else
                        "👀 Gaze at any mini-dish on the right, pinch to pick up, and release over the tray."
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val idx = PresetId.entries.indexOf(state.blueprintPreset)
                    GlassPillButton(
                        text = "蓝图: ${state.blueprintPreset.icon}",
                        active = state.blueprintVisible,
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        val next = PresetId.entries[(idx + 1) % PresetId.entries.size]
                        onSelectBlueprint(next)
                    }
                    GlassPillButton(
                        text = if (state.blueprintVisible) (if (lang == Lang.ZH) "隐藏" else "Hide")
                        else (if (lang == Lang.ZH) "显示" else "Show"),
                        active = state.blueprintVisible,
                        modifier = Modifier.width(64.dp).height(34.dp),
                        onClick = onToggleBlueprint
                    )
                }
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(GlassSurface)
                        .padding(10.dp)
                ) {
                    StatLine(
                        if (lang == Lang.ZH) "薯条 / 配菜" else "Fries / Other",
                        "${state.fryCount} / ${state.otherCount}"
                    )
                    StatLine(
                        if (lang == Lang.ZH) "当前高度" else "Height",
                        "${"%.2f".format(state.towerHeight)} m"
                    )
                    StatLine(
                        if (lang == Lang.ZH) "稳定度" else "Stability",
                        "${state.stabilityPct}%",
                        if (state.stabilityPct > 85) GoodGreen else AccentGold
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassPillButton(if (lang == Lang.ZH) "↩ 撤销" else "↩ Undo", false, Modifier.weight(1f).height(34.dp), onUndo)
                    GlassPillButton(if (lang == Lang.ZH) "清空" else "Clear", false, Modifier.weight(1f).height(34.dp), onClear)
                }
            }

            GameMode.TOWER -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    DIFFICULTY_LEVELS.forEach { lvl ->
                        GlassPillButton(
                            text = GameStrings.levelName(lang, lvl.index),
                            active = state.levelIndex == lvl.index,
                            modifier = Modifier.weight(1f).height(34.dp)
                        ) { onSelectDifficulty(lvl.index) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .clip(RoundedCornerShape(50))
                        .background(AccentRed)
                        .clickable { onStartTower() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (state.towerRunning) {
                            if (lang == Lang.ZH) "重新挑战" else "Restart"
                        } else {
                            if (lang == Lang.ZH) "开始挑战" else "Start Challenge"
                        },
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(10.dp))
                GlassHint(
                    if (lang == Lang.ZH)
                        "👀 直接从右侧小盘子抓取薯条搭塔！达标并稳住 5 秒即可通关。"
                    else
                        "👀 Grab fries straight from the mini-dishes. Reach target height & hold 5s!"
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassPillButton(if (lang == Lang.ZH) "↩ 撤销" else "↩ Undo", false, Modifier.weight(1f).height(32.dp), onUndo)
                    GlassPillButton(if (lang == Lang.ZH) "清空" else "Clear", false, Modifier.weight(1f).height(32.dp), onClear)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Compact spatial tray & sound footer bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            GlassPillButton("⟲", false, Modifier.weight(1f).height(30.dp)) { onRotateTray(-30f) }
            GlassPillButton("⟳", false, Modifier.weight(1f).height(30.dp)) { onRotateTray(30f) }
            GlassPillButton(if (lang == Lang.ZH) "复位" else "Reset", false, Modifier.weight(1f).height(30.dp), onResetView)
            GlassPillButton(if (state.muted) "🔇" else "🔊", false, Modifier.weight(1f).height(30.dp), onToggleMute)
        }
    }
}

@Composable
private fun GlassPillButton(
    text: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) GlassSurfaceActive else GlassSurface)
            .border(
                width = 1.dp,
                color = if (active) Color(0x80FFFFFF) else GlassBorder,
                shape = RoundedCornerShape(50)
            )
            .clickable { onClick() }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (active) Color.White else GlassTextPrimary,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun StatLine(label: String, value: String, color: Color = GlassTextPrimary) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = GlassTextSecondary, fontSize = 11.sp)
        Text(value, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun GlassHint(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0x1FFFC72C))
            .border(1.dp, Color(0x33FFC72C), RoundedCornerShape(16.dp))
            .padding(10.dp)
    ) {
        Text(
            text = text,
            color = GlassTextPrimary,
            fontSize = 10.5.sp,
            lineHeight = 15.sp
        )
    }
}
