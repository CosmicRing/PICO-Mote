# 偏心 · Mote

![偏心，小鳐会游回你经常投喂的地方](docs/poster-wide.jpg)

在房间里养一只小鳐。第一次见面，它随意巡游。在左礁喂它两次，再把手放下。过一会儿，那里已经没有食物，它却会游回去，停一下。

你可以试着改变它的习惯。继续在右边喂，它会先犹豫，慢慢偏向右边。打开「观察手记」，能看到实际吃下的餐数、回访次数和最近发生的事。

## 一分钟相处

1. **投喂**　点一侧的珊瑚或「投喂左礁 / 投喂右礁」。等它游到、吃完，再喂同一侧。新存档通常两餐就会形成偏好。提示正在消化时，等它再饿一点。
2. **等它自己回来**　先留在默认模式，松手观察约十秒。它有时会先小憩。打开右侧独立窗口「观察手记」，看看回访有没有增加。
3. **打个招呼**　轻点小鳐，它会游近。短时间里连点两次，它会退后。等它平静下来再试。
4. **用距离说话**　固定好水域，选择「动作感应」。面向它，缓慢靠近一点，再停住。轻轻向一侧歪头，或在身前伸出一只手掌，停留几秒。通过「退出感应」回到共享空间。保持周围空旷，无需走动或快速前冲。
5. **隔一会儿再来**　关闭窗口，重新打开应用。偏好、餐数和回访会保留。离开期间只依据经过的时间计算消化与休息，不会虚构相遇记录。

![真实 PICO 模拟器截图，小鳐回访空的左礁](docs/detail-01.jpg)

## 它如何回应

| 身体或环境的变化 | 你会看到什么 |
| --- | --- |
| 游速、饱腹和疲劳变化 | 巡游、振翅、进食、消化、休息交替。转向有惯性。 |
| 近期常在同一侧吃到食物 | 只在真正抵达并吃到时记一次。近期经历比早期经历权重大，偏好可逆。 |
| 面向水域、缓慢接近并停留 | 它试探着靠近。离得太近时它让开，突然逼近可能惊动它。 |
| 头向肩侧轻倾或持续伸掌 | 有效追踪时，它会跟着侧倾或游向手掌。持续互动略微增加信任。 |
| 在它靠近时面向它迅速后撤 | 它暂停接近，并更新下一次的接近距离。转头、沉默或短暂挥手都不会被当作负面反馈。 |

**边界**　版本 1.1 使用本机运动规则和带遗忘的记忆。它能对相对动作作出回应，无法据此确定人的情绪。设备追踪范围以外的人、全身姿态和房间里的物体不在感知范围内。移动水域也会改变相对距离。模拟器已验证头显相对移动，真机歪头、手掌跟随和不同光线条件仍需验证。

**数据**　默认共享空间支持点按、投喂和手记。显式开启 Mixed Stage 后，才启动系统的头显与手部追踪接口。暂停或离开时停止追踪。应用不读取原始摄像头画面、眼动或麦克风，不保存位姿轨迹。它在应用本地保存出生与存档时间、两侧餐数、回访数、偏好、饱腹、疲劳、信任和最近一条事件。无需账号、推理服务或联网。

## 运行与构建

面向 PICO OS 6 的 Android Spatial 应用。包名 `studio.mote.life`，版本 `1.1`，版本号 `2`。使用 PICO Spatial SDK BOM 6.1.9、Kotlin 2.1.20、SpatialUI 和 Android API 35，目标 ABI 为 arm64-v8a。已在 PICO Emulator 6.1.0 跑通。普通 Android 模拟器缺少所需的空间运行环境。

安装 JDK 21 与 Android SDK Platform 35，配置 `JAVA_HOME`、`ANDROID_HOME`，或在本机 `local.properties` 中设置 Android SDK 路径。首次构建需要访问 Google Maven、Maven Central 和项目声明的 Volcengine 仓库。用 Android Studio 打开仓库根目录后先执行 **Sync Project with Gradle Files**。

在 Windows PowerShell 中运行下列命令。macOS / Linux 将 `.\gradlew.bat` 换成 `./gradlew`。

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
.\gradlew.bat :app:assembleRelease
```

调试安装包位于 `app/build/outputs/apk/debug/app-debug.apk`。Release 默认输出未签名 APK，发布时用自己的密钥签名，保管好密钥以便后续覆盖安装。安装同一包名的更新时需使用相同签名。卸载会删除该设备上的应用存档。

安装 PICO CLI 后先执行 `pico-cli device list`，再将下面的设备序列号改为实际目标。

```powershell
$serial = 'emulator-5556'
pico-cli app install -d $serial app/build/outputs/apk/debug/app-debug.apk
pico-cli app launch -d $serial studio.mote.life --activity .platform.LaunchActivity
```

## 维护指南

源码位于 [app/src/main/java/studio/mote/life](app/src/main/java/studio/mote/life)。

| 入口 | 修改位置 |
| --- | --- |
| 体积窗口、右侧手记、可选 Mixed Stage | [Main.kt](app/src/main/java/studio/mote/life/Main.kt) |
| 生理节奏、游动、觅食与回访 | [LifeUseCase.kt](app/src/main/java/studio/mote/life/domain/usecase/LifeUseCase.kt) |
| 偏好阈值、存档、离线恢复 | [Life.kt](app/src/main/java/studio/mote/life/domain/model/Life.kt) 和 [data/repository](app/src/main/java/studio/mote/life/data/repository) |
| 追踪生命周期与局部坐标转换 | [Room.kt](app/src/main/java/studio/mote/life/ui/habitat/components/Room.kt) |
| 靠近、回避、歪头与伸掌的判断 | [Encounter.kt](app/src/main/java/studio/mote/life/domain/model/Encounter.kt) |
| 空间实体、碰撞、动作与逐帧更新 | [Lagoon.kt](app/src/main/java/studio/mote/life/ui/habitat/components/Lagoon.kt) |
| 单元测试 | [app/src/test](app/src/test) |

小鳐、珊瑚和光粒模型已随 [assets](app/src/main/assets) 提交，构建无需另装建模工具。要调整造型，可用 Python 3.11、NumPy 和 Pillow 运行 [art/make_mote.py](art/make_mote.py) 与 [art/make_reef.py](art/make_reef.py)。若修改节点名或轴心，同时检查 Lagoon 中的绑定和碰撞范围。

## 版本记录与创作工具

- **1.1** 增加可退出的动作感应，按相对距离、速度、侧倾和手掌位置回应，沿用原有存档。
- **1.0** 实现自主巡游、觅食、可逆的地点偏好、本地记忆和独立观察手记。

开发中使用 OpenAI Codex（GPT-6）辅助交互设计、Kotlin 编程、原创程序化建模、测试和文档整理，使用 PICO CLI 进行项目创建、部署与模拟器采集。运行时不依赖语言模型。
