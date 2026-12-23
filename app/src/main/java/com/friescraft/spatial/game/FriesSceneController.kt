package com.friescraft.spatial.game

import android.content.Context
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.PhysicsVelocityComponent
import com.pico.spatial.core.ecs.PhysicsWorldComponent
import com.pico.spatial.core.ecs.RigidBodyComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.ViewCoordinateSpace
import com.pico.spatial.core.ecs.event.SceneEvents
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.ecs.simulation.CollisionDetectionMode
import com.pico.spatial.core.ecs.simulation.CollisionFilter
import com.pico.spatial.core.ecs.simulation.CollisionInfoDetailLevel
import com.pico.spatial.core.ecs.simulation.CollisionResponseMode
import com.pico.spatial.core.ecs.simulation.MassProperties
import com.pico.spatial.core.ecs.simulation.RigidBodyMode
import com.pico.spatial.core.lifecycle.Cancellable
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Native PICO Spatial SDK ECS controller for FriesCraft.
 *
 * Features:
 * - 5 real textured 3D GLB models (table, tray, smooth beveled fry, nugget, patty)
 * - 5 floating 3D ingredient mini-dishes beside the tray so users can use
 *   eye-gaze + hand-pinch (or controller ray) to grab food directly into 3D space
 *   and release to drop onto the tray with real gravity physics.
 */
class FriesSceneController(context: Context) {

    companion object {
        const val SCALE = 0.24f
        private const val GRAVITY_VIRTUAL = -18f
        private const val TRAY_RADIUS = 1.05f
        private const val PAPER_RADIUS = 0.92f
        private const val FRY_THICK = 0.085f

        private const val FRY_GLB_W = 0.2255f
        private const val FRY_GLB_D = 0.1789f
        private const val NUGGET_TARGET_W = 0.54f
        private const val NUGGET_TARGET_H = 0.52f
        private const val NUGGET_TARGET_D = 0.44f
        private const val PATTY_TARGET_W = 0.68f
        private const val PATTY_TARGET_H = 0.80f
        private const val PATTY_TARGET_D = 0.68f
    }

    private val scoreStore = ScoreStore(context)
    val sound = SoundSynth()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _uiState = MutableStateFlow(
        GameUiState(
            lang = scoreStore.loadLang(),
            bestRecords = scoreStore.loadBestRecords()
        )
    )
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    val sceneRoot = Entity().apply { setName("fries_scene_root") }
    private val trayRoot = Entity().apply { setName("tray_root") }
    private val dishesRoot = Entity().apply { setName("ingredient_dishes_root") }
    private val physicsRoot = Entity().apply { setName("physics_world_root") }
    private val blocksRoot = Entity().apply { setName("blocks_root") }
    private val blueprintRoot = Entity().apply { setName("blueprint_root") }
    private val confettiRoot = Entity().apply { setName("confetti_root") }

    private var viewContent: SpatialViewContent? = null
    private var tableVisualEntity: Entity? = null
    private var trayVisualEntity: Entity? = null
    private var trayPaperEntity: Entity? = null
    private var comDotEntity: ModelEntity? = null
    private var comRingEntity: ModelEntity? = null
    private var goalRingEntity: ModelEntity? = null

    private var comDotMaterial: UnlitMaterial? = null
    private var comRingMaterial: UnlitMaterial? = null
    private var goalRingMaterial: UnlitMaterial? = null
    private var blueprintMaterial: PhysicallyBasedMaterial? = null

    private var updateSubscription: Cancellable? = null

    // Loaded GLB templates
    private var fryGlbTemplate: Entity? = null
    private var nuggetGlbTemplate: Entity? = null
    private var pattyGlbTemplate: Entity? = null
    private var modelsLoaded = false

    private data class BlockEntry(
        val rootEntity: Entity,
        var visualEntity: Entity,
        val kind: BlockKind,
        var length: Float,
        val isDynamic: Boolean,
        val mass: Float
    )

    private data class DishSlot(
        val kind: BlockKind,
        val dishEntity: Entity,
        val grabRoot: Entity,
        var itemVisual: Entity,
        val localPos: Vector3
    )

    private data class ConfettiPiece(
        val entity: ModelEntity,
        var x: Float,
        var y: Float,
        var z: Float,
        var vx: Float,
        var vy: Float,
        var vz: Float,
        var spin: Float,
        var life: Float
    )

    private val blocks = mutableListOf<BlockEntry>()
    private val dishes = mutableListOf<DishSlot>()
    private val blueprintEntities = mutableListOf<Entity>()
    private val confettiPieces = mutableListOf<ConfettiPiece>()
    private var selectedBlock: BlockEntry? = null
    private var draggedBlock: BlockEntry? = null
    private var draggingSceneRoot = false
    private var activeDishSource: DishSlot? = null

    // Exact 3D grab anchor state (in ViewCoordinateSpace.Global converted to localSpatialCoordinateSpace meters)
    private var lastHandPosMeters: Vector3? = null
    private var grabOffsetLocal: Vector3 = Vector3.ZERO
    private var sceneGrabOffset: Vector3 = Vector3.ZERO

    private var trayYaw = 0f
    private var dishSpinAngle = 0f

    private var currentFriction = 0.55f
    private var stableTime = 0f
    private var windTimer = 3f
    private var windActiveTimer = 0f
    private var statAccumulator = 0f
    private var milestones = mutableListOf(0.3f, 0.6f, 0.9f, 1.2f)
    private var initialized = false

    private val unitFryMesh by lazy {
        MeshResource.createBox(
            size = Vector3(FRY_THICK * SCALE, 1f * SCALE, FRY_THICK * SCALE),
            cornerRadius = 0.008f * SCALE
        )
    }
    private val nuggetMesh by lazy {
        MeshResource.createSphere(radius = 0.22f * SCALE)
    }
    private val pattyMesh by lazy {
        MeshResource.createCylinder(height = 0.15f * SCALE, radius = 0.34f * SCALE)
    }

    fun attachTo(content: SpatialViewContent) {
        if (initialized) return
        initialized = true
        viewContent = content

        physicsRoot.components.set(
            PhysicsWorldComponent().apply {
                gravity = Vector3(0f, GRAVITY_VIRTUAL * SCALE, 0f)
            }
        )

        // Centered slightly right so left OS6 glass panel AND right mini-dishes ALL fit inside FOV
        sceneRoot.components[TransformComponent::class.java]?.position = Vector3(0.06f, -0.14f, 0.0f)
        sceneRoot.addChild(trayRoot)
        sceneRoot.addChild(dishesRoot)
        trayRoot.addChild(physicsRoot)
        physicsRoot.addChild(blocksRoot)
        trayRoot.addChild(blueprintRoot)
        trayRoot.addChild(confettiRoot)

        buildTrayEnvironment()
        buildIngredientDishes()
        buildIndicators()
        content.addEntity(sceneRoot)

        enterMode(GameMode.GALLERY)
        loadFoodModelsAsync()

        updateSubscription = content.subscribe(SceneEvents.Update::class.java) { event ->
            val dt = event.deltaTime.coerceIn(0f, 0.05f)
            onFrameUpdate(dt)
        }
    }

