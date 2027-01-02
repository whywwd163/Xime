# 曦码 Xime 中英文键盘布局包

只覆盖中文 26 键（`qwerty`）与英文 26 键（`qwerty_en`）的键盘布局；不修改数字面板、T9 九键及主题配色。

## 文件

- `xime-zh-en.xly`：可直接导入原版 Xime 的布局包（zip 容器）
  - `xime.custom.yaml`：只含 `metadata`、`keyboard.key.qwerty`、`keyboard.qwerty`、`keyboard.qwerty_en`
  - `themes/xime_enter.svg`：回车键图标（原版通过文件路径加载自定义键面图标）
- `xime-zh-en.yaml`：包内 `xime.custom.yaml` 的源文件
- `xime_enter.svg`：回车图标的源文件

## 导入方式

1. 将 `xime-zh-en.xly` 发送到手机。
2. 在 Xime 中打开：设置 → 方案与词库 → 输入方案 → 点击当前方案包卡片进入「方案包」页 → 右上角 `+` → 从文件选择，选中 `xime-zh-en.xly`（也可从 设置 → 扩展 → 扩展商店 → 本地管理进入同一页面）。
3. 提示导入成功后，按提示重新部署或重启输入法，中英文键盘即使用该布局。

导入会覆盖写入应用私有目录 `files/rime/xime.custom.yaml` 和 `files/rime/themes/xime_enter.svg`；覆盖安装/升级 Xime 不会清除该目录，因此已导入的布局会继续生效。

修改后重新打包（仓库根目录 PowerShell）：

```powershell
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$src = 'docs/layout_packages'
$out = Join-Path $src 'xime-zh-en.xly'
Remove-Item $out -ErrorAction SilentlyContinue
$fs = [IO.File]::Open($out, 'Create')
$zip = New-Object System.IO.Compression.ZipArchive($fs, [System.IO.Compression.ZipArchiveMode]::Create)
@(
  @{ Name = 'xime.custom.yaml'; Path = (Join-Path $src 'xime-zh-en.yaml') },
  @{ Name = 'themes/xime_enter.svg'; Path = (Join-Path $src 'xime_enter.svg') }
) | ForEach-Object {
  $entry = $zip.CreateEntry($_.Name, [System.IO.Compression.CompressionLevel]::Optimal)
  $es = $entry.Open()
  $bytes = [IO.File]::ReadAllBytes($_.Path)
  $es.Write($bytes, 0, $bytes.Length)
  $es.Dispose()
}
$zip.Dispose()
$fs.Dispose()
```

## 原版兼容处理

原版（含 3.8.1 与 main）不支持 `font_scale`，且键面图标不走 `keyboard_return` 这类内置图标名，因此包内做了等价替换：

- 中英文 `j` 上滑：`{ label: "✻", value: "*" }`，显示较大的形似字符 `✻`，实际仍上屏 `*`。
- 中文 `m` 上滑：恢复普通 `、`（默认资产中的 `font_scale` 仅自用分支支持）。
- 回车键：`icon: "themes/xime_enter.svg"`，由包内资源提供图标。
- 仅用 `keyboard.key.qwerty` 覆盖 `spacing_x: 2.6`、`spacing_y: 2.6`、`corner_radius: 4`，不影响数字面板/T9。

## 本地词库前缀联想验证结论

不能通过布局包或方案包实现，原因：

- `.xly` 导入白名单只有根级 `xime.custom.yaml` 与 `themes/`、`fonts/`、`sounds/`，`lua/` 或插件会被丢弃。
- Rime 方案包虽然可带 `lua/` 并以 `xime.custom.yaml` 作为用户数据覆盖，但 Rime Lua 只在有组合输入时运行，无法在空组合态读取宿主上屏上下文并持续向候选栏注入本地词库前缀联想。
- 自用分支的联想由宿主 `PredictionManager`/`LocalAssociationEngine` 在空组合态基于上屏文本与本地词典/用户词库实现，属于应用代码。
- 原版 3.8.1 没有该能力；上游 main 自 `f16106f9` 起内置了宿主侧的「本地词库联想」（最新 `c723bb16`；设置 → 智能联想 → 启用智能联想并把联想来源选为「本地词库」），但其按末字分桶，与自用分支的最长后缀前缀匹配语义不同。

扩展商店也无法补足，因为商店实际只有「方案 / 模型 / 插件 / 布局」四类：

- **插件**：唯一能修改候选栏的 `candidate_transform` 只在按键路径同步调用，请求只有当前编码、preedit 和 Rime 候选，不包含已上屏文本；且 ascii 模式、T9、空结果会直接跳过。联想候选由宿主 `PredictionManager` 单独写入 `associationCandidates`，插件没有写入接口。`events` 只能接收（还会合并丢弃的）输入事件，不能回写候选；`host` API 也没有读取当前输入框文本、本地词典或用户词库的能力。`panel` 只是独立工具面板，不是候选栏。
- **模型**：商店里的预测模型只有 `predictive-text-small/base` 两个 ONNX 神经网络，由宿主按上下文生成续写，不能读取设备上的 Rime 词典/用户词库，也不是按后缀查词；商店没有本地词库联想模型。
- **方案**：Rime Lua 只在组合输入期间运行，读不到宿主输入框光标前文本，也无法在空组合态向宿主联想栏注入候选。

因此本包只负责中英文键盘布局；本地词库前缀联想需使用自用分支 APK，或等上游内置联想满足需求时在设置中开启。
