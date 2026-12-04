plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    kotlin("plugin.serialization") version "2.0.21"
}
group = "app.soundclit"
version = "0.2.0"
repositories { google(); mavenCentral() }
dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    // JavaFX Media supplies native Windows audio decoding for SoundCloud progressive streams.
    implementation("org.openjfx:javafx-base:21.0.2:win")
    implementation("org.openjfx:javafx-graphics:21.0.2:win")
    implementation("org.openjfx:javafx-media:21.0.2:win")
}
compose.desktop {
    application {
        mainClass = "com.scd.desktop.MainKt"
        nativeDistributions {
            targetFormats(org.jetbrains.compose.desktop.application.dsl.TargetFormat.Exe)
            packageName = "SoundClit"
            packageVersion = "0.2.0"
            description = "SoundClit desktop music client"
            vendor = "SoundClit"
            windows { menuGroup = "SoundClit"; upgradeUuid = "9f7a9c4d-9d4b-4c1f-9e10-6a4b3c2d1e0f" }
        }
    }
}
kotlin { jvmToolchain(17) }
