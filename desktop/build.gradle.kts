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

compose.desktop {
    application {
        mainClass = "com.offpolice.webradiobot.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi, TargetFormat.Deb, TargetFormat.Dmg)
            packageName = "WebRadioBot"
            packageVersion = appVersionName
            description = "WebRadioBot — Internet Radio Player"
            vendor = "OFFpolice"
            copyright = "© 2026 OFFpolice"
            modules("java.desktop", "java.logging", "java.naming", "jdk.unsupported")

            windows {
                iconFile.set(project.file("src/main/resources/app_icon.ico"))
                menu = true
                menuGroup = "WebRadioBot"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "b8e7b194-4d62-4e85-9a21-6c5f2c4e9d10"
            }

            linux {
                iconFile.set(project.file("src/main/resources/app_icon.png"))
            }

            macOS {
                bundleID = "com.offpolice.webradiobot.desktop"
            }
        }
    }
}
