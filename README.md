# VPK 合并工具（VPK Tool）为steam vpk文件提供的一键解包组包软件
注意：软件内容全部由deepseek构建

> Valve VPK 封包 / 解包 / 预览编辑工具 —— 基于小米官方开源组件库 **Miuix**（Kotlin + Compose Multiplatform）构建的正宗 MIUI 风格桌面应用。

![Version](https://img.shields.io/badge/version-5.5.0-blue)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4.10-7F52FF)
![Compose](https://img.shields.io/badge/Compose_Multiplatform-1.11.1-4285F4)
![Miuix](https://img.shields.io/badge/Miuix-0.9.3-3482FF)
![Platform](https://img.shields.io/badge/Platform-Windows-yellow)

## 功能特性

- **📦 封包**：把一个文件夹递归打包为单个 VPK（版本 1，Valve 标准目录树排序），兼容 GCFScape 与所有主流工具
- **📂 解包浏览**：打开 .vpk 后自动解压到缓存目录，文件夹导航浏览（像资源管理器），支持 VPK 版本 1 / 2，多分卷（`_dir.vpk` + `_NNN.vpk`）自动关联
- **✏️ 预览编辑**：双击文本文件在独立窗口预览编辑，**自动识别编码（UTF-8 / GBK / Latin1），中文不乱码**，保存保持原编码写回（游戏不会读乱码）；二进制文件（图片等）用系统默认程序打开
- **🔄 同步写回**：缓存中编辑过的文件一键写回 VPK（自动比对差异，只写回真正修改的文件，重建时保持其余文件无损）
- **🎨 正宗 MIUI 界面**：使用小米官方开源组件库 Miuix，圆角卡片、分组设置行、蓝色主色调、原生动画与字体渲染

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
- **安装**：运行 `packageExe` 生成的 `VPK合并工具-5.5.0.exe`
- 打开 .vpk 后自动解压到缓存：`%LOCALAPPDATA%\VPKTool\cache\`
- 树形浏览 + 文件夹导航；双击文本文件预览编辑；双击二进制文件用系统程序打开
- 缓存里改过的文件，点「同步修改回 VPK」一键写回

## 项目结构

```
src/main/kotlin/vpktool/
├── Main.kt            # 程序入口（窗口）
├── App.kt             # Miuix 主题 + 主界面 + 导航 + 对话框
├── State.kt           # 应用状态（Compose 状态驱动）
├── Components.kt      # 共用组件（图标块/设置行/小节标题/确认对话框）
├── ExtractPage.kt     # 解包页（文件操作/树形浏览/同步写回）
├── PackPage.kt        # 封包页
├── PreviewWindow.kt   # 文本预览/编辑独立窗口
├── VpkFormat.kt       # VPK 格式核心库（读/写/重建/CRC32/编码检测）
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