    private fun loadFoodModelsAsync() {
        scope.launch {
            val (fry, nugget, patty) = withContext(Dispatchers.IO) {
                Triple(
                    runCatching { Entity.load("asset://models/fry.glb") }.getOrNull(),
                    runCatching { Entity.load("asset://models/nugget.glb") }.getOrNull(),
                    runCatching { Entity.load("asset://models/patty.glb") }.getOrNull()
                )
            }
            val (tableGlb, trayGlb) = withContext(Dispatchers.IO) {
                Pair(
                    runCatching { Entity.load("asset://models/table.glb") }.getOrNull(),
                    runCatching { Entity.load("asset://models/tray.glb") }.getOrNull()
                )
            }

            tableGlb?.let { glb ->
                glb.setName("table_glb")
                glb.components[TransformComponent::class.java]?.apply {
                    position = Vector3(0f, -0.095f * SCALE, 0f)
                    setScaleVector(Vector3(2.76f * SCALE, 1.9f * SCALE, 2.76f * SCALE))
                }
                glb.components.set(InteractableComponent())
                glb.components.set(
                    CollisionComponent(
                        collisionShape = listOf(
                            ShapeResource.createBox(Vector3(1.0f, 0.08f, 1.0f))
                        ),
                        physicsMaterial = PhysicsMaterialResource(),
                        collisionResponseMode = CollisionResponseMode.TRIGGER_LITE
                    )
                )
                tableVisualEntity?.removeFromParent()
                trayRoot.addChild(glb)
                tableVisualEntity = glb
            }

            trayGlb?.let { glb ->
                glb.setName("tray_glb")
                glb.components[TransformComponent::class.java]?.apply {
                    position = Vector3(0f, 0.005f * SCALE, 0f)
                    setScaleVector(Vector3(2.24f * SCALE, 0.55f * SCALE, 2.24f * SCALE))
                }
                glb.components.set(InteractableComponent())
                glb.components.set(
                    CollisionComponent(
                        collisionShape = listOf(
                            ShapeResource.createBox(Vector3(1.0f, 0.22f, 1.0f))
                        ),
                        physicsMaterial = PhysicsMaterialResource(),
                        collisionResponseMode = CollisionResponseMode.TRIGGER_LITE
                    )
                )
                trayVisualEntity?.removeFromParent()
                trayRoot.addChild(glb)
                trayVisualEntity = glb
            }

            fryGlbTemplate = fry
            nuggetGlbTemplate = nugget
            pattyGlbTemplate = patty
            modelsLoaded = fry != null || nugget != null || patty != null

            if (modelsLoaded) {
                // Upgrade mini-dish display items with real textured GLB models!
                dishes.forEach { slot ->
                    val newVis = createVisualEntity(
                        kind = slot.kind,
                        length = slot.kind.fryLength,
                        extraScale = Vector3(0.85f, 0.85f, 0.85f)
                    )
                    if (newVis != null) {
                        slot.itemVisual.removeFromParent()
                        slot.grabRoot.addChild(newVis)
                        slot.itemVisual = newVis
                    }
                }

                // Upgrade existing scene blocks
                blocks.toList().forEach { entry ->
                    val newVisual = createVisualEntity(
                        kind = entry.kind,
                        length = entry.length,
                        extraScale = Vector3(1f, 1f, 1f)
                    )
                    if (newVisual != null) {
                        entry.visualEntity.removeFromParent()
                        entry.rootEntity.addChild(newVisual)
                        entry.visualEntity = newVisual
                    }
                }
                if (_uiState.value.mode == GameMode.GALLERY) {
                    loadPreset(_uiState.value.selectedPreset, showToast = false)
                }
            }
        }
    }

    fun dispose() {
        updateSubscription?.cancel()
        updateSubscription = null
        scope.cancel()
    }

