package com.friescraft.spatial.game

import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object Presets {
    private fun v(x: Float, y: Float, z: Float) = Vector3(x, y, z)

    fun build(id: PresetId): List<PresetPiece> = buildList {
        fun fry(center: Vector3, dir: Vector3, len: Float) {
            add(PresetPiece(BlockKind.FRY_M, center, dir, length = len))
        }
        fun nugget(pos: Vector3, scale: Float = 1f) {
            add(PresetPiece(BlockKind.NUGGET, pos, scale = Vector3(scale, scale, scale)))
        }
        fun patty(pos: Vector3, sx: Float = 1f, sy: Float = 1f, sz: Float = 1f) {
            add(PresetPiece(BlockKind.PATTY, pos, scale = Vector3(sx, sy, sz)))
        }

        when (id) {
            PresetId.TRICERATOPS -> {
                nugget(v(0f, 0.30f, 0f))
                nugget(v(0.46f, 0.62f, 0f), 0.62f)
                fry(v(0.30f, 0.47f, 0f), v(0.55f, 0.83f, 0f), 0.42f)
                fry(v(0.17f, 0.26f, 0.13f), v(0.15f, -1f, 0.25f), 0.34f)
                fry(v(0.17f, 0.26f, -0.13f), v(0.15f, -1f, -0.25f), 0.34f)
                fry(v(-0.19f, 0.26f, 0.13f), v(-0.15f, -1f, 0.25f), 0.34f)
                fry(v(-0.19f, 0.26f, -0.13f), v(-0.15f, -1f, -0.25f), 0.34f)
                fry(v(0.56f, 0.74f, 0.06f), v(0.85f, 0.5f, 0.15f), 0.20f)
                fry(v(0.56f, 0.74f, -0.06f), v(0.85f, 0.5f, -0.15f), 0.20f)
                fry(v(0.60f, 0.66f, 0f), v(0.95f, 0.2f, 0f), 0.16f)
                fry(v(-0.35f, 0.33f, 0f), v(-0.85f, 0.45f, 0f), 0.40f)
                fry(v(-0.14f, 0.47f, 0f), v(-0.3f, 1f, 0.1f), 0.16f)
                fry(v(-0.02f, 0.49f, 0f), v(-0.1f, 1f, -0.1f), 0.17f)
                fry(v(0.10f, 0.47f, 0f), v(0.1f, 1f, 0.1f), 0.16f)
                fry(v(0.20f, 0.44f, 0f), v(0.3f, 1f, -0.05f), 0.15f)
            }
            PresetId.MAIDADLONG -> {
                nugget(v(0f, 0.28f, 0f))
                fry(v(0.14f, 0.22f, 0.12f), v(0.1f, -1f, 0.2f), 0.26f)
                fry(v(0.14f, 0.22f, -0.12f), v(0.1f, -1f, -0.2f), 0.26f)
                fry(v(-0.14f, 0.22f, 0.12f), v(-0.1f, -1f, 0.2f), 0.26f)
                fry(v(-0.14f, 0.22f, -0.12f), v(-0.1f, -1f, -0.2f), 0.26f)
                fry(v(0.30f, 0.42f, 0f), v(0.5f, 0.85f, 0f), 0.30f)
                fry(v(0.42f, 0.60f, 0f), v(0.9f, 0.3f, 0f), 0.20f)
                fry(v(-0.33f, 0.32f, 0f), v(-0.85f, 0.4f, 0f), 0.36f)
            }
            PresetId.TURTLE -> {
                nugget(v(0f, 0.20f, 0f))
                for (i in 0 until 7) {
                    val a = i.toFloat() / 7f * (PI.toFloat() * 2f)
                    fry(
                        v(cos(a) * 0.13f, 0.30f, sin(a) * 0.13f),
                        v(cos(a) * 0.9f, 0.55f, sin(a) * 0.9f),
                        0.22f
                    )
                }
                fry(v(0f, 0.34f, 0f), v(0f, 1f, 0f), 0.20f)
                fry(v(0.24f, 0.12f, 0.14f), v(0.6f, -0.8f, 0.4f), 0.14f)
                fry(v(0.24f, 0.12f, -0.14f), v(0.6f, -0.8f, -0.4f), 0.14f)
                fry(v(-0.24f, 0.12f, 0.14f), v(-0.6f, -0.8f, 0.4f), 0.14f)
                fry(v(-0.24f, 0.12f, -0.14f), v(-0.6f, -0.8f, -0.4f), 0.14f)
            }
            PresetId.CRAB -> {
                patty(v(0f, 0.30f, 0f))
                for (i in 0 until 4) {
                    val off = -0.05f + i * 0.10f
                    fry(v(-0.42f, 0.26f, off), v(-0.85f, -0.35f, (i - 1.5f) * 0.25f), 0.34f)
                    fry(v(0.42f, 0.26f, off), v(0.85f, -0.35f, (i - 1.5f) * 0.25f), 0.34f)
                }
                fry(v(-0.20f, 0.34f, 0.40f), v(-0.35f, 0.2f, 0.9f), 0.34f)
                fry(v(0.20f, 0.34f, 0.40f), v(0.35f, 0.2f, 0.9f), 0.34f)
                fry(v(-0.30f, 0.40f, 0.56f), v(-0.7f, 0.4f, 0.55f), 0.16f)
                fry(v(0.30f, 0.40f, 0.56f), v(0.7f, 0.4f, 0.55f), 0.16f)
                fry(v(-0.08f, 0.42f, 0.28f), v(-0.15f, 1f, 0.3f), 0.14f)
                fry(v(0.08f, 0.42f, 0.28f), v(0.15f, 1f, 0.3f), 0.14f)
            }
            PresetId.ARCHES -> {
                val n = 13
                val span = 1.15f
                for (i in 0 until n) {
                    val x = -span / 2f + (i.toFloat() / (n - 1)) * span
                    val h1 = 0.72f * sqrt(max(0f, 1f - ((x + 0.29f) / 0.30f).pow(2)))
                    val h2 = 0.72f * sqrt(max(0f, 1f - ((x - 0.29f) / 0.30f).pow(2)))
                    val h = max(max(h1, h2), 0.12f)
                    fry(v(x, h / 2f, 0f), v(0f, 1f, 0f), h)
                }
            }
            PresetId.HEART -> {
                val n = 14
                val pts = (0 until n).map { i ->
                    val t = i.toFloat() / n * (PI.toFloat() * 2f)
                    val x = 16f * sin(t).pow(3)
                    val y = 13f * cos(t) - 5f * cos(2f * t) - 2f * cos(3f * t) - cos(4f * t)
                    v(x / 34f, 0f, -y / 40f)
                }
                for (i in 0 until n) {
                    val p = pts[i]
                    val q = pts[(i + 1) % n]
                    val dir = v(q.x - p.x, 0f, q.z - p.z)
                    val mid = v((p.x + q.x) * 0.5f, 0.05f, (p.z + q.z) * 0.5f)
                    fry(mid, dir, 0.16f)
                }
            }
            PresetId.ROCKET -> {
                fry(v(0.07f, 0.40f, 0.07f), v(0f, 1f, 0f), 0.80f)
                fry(v(0.07f, 0.40f, -0.07f), v(0f, 1f, 0f), 0.80f)
                fry(v(-0.07f, 0.40f, 0.07f), v(0f, 1f, 0f), 0.80f)
                fry(v(-0.07f, 0.40f, -0.07f), v(0f, 1f, 0f), 0.80f)
                fry(v(0.06f, 0.86f, 0.06f), v(-0.35f, 1f, -0.35f), 0.24f)
                fry(v(0.06f, 0.86f, -0.06f), v(-0.35f, 1f, 0.35f), 0.24f)
                fry(v(-0.06f, 0.86f, 0.06f), v(0.35f, 1f, -0.35f), 0.24f)
                fry(v(-0.06f, 0.86f, -0.06f), v(0.35f, 1f, 0.35f), 0.24f)
                for (i in 0 until 3) {
                    val a = i.toFloat() / 3f * (PI.toFloat() * 2f) + PI.toFloat() / 6f
                    fry(
                        v(cos(a) * 0.13f, 0.16f, sin(a) * 0.13f),
                        v(cos(a) * 0.9f, -0.45f, sin(a) * 0.9f),
                        0.30f
                    )
                }
            }
            PresetId.OCTOPUS -> {
                nugget(v(0f, 0.30f, 0f))
                for (i in 0 until 8) {
                    val a = i.toFloat() / 8f * (PI.toFloat() * 2f)
                    fry(v(cos(a) * 0.36f, 0.05f, sin(a) * 0.36f), v(cos(a), 0f, sin(a)), 0.30f)
                }
            }
            PresetId.CACTUS -> {
                patty(v(0f, 0.05f, 0f), 0.8f, 0.7f, 0.8f)
                fry(v(0f, 0.42f, 0f), v(0f, 1f, 0f), 0.62f)
                fry(v(-0.16f, 0.44f, 0f), v(-1f, 0f, 0f), 0.20f)
                fry(v(-0.26f, 0.56f, 0f), v(0f, 1f, 0f), 0.24f)
                fry(v(0.16f, 0.34f, 0f), v(1f, 0f, 0f), 0.20f)
                fry(v(0.26f, 0.45f, 0f), v(0f, 1f, 0f), 0.22f)
                fry(v(0f, 0.76f, 0f), v(1f, 0.15f, 0f), 0.12f)
            }
            PresetId.CAKE -> {
                patty(v(0f, 0.075f, 0f), 1.1f, 1f, 1.1f)
                patty(v(0f, 0.21f, 0f), 0.75f, 0.8f, 0.75f)
                for (i in 0 until 5) {
                    val a = i.toFloat() / 5f * (PI.toFloat() * 2f)
                    fry(v(cos(a) * 0.16f, 0.36f, sin(a) * 0.16f), v(0f, 1f, 0f), 0.16f)
                }
                fry(v(0f, 0.38f, 0f), v(0f, 1f, 0f), 0.20f)
            }
            PresetId.SNOWMAN -> {
                nugget(v(0f, 0.18f, 0f))
                nugget(v(0f, 0.46f, 0f), 0.68f)
                fry(v(-0.32f, 0.28f, 0f), v(-0.9f, 0.35f, 0.15f), 0.30f)
                fry(v(0.32f, 0.28f, 0f), v(0.9f, 0.35f, -0.15f), 0.30f)
                fry(v(0f, 0.46f, 0.22f), v(0f, -0.05f, 1f), 0.16f)
                fry(v(0f, 0.60f, 0f), v(1f, 0f, 0.2f), 0.22f)
            }
            PresetId.CROWN -> {
                val n = 9
                val r = 0.32f
                for (i in 0 until n) {
                    val a = i.toFloat() / n * (PI.toFloat() * 2f)
                    val h = if (i % 2 == 0) 0.42f else 0.24f
                    fry(v(cos(a) * r, h / 2f, sin(a) * r), v(0f, 1f, 0f), h)
                }
                nugget(v(0f, 0.10f, 0f), 0.55f)
            }
        }
    }
}
