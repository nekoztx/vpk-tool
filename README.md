# VPK 合并工具（VPK Tool）为steam vpk文件提供的一键解包组包软件
注意：软件内容全部由deepseek构建

> Valve VPK 封包 / 解包 / 预览编辑工具 —— 基于小米官方开源组件库 **Miuix**（Kotlin + Compose Multiplatform）构建的正宗 MIUI 风格桌面应用。

![Version](https://img.shields.io/badge/version-5.6.0-blue)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4.10-7F52FF)
![Compose](https://img.shields.io/badge/Compose_Multiplatform-1.11.1-4285F4)
![Miuix](https://img.shields.io/badge/Miuix-0.9.3-3482FF)
![Platform](https://img.shields.io/badge/Platform-Windows-yellow)

## 功能特性

- **📦 封包**：将文件夹异步扫描预览并递归打包为标准 VPK（版本 1，Valve 标准目录树排序）；支持过滤 `Thumbs.db` / `.DS_Store` / `.git`、可选 `UTF-8` / `GBK` 路径编码、点文件（如 `.gitignore`）与封包后自动预览
- **📂 解包与浏览**：支持拖入或打开 `.vpk` / 多分卷 `_dir.vpk`，自动解压至缓存目录并识别中文路径（`UTF-8` / `GBK`）；提供面包屑导航、全包搜索、类型过滤（全部/文本/音频/图片/模型材质/已修改）、按名称/大小/类型排序及文件夹整目录提取
- **✏️ 预览与编辑**：双击文本文件在独立编辑器中预览编辑（支持等宽字体、字号调节、`Ctrl+F` 查找高亮、手动切换编码与 `UTF-8 BOM` 保留、`Ctrl+S` 保存与未保存退出确认）；双击图片（PNG/JPG/BMP/GIF/WebP）内置缩放预览；其余二进制文件用系统默认程序打开
- **🔄 同步写回与包编辑**：支持缓存差异自动比对与角标提示、包内新增/替换/移除文件、全包 `CRC32` 完整性校验、写回原文件或「另存为新 VPK」
- **🎨 正宗 Miuix 桌面界面**：采用小米开源组件库 Miuix（`ThemeController` 支持跟随系统 / 浅色 / 深色模式切换、原生矢量图标与 `OverlayDialog`、`Snackbar` 提示、最近打开历史与配置持久化）

## 截图

（在此添加应用截图）

## 技术栈

| 组件 | 版本 |
|---|---|
| Kotlin | 2.4.10 |
| Compose Multiplatform | 1.11.1 |
| [Miuix](https://github.com/compose-miuix-ui/miuix) | 0.9.3（miuix-ui / miuix-preference / miuix-icons）|
| Gradle | 8.14+ |
| JDK | 21 |

## 构建

```bash
# 环境要求：JDK 21、Gradle 8.14+（或使用 gradle wrapper）
# 注意：项目构建路径不能含中文（jlink 限制）

set JAVA_HOME=C:\path\to\jdk-21

gradle run                  # 开发运行
gradle runTest              # 核心库回环测试（封包→读取→解压→修改→写回→验证）
gradle createDistributable  # 生成免安装发行版（build/compose/binaries/main/app）
gradle packageExe           # 生成 exe 安装程序（自动下载 WiX，build/compose/binaries/main/exe）
```

## 使用

- **免安装**：`build/compose/binaries/main/app/VPK合并工具/` 整个目录复制到任意位置，双击 `VPK合并工具.exe`
- **安装**：运行 `packageExe` 生成的 `VPK合并工具-5.6.0.exe`
- 支持直接将 `.vpk` 文件或待封包文件夹拖入窗口；打开 `.vpk` 后自动解压到缓存：`%LOCALAPPDATA%\VPKTool\cache\`
- 面包屑与树形导航 + 搜索筛选；双击文本/图片即可内置预览编辑，双击二进制文件用系统程序打开
- 缓存修改或新增文件会自动标出，点「同步修改回 VPK」即可写回或「另存为 VPK」

## 项目结构

```
src/main/kotlin/vpktool/
├── Main.kt            # 程序入口（窗口、自定义图标、系统拖放支持）
├── App.kt             # Miuix ThemeController + 主界面 + 导航 + 原生对话框
├── State.kt           # 应用状态（Compose 状态驱动 + 筛选/排序/变更追踪）
├── SettingsStore.kt   # 本地配置与最近打开历史持久化
├── Components.kt      # 共用组件（矢量图标块、过滤胶囊、路径配置行、原生弹窗）
├── ExtractPage.kt     # 解包页（文件浏览、搜索筛选、CRC32校验、增删替换、同步写回）
├── PackPage.kt        # 封包页（异步扫描、列表预览、编码与过滤选项）
├── PreviewWindow.kt   # 独立预览/编辑窗口（文本查找/改编码 + 图片缩放预览）
├── VpkFormat.kt       # VPK 格式核心库（读/写/重建/CRC32/路径及文本编码检测）
└── TestMain.kt        # 核心库回环测试入口
```

## 兼容性验证

- 核心库与 C# 参考实现（WinForms 版）交叉验证：封包产物 CRC 完全一致
- 目录树结构遵循 Valve 官方格式（扩展名 → 目录 → 文件名 升序，18 字节目录条目，`0x7FFF` 内嵌归档，空格表示无扩展名/根目录）
- 生成的 VPK 经 GCFScape 同款引擎 HLLib 2.4.6 实测可正常打开

## 许可证

[MIT](LICENSE)

## 致谢

- [Miuix](https://github.com/compose-miuix-ui/miuix) —— 小米官方开源 UI 组件库
- [ValveResourceFormat](https://github.com/ValveResourceFormat/ValvePak) / HLLib —— VPK 格式参考
-
## 结语
- 只有这一段是人写的喵，点点star支持一下喵 