    private fun buildTrayEnvironment() {
        val tableMesh = MeshResource.createCylinder(height = 0.06f * SCALE, radius = 1.38f * SCALE)
        val tableMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4.fromLinearHex("0xC4372AFF"))
            setRoughness(0.85f)
        }
        val table = ModelEntity(tableMesh, tableMat).apply {
            setName("table_fallback")
            components[TransformComponent::class.java]?.position = Vector3(0f, -0.08f * SCALE, 0f)
            components.set(InteractableComponent())
            components.set(
                CollisionComponent(
                    collisionShape = listOf(
                        ShapeResource.createBox(Vector3(2.76f * SCALE, 0.14f * SCALE, 2.76f * SCALE))
                    ),
                    physicsMaterial = PhysicsMaterialResource(),
                    collisionResponseMode = CollisionResponseMode.TRIGGER_LITE
                )
            )
        }
        tableVisualEntity = table
        trayRoot.addChild(table)

        val trayMesh = MeshResource.createCylinder(height = 0.045f * SCALE, radius = TRAY_RADIUS * SCALE)
        val trayMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4.fromLinearHex("0xF5F0E6FF"))
            setRoughness(0.55f)
            setMetallic(0.05f)
        }
        val trayVisual = ModelEntity(trayMesh, trayMat).apply {
            setName("tray_fallback")
            components[TransformComponent::class.java]?.position = Vector3(0f, -0.0225f * SCALE, 0f)
        }
        trayVisualEntity = trayVisual
        trayRoot.addChild(trayVisual)

        val trayCollider = Entity().apply {
            setName("tray_collider")
            components[TransformComponent::class.java]?.position = Vector3(0f, -0.025f * SCALE, 0f)
            components.set(
                CollisionComponent(
                    collisionShape = listOf(
                        ShapeResource.createBox(
                            Vector3(TRAY_RADIUS * 2f * SCALE, 0.05f * SCALE, TRAY_RADIUS * 2f * SCALE)
                        )
                    ),
                    physicsMaterial = PhysicsMaterialResource(
                        staticFriction = currentFriction,
                        dynamicFriction = currentFriction * 0.9f,
                        restitution = 0.02f
                    ),
                    collisionResponseMode = CollisionResponseMode.COLLIDER_FULL,
                    collisionFilter = CollisionFilter.COLLISION_FILTER_DEFAULT,
                    collisionInfoDetailLevel = CollisionInfoDetailLevel.BRIEF
                )
            )
        }
        physicsRoot.addChild(trayCollider)

        val paperMesh = MeshResource.createCylinder(height = 0.004f * SCALE, radius = PAPER_RADIUS * SCALE)
        val paperMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4.fromLinearHex("0xFFFDF4FF"))
            setRoughness(0.95f)
        }
        val paper = ModelEntity(paperMesh, paperMat).apply {
            setName("tray_paper")
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.002f * SCALE, 0f)
            components.set(InteractableComponent())
            components.set(
                CollisionComponent(
                    collisionShape = listOf(
                        ShapeResource.createBox(
                            Vector3(PAPER_RADIUS * 2f * SCALE, 0.01f * SCALE, PAPER_RADIUS * 2f * SCALE)
                        )
                    ),
                    physicsMaterial = PhysicsMaterialResource(
                        staticFriction = currentFriction,
                        dynamicFriction = currentFriction * 0.9f,
                        restitution = 0.02f
                    ),
                    collisionResponseMode = CollisionResponseMode.COLLIDER_FULL,
                    collisionFilter = CollisionFilter.COLLISION_FILTER_DEFAULT,
                    collisionInfoDetailLevel = CollisionInfoDetailLevel.BRIEF
                )
            )
        }
        trayPaperEntity = paper
        physicsRoot.addChild(paper)

        val wallCount = 12
        for (i in 0 until wallCount) {
            val angle = i.toFloat() / wallCount * (PI.toFloat() * 2f)
            val wallEntity = Entity().apply {
                setName("rim_wall_$i")
                components[TransformComponent::class.java]?.apply {
                    position = Vector3(
                        cos(angle) * TRAY_RADIUS * SCALE,
                        0.28f * SCALE,
                        sin(angle) * TRAY_RADIUS * SCALE
                    )
                    quaternion = quatFromAxisAngle(0f, 1f, 0f, -angle)
                }
                components.set(
                    CollisionComponent(
                        collisionShape = listOf(
                            ShapeResource.createBox(
                                Vector3(0.04f * SCALE, 0.56f * SCALE, 0.58f * SCALE)
                            )
                        ),
                        physicsMaterial = PhysicsMaterialResource(
                            staticFriction = currentFriction,
                            dynamicFriction = currentFriction * 0.8f,
                            restitution = 0.05f
                        ),
                        collisionResponseMode = CollisionResponseMode.COLLIDER_FULL,
                        collisionFilter = CollisionFilter.COLLISION_FILTER_DEFAULT,
                        collisionInfoDetailLevel = CollisionInfoDetailLevel.BRIEF
                    )
                )
            }
            physicsRoot.addChild(wallEntity)
        }
    }

    /**
     * Builds 5 floating ceramic/acrylic mini-dishes arranged ergonomically along
     * the right/front-right side of the main tray so users can use eye-gaze + hand-pinch
     * (or controller ray) to grab any food item directly into 3D space!
     */
    private fun buildIngredientDishes() {
        dishes.forEach { it.dishEntity.removeFromParent() }
        dishes.clear()

        val plateMesh = MeshResource.createCylinder(height = 0.009f, radius = 0.052f)
        val plateMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(0.97f, 0.96f, 0.93f, 1f))
            setRoughness(0.30f)
            setMetallic(0.05f)
        }
        val rimMesh = MeshResource.createTorus(outerRingRadius = 0.052f, innerRingRadius = 0.003f)
        val rimMat = PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4.fromLinearHex("0xDA291CFF"))
            setRoughness(0.45f)
        }

        // Wide fanned-out arc on the right so ALL 5 food items are clearly visible side-by-side!
        val dishConfigs = listOf(
            BlockKind.FRY_S to Vector3(0.34f, 0.04f, -0.06f),
            BlockKind.FRY_M to Vector3(0.43f, 0.04f, 0.06f),
            BlockKind.FRY_L to Vector3(0.48f, 0.04f, 0.19f),
            BlockKind.NUGGET to Vector3(0.36f, 0.02f, 0.25f),
            BlockKind.PATTY to Vector3(0.22f, 0.02f, 0.32f)
        )

        dishConfigs.forEach { (kind, pos) ->
            val dishRoot = Entity().apply {
                setName("dish_${kind.name.lowercase()}")
                components[TransformComponent::class.java]?.position = pos
            }

            // Little white saucer with crisp red rim
            val plate = ModelEntity(plateMesh, plateMat).apply {
                components[TransformComponent::class.java]?.position = Vector3(0f, -0.006f, 0f)
            }
            val rim = ModelEntity(rimMesh, rimMat).apply {
                components[TransformComponent::class.java]?.apply {
                    position = Vector3(0f, 0.002f, 0f)
                    setScaleVector(Vector3(1f, 0.28f, 1f))
                }
            }
            dishRoot.addChild(plate)
            dishRoot.addChild(rim)

            // Generous grab hitbox so eye-gaze + pinch locks onto the food effortlessly!
            val grabRoot = Entity().apply {
                setName("grab_dish_${kind.name.lowercase()}")
                val liftY = when {
                    kind.isFry -> kind.fryLength * SCALE * 0.55f + 0.015f
                    kind == BlockKind.NUGGET -> 0.042f
                    else -> 0.028f
                }
                components[TransformComponent::class.java]?.position = Vector3(0f, liftY, 0f)
                components.set(InteractableComponent())
                components.set(HoverEffectComponent())
                components.set(
                    CollisionComponent(
                        collisionShape = listOf(ShapeResource.createSphere(0.068f)),
                        physicsMaterial = PhysicsMaterialResource(),
                        collisionResponseMode = CollisionResponseMode.TRIGGER_LITE
                    )
                )
            }

            val itemVisual = createVisualEntity(
                kind = kind,
                length = kind.fryLength,
                extraScale = Vector3(0.85f, 0.85f, 0.85f)
            ) ?: createFallbackVisualEntity(kind, kind.fryLength, Vector3(0.85f, 0.85f, 0.85f))
            grabRoot.addChild(itemVisual)
            dishRoot.addChild(grabRoot)

            dishesRoot.addChild(dishRoot)
            dishes.add(
                DishSlot(
                    kind = kind,
                    dishEntity = dishRoot,
                    grabRoot = grabRoot,
                    itemVisual = itemVisual,
                    localPos = pos
                )
            )
        }
    }

    private fun buildIndicators() {
        comDotMaterial = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4.fromLinearHex("0x6FBF73FF"))
        }
        comDotEntity = ModelEntity(MeshResource.createSphere(0.028f * SCALE), comDotMaterial!!).apply {
            setName("com_dot")
            enabled = false
        }
        trayRoot.addChild(comDotEntity!!)

        comRingMaterial = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.435f, 0.749f, 0.451f, 0.65f))
        }
        comRingEntity = ModelEntity(
            MeshResource.createTorus(outerRingRadius = 0.072f * SCALE, innerRingRadius = 0.009f * SCALE),
            comRingMaterial!!
        ).apply {
            setName("com_ring")
            enabled = false
        }
        trayRoot.addChild(comRingEntity!!)

        goalRingMaterial = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.855f, 0.161f, 0.110f, 0.58f))
        }
        goalRingEntity = ModelEntity(
            MeshResource.createTorus(outerRingRadius = 0.62f * SCALE, innerRingRadius = 0.012f * SCALE),
            goalRingMaterial!!
        ).apply {
            setName("goal_ring")
            enabled = false
        }
        trayRoot.addChild(goalRingEntity!!)

        blueprintMaterial = PhysicallyBasedMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.29f, 0.56f, 0.85f, 0.28f))
            setRoughness(0.5f)
        }
    }

    // ==================== Visual Entity Creation ====================

    private fun createVisualEntity(
        kind: BlockKind,
        length: Float,
        extraScale: Vector3
    ): Entity? {
        val template = when (kind) {
            BlockKind.NUGGET -> nuggetGlbTemplate
            BlockKind.PATTY -> pattyGlbTemplate
            else -> fryGlbTemplate
        }

        if (template != null) {
            val clone = template.clone() ?: return null
            val scaleVec = when (kind) {
                BlockKind.NUGGET -> Vector3(
                    NUGGET_TARGET_W * SCALE * extraScale.x,
                    NUGGET_TARGET_H * SCALE * extraScale.y,
                    NUGGET_TARGET_D * SCALE * extraScale.z
                )
                BlockKind.PATTY -> Vector3(
                    PATTY_TARGET_W * SCALE * extraScale.x,
                    PATTY_TARGET_H * SCALE * extraScale.y,
                    PATTY_TARGET_D * SCALE * extraScale.z
                )
                else -> Vector3(
                    (FRY_THICK * SCALE / FRY_GLB_W) * 1.15f * extraScale.x,
                    length * SCALE * extraScale.y,
                    (FRY_THICK * SCALE / FRY_GLB_D) * 1.15f * extraScale.z
                )
            }
            clone.components[TransformComponent::class.java]?.setScaleVector(scaleVec)
            return clone
        }
        return null
    }

    private fun createFallbackVisualEntity(
        kind: BlockKind,
        length: Float,
        extraScale: Vector3,
        overrideMaterial: PhysicallyBasedMaterial? = null
    ): ModelEntity {
        val (mesh, scaleVec) = when (kind) {
            BlockKind.NUGGET -> nuggetMesh to Vector3(
                1.15f * extraScale.x,
                0.72f * extraScale.y,
                0.95f * extraScale.z
            )
            BlockKind.PATTY -> pattyMesh to extraScale
            else -> unitFryMesh to Vector3(extraScale.x, length * extraScale.y, extraScale.z)
        }
        val mat = overrideMaterial ?: PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            val hex = when (kind) {
                BlockKind.NUGGET -> "0xC98F4EFF"
                BlockKind.PATTY -> "0xE8A33DFF"
                else -> FRY_COLOR_HEX.random()
            }
            setBaseColor(Color4.fromLinearHex(hex))
            setRoughness(if (kind == BlockKind.NUGGET) 0.90f else 0.65f)
        }
        return ModelEntity(mesh, mat).apply {
            components[TransformComponent::class.java]?.setScaleVector(scaleVec)
        }
    }

    // ==================== Public UI Actions ====================

    fun setLanguage(lang: Lang) {
        scoreStore.saveLang(lang)
        _uiState.update { it.copy(lang = lang) }
    }

    fun toggleMute() {
        val next = !sound.muted
        sound.muted = next
        _uiState.update { it.copy(muted = next) }
        if (!next) sound.playSelect()
    }

    fun enterMode(mode: GameMode) {
        clearAllBlocks()
        clearBlueprint()
        clearConfetti()
        selectedBlock = null
        draggedBlock = null
        activeDishSource = null
        stableTime = 0f
        windTimer = 3f
        windActiveTimer = 0f
        milestones = mutableListOf(0.3f, 0.6f, 0.9f, 1.2f)
        currentFriction = 0.55f

        _uiState.update {
            it.copy(
                mode = mode,
                towerRunning = false,
                windActive = false,
                blueprintVisible = false,
                stableTime = 0f,
                hasSelectedGalleryBlock = false
            )
        }

        updateDishVisibility(mode)
        updateGoalRing()

        if (mode == GameMode.GALLERY) {
            loadPreset(_uiState.value.selectedPreset, showToast = false)
        } else if (mode == GameMode.SANDBOX) {
            val lang = _uiState.value.lang
            showToast(
                if (lang == Lang.ZH) "👀 看向右侧小盘子，捏合直接抓起食材放到餐盘上！"
                else "👀 Gaze at any mini-dish on the right, pinch & drag to place!"
            )
        } else if (mode == GameMode.TOWER) {
            val lang = _uiState.value.lang
            showToast(
                if (lang == Lang.ZH) "选好难度点「开始挑战」，直接从小盘子抓薯条搭塔！"
                else "Start Challenge, then grab fries directly from the mini-dishes!"
            )
        }
        refreshStats()
    }

    private fun updateDishVisibility(mode: GameMode) {
        dishes.forEach { slot ->
            slot.dishEntity.enabled = when (mode) {
                GameMode.GALLERY -> true // Always visible so users can inspect or drag straight in!
                GameMode.SANDBOX -> true
                GameMode.TOWER -> slot.kind.isFry // Challenge uses fries only!
            }
        }
    }

    fun loadPreset(id: PresetId, showToast: Boolean = true) {
        clearAllBlocks()
        selectedBlock = null
        draggedBlock = null
        val pieces = Presets.build(id)
        for (p in pieces) {
            spawnStaticPiece(p, isBlueprint = false)
        }
        _uiState.update { it.copy(selectedPreset = id, hasSelectedGalleryBlock = false) }
        if (showToast) {
            sound.playSelect()
            val lang = _uiState.value.lang
            val name = GameStrings.presetName(lang, id)
            showToast(if (lang == Lang.ZH) "$name 已上桌" else "$name is served.")
        }
        refreshStats()
    }

    fun setBlueprintPreset(id: PresetId) {
        _uiState.update { it.copy(blueprintPreset = id) }
        if (_uiState.value.blueprintVisible) {
            showBlueprint(id)
        }
    }

    fun toggleBlueprint() {
        if (_uiState.value.blueprintVisible) {
            clearBlueprint()
            _uiState.update { it.copy(blueprintVisible = false) }
        } else {
            showBlueprint(_uiState.value.blueprintPreset)
            _uiState.update { it.copy(blueprintVisible = true) }
            val lang = _uiState.value.lang
            showToast(
                if (lang == Lang.ZH) "蓝图已就位：从小盘子抓食材照着蓝影拼"
                else "Blueprint ready: grab from dishes to match the overlay."
            )
        }
    }

    private fun showBlueprint(id: PresetId) {
        clearBlueprint()
        val pieces = Presets.build(id)
        for (p in pieces) {
            spawnStaticPiece(p, isBlueprint = true)
        }
    }

    private fun clearBlueprint() {
        blueprintEntities.forEach { it.removeFromParent() }
        blueprintEntities.clear()
    }

    fun setDifficulty(levelIndex: Int) {
        val clamped = levelIndex.coerceIn(0, DIFFICULTY_LEVELS.lastIndex)
        _uiState.update { it.copy(levelIndex = clamped) }
        updateGoalRing()
        if (_uiState.value.towerRunning) {
            startTower()
        }
    }

    fun startTower() {
        val state = _uiState.value
        val level = DIFFICULTY_LEVELS[state.levelIndex]
        clearAllBlocks()
        clearConfetti()
        draggedBlock = null
        activeDishSource = null
        stableTime = 0f
        windTimer = 3f
        windActiveTimer = 0f
        currentFriction = level.friction
        _uiState.update {
            it.copy(
                mode = GameMode.TOWER,
                towerRunning = true,
                windActive = false,
                stableTime = 0f
            )
        }
        updateDishVisibility(GameMode.TOWER)
        updateGoalRing()
        val lang = state.lang
        showToast(
            if (lang == Lang.ZH)
                "挑战开始：从小盘子抓 ${level.budget} 根薯条，搭到 ${"%.2f".format(level.goal)}m 并稳住 5 秒！"
            else
                "Challenge started: grab ${level.budget} fries, reach ${"%.2f".format(level.goal)}m & hold 5s!"
        )
        refreshStats()
    }

    fun onTwoHandRotateStart() {
        // Prevent single-hand piece drag from fighting two-hand table rotation
        releaseDraggedBlock()
        sound.playSelect()
    }

    fun onTwoHandRotate(deltaQuat: Quat) {
        // Extract horizontal yaw rotation so the table spins smoothly level with gravity
        val deltaYaw = 2f * atan2(deltaQuat.y, deltaQuat.w)
        if (abs(deltaYaw) < 1e-4f || deltaYaw.isNaN()) return
        trayYaw += deltaYaw
        trayRoot.components[TransformComponent::class.java]?.quaternion =
            quatFromAxisAngle(0f, 1f, 0f, trayYaw)
        _uiState.update {
            it.copy(trayYawDeg = ((trayYaw * 180f / PI.toFloat()).toInt() % 360 + 360) % 360)
        }
    }

    fun onTwoHandRotateEnd() {
        // No-op; tray keeps its new orientation
    }

    fun rotateTray(deltaYawDeg: Float) {
        trayYaw += deltaYawDeg * PI.toFloat() / 180f
        trayRoot.components[TransformComponent::class.java]?.quaternion =
            quatFromAxisAngle(0f, 1f, 0f, trayYaw)
        _uiState.update {
            it.copy(trayYawDeg = ((trayYaw * 180f / PI.toFloat()).toInt() % 360 + 360) % 360)
        }
    }

    fun resetView() {
        trayYaw = 0f
        trayRoot.components[TransformComponent::class.java]?.quaternion = Quat.identity()
        _uiState.update { it.copy(trayYawDeg = 0) }
        val lang = _uiState.value.lang
        showToast(if (lang == Lang.ZH) "视角已复位" else "View reset")
    }

    fun undoLast() {
        val last = blocks.removeLastOrNull() ?: return
        last.rootEntity.removeFromParent()
        if (selectedBlock === last) selectedBlock = null
        if (draggedBlock === last) draggedBlock = null
        refreshStats()
    }

    fun clearAll() {
        clearAllBlocks()
        selectedBlock = null
        draggedBlock = null
        refreshStats()
    }

    // ==================== Direct Eye-Gaze + Hand-Pinch 3D Grab ====================

    fun onEntityTapped(target: Entity?, tapPosPx: Vector3?) {
        if (target == null) return
        val state = _uiState.value

        // Quick-tap on any mini-dish spawns a piece right near the dish/tray edge
        val hitDish = dishes.find { it.grabRoot == target || it.itemVisual == target }
        if (hitDish != null) {
            if (state.mode == GameMode.GALLERY) {
                enterMode(GameMode.SANDBOX)
            }
            if (canSpawnKind(hitDish.kind)) {
                val p = hitDish.localPos
                val spawnPos = Vector3(p.x * 0.55f / SCALE, 0.45f, p.z * 0.55f / SCALE)
                spawnPhysicalPiece(hitDish.kind, spawnPos, Quat.identity())
                sound.playPlace()
                refreshStats()
            }
            return
        }

        val hitBlock = blocks.find { it.rootEntity == target || it.visualEntity == target }
        if (state.mode == GameMode.GALLERY) {
            selectGalleryBlock(hitBlock)
            if (hitBlock != null) sound.playSelect()
        }
    }

    fun onSpatialDrag(
        target: Entity?,
        deltaMetersFallback: Vector3,
        handGlobalPosPx: Vector3?,
        handGlobalRot: Quat?,
        isDirectTouch: Boolean
    ) {
        if (target == null) return

        val content = viewContent
        val handMeters: Vector3? = if (content != null && handGlobalPosPx != null) {
            content.convertPosition(
                handGlobalPosPx,
                ViewCoordinateSpace.Global,
                content.localSpatialCoordinateSpace
            )
        } else null

        val handDelta: Vector3 = if (handMeters != null && lastHandPosMeters != null) {
            Vector3(
                handMeters.x - lastHandPosMeters!!.x,
                handMeters.y - lastHandPosMeters!!.y,
                handMeters.z - lastHandPosMeters!!.z
            )
        } else {
            deltaMetersFallback
        }
        if (handMeters != null) {
            lastHandPosMeters = handMeters
        }

        // 0) Dragging the main tray / table moves the entire tabletop freely in 3D space!
        val isTrayOrTable = target == trayPaperEntity ||
            target == tableVisualEntity ||
            target == trayVisualEntity ||
            target.getName().contains("table") ||
            target.getName().contains("tray")
        if (isTrayOrTable && draggedBlock == null && activeDishSource == null) {
            val stc = sceneRoot.components[TransformComponent::class.java] ?: return
            if (!draggingSceneRoot) {
                draggingSceneRoot = true
                sceneGrabOffset = if (handMeters != null) {
                    Vector3(
                        stc.position.x - handMeters.x,
                        stc.position.y - handMeters.y,
                        stc.position.z - handMeters.z
                    )
                } else Vector3.ZERO
                sound.playSelect()
            }
            stc.position = Vector3(
                stc.position.x + handDelta.x,
                stc.position.y + handDelta.y,
                stc.position.z + handDelta.z
            )
            return
        }

        // 1) Grabbing straight out of any mini-dish spawns a LIVE piece right inside your hand!
        val hitDish = dishes.find { it.grabRoot == target || it.itemVisual == target }
        if (hitDish != null && draggedBlock == null && activeDishSource !== hitDish) {
            if (_uiState.value.mode == GameMode.GALLERY) {
                enterMode(GameMode.SANDBOX)
            }
            if (!canSpawnKind(hitDish.kind)) return

            activeDishSource = hitDish
            val dPos = hitDish.localPos
            val c = cos(-trayYaw)
            val s = sin(-trayYaw)
            val tx = dPos.x * c - dPos.z * s
            val tz = dPos.x * s + dPos.z * c
            val spawnVirt = Vector3(tx / SCALE, (dPos.y + 0.04f) / SCALE, tz / SCALE)
            val spawned = spawnPhysicalPiece(hitDish.kind, spawnVirt, Quat.identity())
            spawned.rootEntity.components[RigidBodyComponent::class.java]?.rigidBodyMode =
                RigidBodyMode.KINEMATIC
            spawned.rootEntity.components.set(PhysicsVelocityComponent(Vector3.ZERO, Vector3.ZERO))
            draggedBlock = spawned
            grabOffsetLocal = Vector3.ZERO
            sound.playSelect()

            // For direct hand pinch, snap immediately right onto the pinching fingers (0 cm gap!)
            if (isDirectTouch && handMeters != null) {
                val scenePos = sceneRoot.components[TransformComponent::class.java]?.position ?: Vector3.ZERO
                val relX = handMeters.x - scenePos.x
                val relY = handMeters.y - scenePos.y
                val relZ = handMeters.z - scenePos.z
                spawned.rootEntity.components[TransformComponent::class.java]?.position = Vector3(
                    relX * c - relZ * s,
                    relY,
                    relX * s + relZ * c
                )
            }
        }

        // 2) Already holding a piece? Track the user's hand 1:1 with ZERO drift!
        val held = draggedBlock
        if (held != null) {
            val tc = held.rootEntity.components[TransformComponent::class.java] ?: return
            val c = cos(-trayYaw)
            val s = sin(-trayYaw)
            if (isDirectTouch && handMeters != null) {
                val scenePos = sceneRoot.components[TransformComponent::class.java]?.position ?: Vector3.ZERO
                val relX = handMeters.x - scenePos.x + grabOffsetLocal.x
                val relY = handMeters.y - scenePos.y + grabOffsetLocal.y
                val relZ = handMeters.z - scenePos.z + grabOffsetLocal.z
                tc.position = Vector3(
                    (relX * c - relZ * s).coerceIn(-1.6f * SCALE, 1.8f * SCALE),
                    relY.coerceIn(0.03f * SCALE, 1.8f * SCALE),
                    (relX * s + relZ * c).coerceIn(-1.6f * SCALE, 1.8f * SCALE)
                )
            } else {
                val lx = handDelta.x * c - handDelta.z * s
                val lz = handDelta.x * s + handDelta.z * c
                tc.position = Vector3(
                    (tc.position.x + lx).coerceIn(-1.6f * SCALE, 1.8f * SCALE),
                    (tc.position.y + handDelta.y).coerceIn(0.03f * SCALE, 1.8f * SCALE),
                    (tc.position.z + lz).coerceIn(-1.6f * SCALE, 1.8f * SCALE)
                )
            }
            // Mirror wrist / controller rotation directly while holding so stacking & tilting feels natural!
            if (handGlobalRot != null && content != null) {
                val localRot = content.convertRotation(
                    handGlobalRot,
                    ViewCoordinateSpace.Global,
                    content.localSpatialCoordinateSpace
                )
                tc.quaternion = quatMul(quatFromAxisAngle(0f, 1f, 0f, -trayYaw), localRot)
            }
            return
        }

        // 3) Grabbing any existing piece already on the tray!
        val hitBlock = blocks.find { it.rootEntity == target || it.visualEntity == target }
        if (hitBlock != null) {
            draggedBlock = hitBlock
            if (_uiState.value.mode == GameMode.GALLERY) {
                selectGalleryBlock(hitBlock)
            }
            if (hitBlock.isDynamic) {
                hitBlock.rootEntity.components[RigidBodyComponent::class.java]?.rigidBodyMode =
                    RigidBodyMode.KINEMATIC
                hitBlock.rootEntity.components.set(PhysicsVelocityComponent(Vector3.ZERO, Vector3.ZERO))
            }
            val tc = hitBlock.rootEntity.components[TransformComponent::class.java] ?: return
            val c = cos(-trayYaw)
            val s = sin(-trayYaw)
            val lx = handDelta.x * c - handDelta.z * s
            val lz = handDelta.x * s + handDelta.z * c
            grabOffsetLocal = Vector3.ZERO
            tc.position = Vector3(
                (tc.position.x + lx).coerceIn(-1.2f * SCALE, 1.2f * SCALE),
                (tc.position.y + handDelta.y).coerceIn(0.03f * SCALE, 1.8f * SCALE),
                (tc.position.z + lz).coerceIn(-1.2f * SCALE, 1.2f * SCALE)
            )
            sound.playSelect()
        }
    }

    fun releaseDraggedBlock() {
        activeDishSource = null
        draggingSceneRoot = false
        lastHandPosMeters = null
        grabOffsetLocal = Vector3.ZERO
        val b = draggedBlock ?: return
        draggedBlock = null
        if (b.isDynamic) {
            b.rootEntity.components[RigidBodyComponent::class.java]?.let { rb ->
                rb.rigidBodyMode = RigidBodyMode.DYNAMIC
                rb.isAffectedByGravity = true
            }
            b.rootEntity.components.set(PhysicsVelocityComponent(Vector3.ZERO, Vector3.ZERO))
            sound.playPlace()
        }
        refreshStats()
    }

    private fun canSpawnKind(kind: BlockKind): Boolean {
        val state = _uiState.value
        if (state.mode == GameMode.TOWER) {
            if (!kind.isFry) return false
            if (state.towerRunning) {
                val level = DIFFICULTY_LEVELS[state.levelIndex]
                val usedFries = blocks.count { it.kind.isFry }
                if (usedFries >= level.budget) {
                    sound.playError()
                    showToast(
                        if (state.lang == Lang.ZH) "薯条用完啦（${level.budget} 根上限），点「重来」再战"
                        else "Out of fries (${level.budget} max). Tap Restart!"
                    )
                    return false
                }
            }
        }
        return true
    }

    // Gallery selected-block controls
    fun rotateSelected(ax: Float, ay: Float, az: Float, angleRad: Float) {
        val block = selectedBlock ?: return
        val tc = block.rootEntity.components[TransformComponent::class.java] ?: return
        val delta = quatFromAxisAngle(ax, ay, az, angleRad)
        tc.quaternion = quatMul(delta, tc.quaternion)
    }

    fun resizeSelectedFry(deltaLen: Float) {
        val block = selectedBlock ?: return
        if (!block.kind.isFry) return
        block.length = (block.length + deltaLen).coerceIn(0.08f, 0.90f)
        val scaleVec = if (fryGlbTemplate != null) {
            Vector3(
                (FRY_THICK * SCALE / FRY_GLB_W) * 1.15f,
                block.length * SCALE,
                (FRY_THICK * SCALE / FRY_GLB_D) * 1.15f
            )
        } else {
            Vector3(1f, block.length, 1f)
        }
        block.visualEntity.components[TransformComponent::class.java]?.setScaleVector(scaleVec)
    }

    fun deleteSelected() {
        val block = selectedBlock ?: return
        block.rootEntity.removeFromParent()
        blocks.remove(block)
        selectedBlock = null
        _uiState.update { it.copy(hasSelectedGalleryBlock = false, selectedGalleryIsFry = false) }
        refreshStats()
    }

    // ==================== Entity Spawning Helpers ====================

    private fun spawnStaticPiece(piece: PresetPiece, isBlueprint: Boolean) {
        if (isBlueprint) {
            val bp = createFallbackVisualEntity(piece.kind, piece.length, piece.scale, blueprintMaterial)
            bp.setName("bp_piece")
            bp.components[TransformComponent::class.java]?.apply {
                position = Vector3(piece.center.x * SCALE, piece.center.y * SCALE, piece.center.z * SCALE)
                if (piece.kind.isFry) {
                    quaternion = quatFromUnitVectors(Vector3(0f, 1f, 0f), piece.dir)
                }
            }
            blueprintRoot.addChild(bp)
            blueprintEntities.add(bp)
            return
        }

        val root = Entity().apply {
            setName("gallery_${piece.kind.name.lowercase()}")
            components[TransformComponent::class.java]?.apply {
                position = Vector3(piece.center.x * SCALE, piece.center.y * SCALE, piece.center.z * SCALE)
                if (piece.kind.isFry) {
                    quaternion = quatFromUnitVectors(Vector3(0f, 1f, 0f), piece.dir)
                }
            }
            components.set(InteractableComponent())
            components.set(HoverEffectComponent())
            components.set(
                CollisionComponent(
                    collisionShape = listOf(
                        ShapeResource.createBox(
                            when (piece.kind) {
                                BlockKind.NUGGET -> Vector3(0.42f * SCALE, 0.26f * SCALE, 0.36f * SCALE)
                                BlockKind.PATTY -> Vector3(0.60f * SCALE, 0.16f * SCALE, 0.60f * SCALE)
                                else -> Vector3(FRY_THICK * SCALE * 1.15f, piece.length * SCALE, FRY_THICK * SCALE * 1.15f)
                            }
                        )
                    ),
                    physicsMaterial = PhysicsMaterialResource(),
                    collisionResponseMode = CollisionResponseMode.TRIGGER_LITE
                )
            )
        }

        val visual = createVisualEntity(piece.kind, piece.length, piece.scale)
            ?: createFallbackVisualEntity(piece.kind, piece.length, piece.scale)
        root.addChild(visual)

        blocksRoot.addChild(root)
        blocks.add(
            BlockEntry(
                rootEntity = root,
                visualEntity = visual,
                kind = piece.kind,
                length = piece.length,
                isDynamic = false,
                mass = piece.kind.mass
            )
        )
    }

    private fun spawnPhysicalPiece(kind: BlockKind, virtualPos: Vector3, quat: Quat): BlockEntry {
        val shape = when (kind) {
            BlockKind.NUGGET -> ShapeResource.createSphere(0.18f * SCALE)
            BlockKind.PATTY -> ShapeResource.createBox(Vector3(0.58f * SCALE, 0.15f * SCALE, 0.58f * SCALE))
            else -> ShapeResource.createBox(
                Vector3(FRY_THICK * SCALE, kind.fryLength * SCALE, FRY_THICK * SCALE)
            )
        }

        val root = Entity().apply {
            setName("phys_${kind.name.lowercase()}")
            components[TransformComponent::class.java]?.apply {
                position = Vector3(virtualPos.x * SCALE, virtualPos.y * SCALE, virtualPos.z * SCALE)
                quaternion = quat
            }
            components.set(InteractableComponent())
            components.set(HoverEffectComponent())
            components.set(
                CollisionComponent(
                    collisionShape = listOf(shape),
                    physicsMaterial = PhysicsMaterialResource(
                        staticFriction = currentFriction,
                        dynamicFriction = currentFriction * 0.9f,
                        restitution = 0.02f
                    ),
                    collisionResponseMode = CollisionResponseMode.COLLIDER_FULL,
                    collisionFilter = CollisionFilter.COLLISION_FILTER_DEFAULT,
                    collisionInfoDetailLevel = CollisionInfoDetailLevel.BRIEF
                )
            )
            components.set(
                RigidBodyComponent().apply {
                    massProperties = MassProperties(
                        mass = kind.mass,
                        centerOfMass = Vector3.ZERO,
                        inertia = Vector3(0.002f, 0.002f, 0.002f),
                        orientationOfInertia = Quat.identity()
                    )
                    rigidBodyMode = RigidBodyMode.DYNAMIC
                    isAffectedByGravity = true
                    linearDamping = 0.12f
                    angularDamping = 0.25f
                    collisionDetectionMode = CollisionDetectionMode.CONTINUOUS
                }
            )
            components.set(
                PhysicsVelocityComponent(
                    linearVelocity = Vector3.ZERO,
                    angularVelocity = Vector3.ZERO
                )
            )
        }

        val visual = createVisualEntity(kind, kind.fryLength, Vector3(1f, 1f, 1f))
            ?: createFallbackVisualEntity(kind, kind.fryLength, Vector3(1f, 1f, 1f))
        root.addChild(visual)

        blocksRoot.addChild(root)
        val entry = BlockEntry(
            rootEntity = root,
            visualEntity = visual,
            kind = kind,
            length = kind.fryLength,
            isDynamic = true,
            mass = kind.mass
        )
        blocks.add(entry)
        return entry
    }

    private fun updateGoalRing() {
        val state = _uiState.value
        val show = state.mode == GameMode.TOWER
        goalRingEntity?.enabled = show
        if (show) {
            val goal = DIFFICULTY_LEVELS[state.levelIndex].goal
            goalRingEntity?.components[TransformComponent::class.java]?.position =
                Vector3(0f, goal * SCALE, 0f)
        }
    }

    private fun selectGalleryBlock(block: BlockEntry?) {
        selectedBlock?.let { prev ->
            (prev.visualEntity.components[ModelComponent::class.java]?.materials?.firstOrNull() as? PhysicallyBasedMaterial)
                ?.setEmissiveColor(Color4(0f, 0f, 0f, 1f))
        }
        selectedBlock = block
        block?.let { next ->
            (next.visualEntity.components[ModelComponent::class.java]?.materials?.firstOrNull() as? PhysicallyBasedMaterial)
                ?.setEmissiveColor(Color4(0.42f, 0.22f, 0.02f, 1f))
        }
        _uiState.update {
            it.copy(
                hasSelectedGalleryBlock = block != null,
                selectedGalleryIsFry = block?.kind?.isFry == true
            )
        }
    }

    private fun clearAllBlocks() {
        blocks.forEach { it.rootEntity.removeFromParent() }
        blocks.clear()
    }

    // ==================== Frame Update Loop ====================

    private fun onFrameUpdate(dt: Float) {
        updateConfetti(dt)

        // Gently spin display food items inside the mini-dishes so they catch the light
        dishSpinAngle += dt * 0.65f
        dishes.forEachIndexed { idx, slot ->
            slot.grabRoot.components[TransformComponent::class.java]?.quaternion =
                quatFromAxisAngle(0f, 1f, 0f, dishSpinAngle + idx * 0.8f)
        }

        val state = _uiState.value
        if (state.mode == GameMode.GALLERY) {
            comDotEntity?.enabled = false
            comRingEntity?.enabled = false
            return
        }

        val (height, stabNow) = computeHeightAndStability()
        updateComIndicator(stabNow)

        if (state.mode == GameMode.TOWER && state.towerRunning) {
            val level = DIFFICULTY_LEVELS[state.levelIndex]
            if (level.wind) {
                windTimer -= dt
                if (windTimer <= 0f) {
                    windTimer = 3f + Random.nextFloat() * 4f
                    windActiveTimer = 0.85f
                    sound.playWind()
                    _uiState.update { it.copy(windActive = true) }
                    val angle = Random.nextFloat() * PI.toFloat() * 2f
                    val kick = level.windMax * 4.5f * SCALE
                    blocks.forEach { b ->
                        if (b.isDynamic && b !== draggedBlock) {
                            val vel = b.rootEntity.components[PhysicsVelocityComponent::class.java]
                            val curLin = vel?.linearVelocity ?: Vector3.ZERO
                            val curAng = vel?.angularVelocity ?: Vector3.ZERO
                            val mult = 0.5f + Random.nextFloat()
                            b.rootEntity.components.set(
                                PhysicsVelocityComponent(
                                    linearVelocity = Vector3(
                                        curLin.x + cos(angle) * kick * mult,
                                        curLin.y,
                                        curLin.z + sin(angle) * kick * mult
                                    ),
                                    angularVelocity = curAng
                                )
                            )
                        }
                    }
                }
                if (windActiveTimer > 0f) {
                    windActiveTimer -= dt
                    if (windActiveTimer <= 0f) {
                        _uiState.update { it.copy(windActive = false) }
                    }
                }
            }

            if (height >= level.goal && stabNow > 0.90f && draggedBlock == null) {
                stableTime += dt
                goalRingMaterial?.setBaseColor(Color4(0.435f, 0.749f, 0.451f, 0.78f))
                if (stableTime >= 5.0f) {
                    endTowerWin(height)
                }
            } else {
                stableTime = 0f
                goalRingMaterial?.setBaseColor(Color4(0.855f, 0.161f, 0.110f, 0.58f))
            }
        }

        if (state.mode == GameMode.SANDBOX && blocks.isNotEmpty() && milestones.isNotEmpty()) {
            if (height >= milestones.first()) {
                val reached = milestones.removeAt(0)
                sound.playMilestone()
                showToast(
                    if (state.lang == Lang.ZH)
                        "🎉 突破 ${"%.1f".format(reached)}m！重心越低越稳"
                    else
                        "🎉 Passed ${"%.1f".format(reached)}m! Lower center of mass is steadier."
                )
            }
        }

        statAccumulator += dt
        if (statAccumulator >= 0.12f) {
            statAccumulator = 0f
            refreshStats(cachedHeight = height, cachedStab = (stabNow * 100f).toInt())
        }
    }

    private fun computeHeightAndStability(): Pair<Float, Float> {
        if (blocks.isEmpty()) return 0f to 1f
        var maxH = 0f
        var motionSum = 0f
        var dynCount = 0
        for (b in blocks) {
            val tc = b.rootEntity.components[TransformComponent::class.java] ?: continue
            val halfH = when (b.kind) {
                BlockKind.NUGGET -> 0.16f
                BlockKind.PATTY -> 0.08f
                else -> b.length * 0.5f
            }
            val yVirt = (tc.position.y / SCALE) + halfH
            if (yVirt > maxH) maxH = yVirt

            if (b.isDynamic) {
                val vel = b.rootEntity.components[PhysicsVelocityComponent::class.java]
                if (vel != null) {
                    val lv = vel.linearVelocity
                    val av = vel.angularVelocity
                    val lMag = sqrt(lv.x * lv.x + lv.y * lv.y + lv.z * lv.z) / SCALE
                    val aMag = sqrt(av.x * av.x + av.y * av.y + av.z * av.z)
                    motionSum += lMag + aMag * 0.1f
                }
                dynCount++
            }
        }
        val avgMotion = if (dynCount > 0) motionSum / dynCount else 0f
        val stab = (1f - avgMotion / 0.6f).coerceIn(0f, 1f)
        return maxH to stab
    }

    private fun updateComIndicator(stab: Float) {
        val show = _uiState.value.mode != GameMode.GALLERY && blocks.isNotEmpty()
        comDotEntity?.enabled = show
        comRingEntity?.enabled = show
        if (!show) return

        var totalM = 0f
        var sumX = 0f
        var sumZ = 0f
        for (b in blocks) {
            if (!b.isDynamic) continue
            val p = b.rootEntity.components[TransformComponent::class.java]?.position ?: continue
            totalM += b.mass
            sumX += b.mass * p.x
            sumZ += b.mass * p.z
        }
        if (totalM <= 0f) return
        val cx = sumX / totalM
        val cz = sumZ / totalM
        comDotEntity?.components[TransformComponent::class.java]?.position = Vector3(cx, 0.018f * SCALE, cz)
        comRingEntity?.components[TransformComponent::class.java]?.position = Vector3(cx, 0.010f * SCALE, cz)

        val color = when {
            stab > 0.85f -> Color4(0.435f, 0.749f, 0.451f, 1f)
            stab > 0.55f -> Color4(1.0f, 0.549f, 0.259f, 1f)
            else -> Color4(0.855f, 0.161f, 0.110f, 1f)
        }
        comDotMaterial?.setBaseColor(color)
        comRingMaterial?.setBaseColor(Color4(color.red, color.green, color.blue, 0.65f))
    }

    private fun endTowerWin(height: Float) {
        val state = _uiState.value
        val usedFries = blocks.count { it.kind.isFry }
        val levelIdx = state.levelIndex
        val prevBest = state.bestRecords[levelIdx]
        val isNewRecord = prevBest == null || usedFries < prevBest.fries

        val updatedBest = if (isNewRecord) {
            val rec = BestRecord(fries = usedFries, height = height)
            scoreStore.saveBestRecord(levelIdx, rec)
            state.bestRecords + (levelIdx to rec)
        } else {
            state.bestRecords
        }

        _uiState.update {
            it.copy(
                towerRunning = false,
                windActive = false,
                stableTime = 5f,
                bestRecords = updatedBest
            )
        }

        sound.playWin()
        spawnConfetti()
        val lang = state.lang
        showToast(
            if (isNewRecord) {
                if (lang == Lang.ZH) "🏆 新纪录！$usedFries 根薯条搭到 ${"%.2f".format(height)}m！"
                else "🏆 New record! $usedFries fries to ${"%.2f".format(height)}m!"
            } else {
                if (lang == Lang.ZH) "🎉 挑战成功！$usedFries 根 · ${"%.2f".format(height)}m"
                else "🎉 Cleared! $usedFries fries · ${"%.2f".format(height)}m"
            }
        )
    }

    private fun spawnConfetti() {
        clearConfetti()
        val colors = listOf("0xDA291CFF", "0xFFC72CFF", "0x6FBF73FF", "0x4A90D9FF", "0xFF8C42FF")
        val mesh = MeshResource.createBox(Vector3(0.025f * SCALE, 0.045f * SCALE, 0.008f * SCALE))
        for (i in 0 until 48) {
            val mat = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
                setBaseColor(Color4.fromLinearHex(colors[i % colors.size]))
            }
            val e = ModelEntity(mesh, mat).apply { setName("confetti_$i") }
            val piece = ConfettiPiece(
                entity = e,
                x = (Random.nextFloat() - 0.5f) * 0.9f * SCALE,
                y = (0.3f + Random.nextFloat() * 0.5f) * SCALE,
                z = (Random.nextFloat() - 0.5f) * 0.9f * SCALE,
                vx = (Random.nextFloat() - 0.5f) * 0.5f * SCALE,
                vy = (1.1f + Random.nextFloat() * 0.9f) * SCALE,
                vz = (Random.nextFloat() - 0.5f) * 0.5f * SCALE,
                spin = (Random.nextFloat() - 0.5f) * 8f,
                life = 2.6f + Random.nextFloat() * 1.2f
            )
            e.components[TransformComponent::class.java]?.position = Vector3(piece.x, piece.y, piece.z)
            confettiRoot.addChild(e)
            confettiPieces.add(piece)
        }
    }

    private fun updateConfetti(dt: Float) {
        if (confettiPieces.isEmpty()) return
        val iter = confettiPieces.iterator()
        while (iter.hasNext()) {
            val p = iter.next()
            p.life -= dt
            if (p.life <= 0f) {
                p.entity.removeFromParent()
                iter.remove()
                continue
            }
            p.vy -= 2.2f * SCALE * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
            p.entity.components[TransformComponent::class.java]?.apply {
                position = Vector3(p.x, p.y, p.z)
                quaternion = quatFromEulerXYZ(p.life * p.spin, p.life * p.spin * 0.7f, 0f)
            }
        }
    }

    private fun clearConfetti() {
        confettiPieces.forEach { it.entity.removeFromParent() }
        confettiPieces.clear()
    }

    private fun refreshStats(cachedHeight: Float? = null, cachedStab: Int? = null) {
        val fries = blocks.count { it.kind.isFry }
        val others = blocks.size - fries
        val pair = if (cachedHeight != null && cachedStab != null) {
            cachedHeight to (cachedStab / 100f)
        } else {
            computeHeightAndStability()
        }
        _uiState.update {
            it.copy(
                blockCount = blocks.size,
                fryCount = fries,
                otherCount = others,
                towerHeight = pair.first,
                stabilityPct = (pair.second * 100f).toInt(),
                stableTime = stableTime
            )
        }
    }

    private fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message, toastId = it.toastId + 1L) }
    }

    private fun quatFromAxisAngle(ax: Float, ay: Float, az: Float, angle: Float): Quat {
        val len = sqrt(ax * ax + ay * ay + az * az)
        if (len < 1e-6f) return Quat.identity()
        val half = angle * 0.5f
        val s = sin(half) / len
        return Quat(ax * s, ay * s, az * s, cos(half))
    }

    private fun quatMul(a: Quat, b: Quat): Quat = Quat(
        a.w * b.x + a.x * b.w + a.y * b.z - a.z * b.y,
        a.w * b.y - a.x * b.z + a.y * b.w + a.z * b.x,
        a.w * b.z + a.x * b.y - a.y * b.x + a.z * b.w,
        a.w * b.w - a.x * b.x - a.y * b.y - a.z * b.z
    )

    private fun quatFromEulerXYZ(rx: Float, ry: Float, rz: Float): Quat {
        val qx = quatFromAxisAngle(1f, 0f, 0f, rx)
        val qy = quatFromAxisAngle(0f, 1f, 0f, ry)
        val qz = quatFromAxisAngle(0f, 0f, 1f, rz)
        return quatMul(qy, quatMul(qx, qz))
    }

    private fun quatFromUnitVectors(from: Vector3, to: Vector3): Quat {
        val fLen = sqrt(from.x * from.x + from.y * from.y + from.z * from.z)
        val tLen = sqrt(to.x * to.x + to.y * to.y + to.z * to.z)
        if (fLen < 1e-6f || tLen < 1e-6f) return Quat.identity()
        val fx = from.x / fLen; val fy = from.y / fLen; val fz = from.z / fLen
        val tx = to.x / tLen; val ty = to.y / tLen; val tz = to.z / tLen
        val dot = fx * tx + fy * ty + fz * tz
        if (dot > 0.9999f) return Quat.identity()
        if (dot < -0.9999f) {
            return quatFromAxisAngle(1f, 0f, 0f, PI.toFloat())
        }
        val cx = fy * tz - fz * ty
        val cy = fz * tx - fx * tz
        val cz = fx * ty - fy * tx
        val w = 1f + dot
        val n = sqrt(cx * cx + cy * cy + cz * cz + w * w)
        return Quat(cx / n, cy / n, cz / n, w / n)
    }
}
