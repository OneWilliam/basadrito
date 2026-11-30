import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":app:shared"))
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:database"))

    implementation(compose.desktop.currentOs)
    implementation(libs.compose.material3)
    implementation("org.jetbrains.runtime:jbr-api:1.9.0")
    // HotSwan instrumenta app:shared en compilación; sin el runtime aquí, "run"
    // aborta en Interpreter.dispatch antes de componer.
    implementation(libs.hotswan.runtime)
    implementation(libs.kotlinx.coroutinesSwing)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.log4k)

    implementation(libs.compose.uiToolingPreview)
    testImplementation(kotlin("test"))
}

// Native caption buttons over client content require JBR, not just the jbr-api dependency.
val desktopRuntime = javaToolchains.launcherFor {
    languageVersion = JavaLanguageVersion.of(25)
    vendor = JvmVendorSpec.JETBRAINS
}

compose.desktop {
    application {
        javaHome = desktopRuntime.get().metadata.installationPath.asFile.absolutePath
        mainClass = "org.basadrito.app.MainKt"
        jvmArgs += listOf("--enable-native-access=ALL-UNNAMED")

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "org.basadrito.app"
            packageVersion = "1.0.0"
        }
    }
}

tasks.withType<Test>().configureEach {
    javaLauncher.set(desktopRuntime)
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}
