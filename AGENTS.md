# 偏心 · Mote

- Android Spatial 项目，应用 ID 为 `studio.mote.life`。开发环境及启动命令见 [README](README.md)。在仓库根目录用 JDK 21 运行 `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug`。
- 运动和生理逻辑在 `app/src/main/java/studio/mote/life/domain`。推进时间用秒，位置用米，侧倾用度。修改学习逻辑时同步检查 [桌面实验](lab/README.md) 和读档测试。
- 保留主动进入、随时退出感应的操作。动作学习只存权重与更新次数，主动邀请只存游法参数、偏好分数和汇总计数。避免向日志或存档写入设备位姿或原始轨迹。
- 为旧存档提供合理的默认值。每次更新动作模型都要复查相反示范、静止、追踪中断、重启、忘记动作和自主巡游。
- 在有多个模拟器时明确传入目标设备序列号。区分合成轨迹测试、模拟器验证和真机体验。