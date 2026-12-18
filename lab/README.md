# 偏心 · 桌面动作实验室

用支持 WebGL 的浏览器打开 `实时教小鳐.html`，可离线体验。鼠标或触摸模拟手掌，滑块模拟距离和歪头。页面不调用相机，无需头显。

1. 按住水面，在中央连续画几圈，在移动中松开，观察小鳐是否接着游。右上角统计有效的学习更新次数。小鳐睡着时，轻点水面叫醒它。
2. 点「对比游法」，切换「自由巡游」和「相同手势」，分别比较 10 秒巡游和 1 秒水平移动。黄虚线代表初见，绿实线代表现在。图中显示位置差异最大的方向。对比只使用副本，不会训练当前的小鳐。
3. 「姿态回正」把距离和歪头恢复到 1.36 米和 0°，保留已学动作。要清空动作记忆，点「忘记动作」并再次确认。

浏览器仅在本地保存学习次数和 64 个权重，不保存动作轨迹，也不与头显同步。浏览器禁止本地存储时，学习结果只在本次打开期间有效。

## 从源码重新构建

准备 JDK、Kotlin 2.1.20 命令行编译器和 Node.js，确保 `kotlinc-js.bat` 和 `node` 在 PATH 中。在包含 `app` 和 `lab` 的仓库根目录打开 PowerShell。首次运行会从 Maven Central 下载同版 Kotlin/JS 标准库。已有该文件时，可直接将 `$stdlib` 指向本机的 `.klib`。

```powershell
$out = Join-Path (Get-Location).Path 'build\lab'
New-Item -ItemType Directory -Force -Path "$out\klib", "$out\js" | Out-Null
$stdlib = "$out\kotlin-stdlib-js-2.1.20.klib"
if (-not (Test-Path -LiteralPath $stdlib)) {
    Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib-js/2.1.20/kotlin-stdlib-js-2.1.20.klib' -OutFile $stdlib
}

$domain = 'app/src/main/java/studio/mote/life/domain'
$sources = @(
    "$domain/model/Life.kt"
    "$domain/model/Encounter.kt"
    "$domain/model/MotionLearner.kt"
    "$domain/usecase/LifeUseCase.kt"
    'lab/BrowserMemory.kt'
    'lab/Browser.kt'
)
kotlinc-js.bat -Xir-produce-klib-file -libraries $stdlib `
    -ir-output-dir "$out\klib" -ir-output-name swimmer @sources
if ($LASTEXITCODE -ne 0) { throw 'Kotlin 源码编译失败' }

kotlinc-js.bat -Xir-produce-js -Xir-dce -module-kind plain `
    "-Xinclude=$out\klib\swimmer.klib" -libraries $stdlib `
    -ir-output-dir "$out\js" -ir-output-name swimmer
if ($LASTEXITCODE -ne 0) { throw 'JavaScript 生成失败' }

node lab/bundle.cjs "$out\js\swimmer.js" "$out\实时教小鳐.html"
```

浏览器版用 [BrowserMemory.kt](BrowserMemory.kt) 提供 `SkillMemory`，编译时跳过依赖 Java 的 `model/SkillMemory.kt`。保留模块名 `swimmer`，页面通过 `swimmer.Swim` 调用共用行为代码。打包脚本将脚本和 `app/src/main/assets/mote.glb` 嵌入 `build/lab/实时教小鳐.html`，分发时只需复制这个文件。
