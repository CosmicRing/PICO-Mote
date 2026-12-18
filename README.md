# 偏心 · Mote

![偏心，小鳐会游回你经常投喂的地方](docs/poster-wide.jpg)

在房间里养一只小鳐。你只要安静地看着它，它也会试着游近，划一道弧线，等你回应。下次它再游出那道熟悉的弧线，你们就有了自己的招呼。

它也会记住吃饭的地方。在左礁喂它两次，再把手放下。过一会儿，那里已经没有食物，它却会游回去，停一下。

你可以试着改变它的习惯。继续在右边喂，它会先犹豫，慢慢偏向右边。打开「观察手记」，能看到实际吃下的餐数、回访次数和最近发生的事。

## 这次让它主动

1. 固定好水域，打开「观察手记」和「动作感应」。面向水域，放下手，安静等几秒。小鳐会自己游过来，心形亮起，停在「等你回应」。进食、休息或回访时，它会先忙自己的事。
2. 看到它招呼你，等它游近再做选择。可以伸出手掌停半秒、稍稍靠近并停住，或直接轻点小鳐一次。它会记住这次成功的游法。放下手，等它下次来找你。动作感应关闭时它照常生活，暂停发起邀请。
3. 稍微拉开距离并停住，它会给你空间，减少使用这次游法。没有回应时，它会安静游开，延后下次尝试。转头、追踪中断或暂停不计为回应或拒绝。
4. 「观察手记」里的邀请次数包含已发出但中途被打断的邀请。回应次数只计算收到的明确回应。手记同时显示动作学习更新次数。每次交流可以带来多次动作更新，最多记一次回应。

## 教它游一圈

1. 固定水域，打开「动作感应」。面向小鳐，等它从进食或小憩中醒来。伸出一只手掌，在舒适的范围内朝同一方向慢慢画圈约十秒。一只手就够了。
2. 趁手还在动时收手，保持面向它。它有时会短暂「接着游」。退出感应，让它自己游一会儿。再试着教反方向的圈、斜线或波浪。
3. 打开「观察手记」。出现「动作学习」后，数字表示累计有效参数更新次数。点「忘记动作」，再点「确认忘记」会清除游法和邀请偏好，餐数、回访和信任仍在。

**没有头显时**　[本地动作实验](lab/README.md)用鼠标或触屏模拟手掌，运行同一份 Kotlin 学习与游动代码。点「对比游法」可以对照初次见面和当前记忆。网页和头显各自在本地保存，互不同步。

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

## 哪部分是学出来的

- **主动试探**　稳定面向水域约 4.4 秒且能够互动时，模型结合已学的横移和上浮趋势，生成摆幅、升降、曲率、速度与前探程度。每次只发起一个邀请，约 6.8 秒内观察新回应。它保留至多四组动作参数，根据结果更新所选游法的分数。回应后倾向复用，持续后退则降低评分。沉默不改变分数或信任。模型偶尔尝试新动作，重复的是动作参数，实际路径还受惯性与当前身体状态影响。
- **边看边学**　小鳐根据当前横向位置、高度、头部侧倾、相对距离及其变化速度，预测接下来 300 毫秒的位移。等到实际动作出现，再用误差修正预测。有效互动期间以 20 Hz 重采样，手掌和单独头部动作各有一组参数。静止和微小抖动会被过滤。
- **边游边用**　归一化最小均方算法（NLMS）持续更新 64 个权重。预测会改变跟随路径、深度和倾斜。动作足够明显且人仍面向水域时，它可以在收手后续游最多约 0.9 秒。自主巡游也读取这些参数，但它自己的动作不会成为训练样本。
- **保留本能**　觅食、睡眠、避让、游动惯性和双翼节奏仍由规则和运动方程控制。这个小模型能学局部方向和转弯习惯，无法复刻任意长的完整舞蹈，也无法据此确定人的情绪。设备追踪范围以外的人、全身姿态和房间物体不在感知范围内。

