# 薯条建筑师 · FriesCraft Spatial（PICO 原生版）

基于开源创意作品 [yuzhang-zhong/mcd-fries-architect](https://github.com/yuzhang-zhong/mcd-fries-architect) 打造的 **PICO Spatial SDK 6.3.4（Android / Kotlin）原生 Volumetric 空间物理搭建应用**。

在混合现实（MR）中将红色圆餐桌、米白餐盘、平滑倒角薯条、酥脆麦乐鸡和焦香牛肉饼搬到眼前，支持 **PICO OS 6 眼动注视高亮、单手直接抓取摆放、手腕/手柄姿态同步、主餐盘整桌拖动与双手水平旋转**。

---

## 核心玩法

| 模式 | 说明 |
| --- | --- |
| **图鉴（Gallery）** | 内置 12 种预设食物造型（官方三角龙、网红麦当龙、薯条小乌龟、麦当大闸蟹、金拱门 M、薯条爱心、薯条火箭、薯条章鱼、仙人掌盆栽、生日蜡烛蛋糕、麦乐鸡雪人、麦门皇冠）；支持点选积木微调旋转、调整薯条长短与删除。 |
| **自由搭（Sandbox）** | 直接从右侧 5 个 3D 食材小盘子（短/中/长薯条、麦乐鸡、牛肉饼）抓取实体放入餐盘，松手触发真实刚体物理重力；内置蓝图对照叠加与实时高度/稳定度统计。 |
| **高塔挑战（Tower）** | 仅使用薯条挑战目标高度并**稳住 5 秒**通关：新手（0.55m / 20 根 / 无风）、老手（0.80m / 16 根 / 轻风）、妖风（1.05m / 14 根 / 强阵风）；最佳纪录自动保存至本地。 |

## 空间交互（PICO OS 6）

- **眼动 + 捏合 / 手部直接抓取 / 手柄射线**：看向右侧 5 个 3D 食材小盘子并捏合拖动，即在手里实时生成对应物理实体并随手势/手腕自由旋转与上下摆放，松手受重力落下。
- **整桌拖动与旋转**：直接拖动红餐桌或米白餐盘可在 3D 空间内自由挪位；**双手捏合旋转**可沿水平 Y 轴顺滑旋转整张餐桌。
- **PICO OS 6 毛玻璃控制面板**：左侧悬浮 `Material.Regular` 原生毛玻璃面板，提供模式切换、12 种图鉴、蓝图开关、挑战难度、复位视角与音效开关。

## 3D 模型资产（`app/src/main/assets/models/`）

- `table.glb`：红色光泽圆餐桌（PICO AI 生成服务，`tripo-v3.1`）
- `tray.glb`：米白防滑弧边餐盘（PICO AI 生成服务，`tripo-v3.1`）
- `fry.glb`：平滑圆角倒角薯条（程序建模 + 金黄脆皮盐粒真实纹理，280 面）
- `nugget.glb`：酥脆黄金麦乐鸡（PICO AI 生成服务，`tripo-v3.1`）
- `patty.glb`：焦香烤牛肉饼（PICO AI 生成服务，`tripo-v3.1`）

## 项目结构（符合 PICO VibeLab 构建规范）

- 根目录包含完整的 Gradle 配置与 Wrapper（`settings.gradle.kts`、`build.gradle.kts`、`gradle.properties`、`gradlew`、`gradlew.bat`、`gradle/`）。
- 唯一 Application 模块 `:app`（包名 `com.friescraft.spatial`）。
- 已集成原生双层 3D 分层启动图标（`icon_3d_layer_0/1.png`、`icon_3d_sdf_0/1.png`、`drawables_3d.xml`、`ic_spatial_launcher.png`）及发布用 JPEG 图标（`assets/app_icon.jpg`）。

## 本地编译

```bash
# macOS / Linux
./gradlew assembleRelease

# Windows
.\gradlew.bat assembleRelease
```

环境要求：JDK 17+、Android SDK Platform 35、`com.pico.spatial:bom:6.3.4`。

## 致谢与免责声明

- 原创意玩法与 12 种预设坐标参考：[yuzhang-zhong/mcd-fries-architect](https://github.com/yuzhang-zhong/mcd-fries-architect)（独立创意参赛作品）。
- 本项目为独立开发与学习演示作品，**非麦当劳官方产品，无官方品牌授权或背书**。
