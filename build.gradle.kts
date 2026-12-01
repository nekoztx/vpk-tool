import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.4.10"
    kotlin("plugin.compose") version "2.4.10"
    id("org.jetbrains.compose") version "1.11.1"
}

group = "vpk.tool"
version = "5.6.0"

repositories {
    mavenCentral()
    google()
    maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
}

dependencies {
    implementation(compose.desktop.currentOs)
    // Miuix（MIUI 风格组件库，与官方 example 同版本线）
    implementation("top.yukonga.miuix.kmp:miuix-ui:0.9.3")
    implementation("top.yukonga.miuix.kmp:miuix-preference:0.9.3")
    implementation("top.yukonga.miuix.kmp:miuix-icons:0.9.3")
    // 原生桌面互操作
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
}

kotlin {
    jvmToolchain(21)
}

compose.desktop {
    application {
        mainClass = "vpktool.MainKt"
        nativeDistributions {
            // Exe/Msi 需要 WiX 工具链（可选安装）；createDistributable 生成免安装目录不受影响
            targetFormats(TargetFormat.Exe)
            packageName = "VPK合并工具"
            packageVersion = "5.6.0"
            description = "Valve VPK 封包 / 解包 / 预览编辑工具（Miuix 风格）"
            vendor = "VPK Tool"
            windows {
                menuGroup = "VPK 工具"
                upgradeUuid = "6f2a9c3e-4b7d-4e8f-9a1c-2d3e4f5a6b7c"
            }
        }
    }
}

// 核心库测试入口：gradle runTest
tasks.register<JavaExec>("runTest") {
    group = "verification"
    mainClass = "vpktool.TestMainKt"
    classpath = sourceSets.main.get().runtimeClasspath
    standardInput = System.`in`
    isIgnoreExitValue = false
}