**可复现实验**　在 [AdaptiveSwimTest](app/src/test/java/studio/mote/life/ui/habitat/AdaptiveSwimTest.kt) 中，两只小鳐各接受 14 秒方向相反的椭圆示范。存档再读回，输入同样的水平扫动，在 30、60、72、90 Hz 的合成输入下，两条游路的最大高度差均在 4.2 至 4.4 厘米之间。另一次测试中，只保留两组学到的参数，其他初始条件相同，10 秒自主巡游的最大高度差约为 2.7 厘米。以上是程序内位移，真机手掌、歪头和不同光线条件仍待验证。

[InvitationChoiceTest](app/src/test/java/studio/mote/life/domain/usecase/InvitationChoiceTest.kt) 固定初始身体状态和出生时间，只改变上次邀请得到的回应。用 30、60、72、90 Hz 四组合成输入复测，下一次邀请前两秒的三维路径最大间距均约为 28 厘米。另一个 30 分钟行为仿真会在每次邀请后伸掌，期间出现了 109 次邀请，其中 98 次复用、11 次探索。该仿真不测设备的实际渲染速度。

**数据**　默认共享空间支持点按、投喂和手记。显式开启 Mixed Stage 后，才启动系统的头显与手部追踪接口。暂停或离开时停止追踪。应用不读取原始摄像头画面、眼动或麦克风，不保存位姿轨迹。它在应用本地保存出生与存档时间、两侧餐数、回访数、偏好、饱腹、疲劳、信任、最近一条事件、动作模型权重、更新次数，以及邀请动作参数、评分和汇总次数。无需账号、推理服务或联网。

## 运行与构建

面向 PICO OS 6 的 Android Spatial 应用。包名 `studio.mote.life`，版本 `1.3`，版本号 `4`。使用 PICO Spatial SDK BOM 6.1.9、Kotlin 2.1.20、SpatialUI 和 Android API 35，目标 ABI 为 arm64-v8a。已在 PICO Emulator 6.1.0 跑通。普通 Android 模拟器缺少所需的空间运行环境。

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
| 邀请动作、回应窗口与本地记录 | [Invitation.kt](app/src/main/java/studio/mote/life/domain/model/Invitation.kt) 和 [InvitationCodec.kt](app/src/main/java/studio/mote/life/domain/model/InvitationCodec.kt) |
| 在线预测、学习、校验和读档 | [MotionLearner.kt](app/src/main/java/studio/mote/life/domain/model/MotionLearner.kt) 和 [SkillMemory.kt](app/src/main/java/studio/mote/life/domain/model/SkillMemory.kt) |
| 空间实体、碰撞、动作与逐帧更新 | [Lagoon.kt](app/src/main/java/studio/mote/life/ui/habitat/components/Lagoon.kt) |
| 单元测试 | [app/src/test](app/src/test) |

小鳐、珊瑚和光粒模型已随 [assets](app/src/main/assets) 提交，构建无需另装建模工具。要调整造型，可用 Python 3.11、NumPy 和 Pillow 运行 [art/make_mote.py](art/make_mote.py) 与 [art/make_reef.py](art/make_reef.py)。若修改节点名或轴心，同时检查 Lagoon 中的绑定和碰撞范围。

## 版本记录与创作工具

- **1.3** 增加主动邀请，观察人如何回应，记住下一次值得再试的游法。保留旧版存档与动作记忆。
- **1.2** 实时学习动作，支持收手后续游、自由巡游迁移、单独忘记动作及离线对照实验。兼容已有餐数与回访记录。
- **1.1** 增加可退出的动作感应，按相对距离、速度、侧倾和手掌位置回应，沿用原有存档。
- **1.0** 实现自主巡游、觅食、可逆的地点偏好、本地记忆和独立观察手记。

开发中使用 OpenAI Codex（GPT-6）辅助交互设计、Kotlin 编程、原创程序化建模、测试和文档整理，使用 PICO CLI 进行项目创建、部署与模拟器采集。运行时不依赖语言模型。
