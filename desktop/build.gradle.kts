import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

val appVersionName = (project.findProperty("versionName") as String?)?.takeIf { it.isNotBlank() } ?: "1.0.0"
val isInstallerMode = (project.findProperty("installerMode") as String?)?.equals("true", ignoreCase = true) == true

// jpackage requires strictly MAJOR.MINOR.PATCH numeric versions (e.g. 1.0.2),
// while DesktopBuildInfo.VERSION_NAME preserves 4-part micro-patches (e.g. 1.0.2.1).
val packageVersionNormalized: String = run {
    val clean = appVersionName.trim().trimStart('v', 'V').substringBefore('-').substringBefore('+')
    val parts = clean.split('.').mapNotNull { it.toIntOrNull() }
    val maj = parts.getOrElse(0) { 1 }.coerceAtLeast(1)
    val min = parts.getOrElse(1) { 0 }.coerceAtLeast(0)
    val pat = parts.getOrElse(2) { 0 }.coerceAtLeast(0)
    "$maj.$min.$pat"
}

abstract class GenerateDesktopBuildInfoTask : DefaultTask() {
    @get:Input
    abstract val versionName: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val pkgDir = outputDir.get().asFile.resolve("com/offpolice/webradiobot/desktop")
        pkgDir.mkdirs()
        pkgDir.resolve("DesktopBuildInfo.kt").writeText(
            """
            package com.offpolice.webradiobot.desktop

            object DesktopBuildInfo {
                const val VERSION_NAME = "${versionName.get()}"
            }
            """.trimIndent() + "\n"
        )
    }
}

val generateDesktopBuildInfo = tasks.register<GenerateDesktopBuildInfoTask>("generateDesktopBuildInfo") {
    versionName.set(appVersionName)
    outputDir.set(layout.buildDirectory.dir("generated/source/buildInfo"))
}

sourceSets.named("main") {
    java.srcDir(generateDesktopBuildInfo.flatMap { it.outputDir })
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.okhttp)
    implementation(libs.moshi.kotlin)
    implementation(libs.jlayer)
    implementation(libs.vlcj)
}

tasks.register<JavaExec>("runInstaller") {
    group = "application"
    description = "Runs the branded WebRadioBot Desktop Installer UI (with MANGORADIO live player)"
    dependsOn(tasks.named("classes"))
    classpath = sourceSets.named("main").get().runtimeClasspath
    mainClass.set("com.offpolice.webradiobot.desktop.installer.InstallerMainKt")
}

compose.desktop {
    application {
        mainClass = if (isInstallerMode) {
            "com.offpolice.webradiobot.desktop.installer.InstallerMainKt"
        } else {
            "com.offpolice.webradiobot.desktop.MainKt"
        }

        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi, TargetFormat.Deb, TargetFormat.Dmg)
            packageName = if (isInstallerMode) "WebRadioBot Setup" else "WebRadioBot"
            packageVersion = packageVersionNormalized
            description = if (isInstallerMode) {
                "WebRadioBot Desktop Branded Setup Wizard"
            } else {
                "WebRadioBot — Internet Radio Player"
            }
            vendor = "OFFpolice"
            copyright = "© 2026 OFFpolice"
            modules("java.desktop", "java.logging", "java.naming", "java.management", "jdk.unsupported", "jdk.crypto.ec")

            windows {
                iconFile.set(project.file("src/main/resources/app_icon.ico"))
                menu = true
                menuGroup = "WebRadioBot"
                shortcut = !isInstallerMode
                perUserInstall = true
                upgradeUuid = if (isInstallerMode) {
                    "c7f1d940-9a3b-4c28-8e42-7d5a1b6e2f90"
                } else {
                    "b8e7b194-4d62-4e85-9a21-6c5f2c4e9d10"
                }
            }

            linux {
                iconFile.set(project.file("src/main/resources/app_icon.png"))
            }

            macOS {
                bundleID = if (isInstallerMode) {
                    "com.offpolice.webradiobot.desktop.installer"
                } else {
                    "com.offpolice.webradiobot.desktop"
                }
            }
        }
    }
}
