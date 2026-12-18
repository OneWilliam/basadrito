import java.io.File
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":app:shared"))
    // Reutiliza el registro académico sin incorporar Netty ni arrancar Ktor.
    implementation(project(":server")) { isTransitive = false }
    implementation(libs.mcp.sdk)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.sqlite.bundled)
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:database"))

    implementation(compose.desktop.currentOs)
    implementation(libs.compose.material3)
    implementation("org.jetbrains.runtime:jbr-api:1.9.0")
    implementation(libs.kotlinx.coroutinesSwing)
    implementation(libs.kotlinx.serialization.json)
    implementation("org.json:json:20240303")
    implementation(libs.okhttp)
    implementation(libs.log4k)

    implementation(libs.compose.uiToolingPreview)
    testImplementation(kotlin("test"))
}

if (System.getProperty("os.name").startsWith("Windows") &&
    System.getProperty("os.arch") in listOf("amd64", "x86_64")
) {
    // Filament brings every desktop runtime transitively. This image only runs on Windows x64.
    configurations.named("runtimeClasspath") {
        val unusedRuntimes = listOf("linux-arm64", "linux-x64", "macos-arm64", "windows-arm64")
        unusedRuntimes.forEach { platform ->
            exclude(group = "io.github.erkko68.filament", module = "filament-jni-runtime-$platform")
        }
    }
}

// Native caption buttons over client content require JBR, not just the jbr-api dependency.
val desktopRuntime = javaToolchains.launcherFor {
    languageVersion = JavaLanguageVersion.of(25)
    vendor = JvmVendorSpec.JETBRAINS
}

/**
 * jpackage viene con los JDK completos, pero el JBR que trae Android Studio no lo incluye. Se
 * acepta un JDK explícito (BASADRITO_JDK o -Pbasadrito.jdkHome) y, si no, se busca uno con jpackage
 * en los JDK que Gradle ya provisionó. En CI el JBR de setup-java lo trae.
 */
val jdkEmpaquetado: String = run {
    fun tieneJpackage(dir: File) =
        File(dir, "bin/jpackage.exe").exists() || File(dir, "bin/jpackage").exists()
    val explicito =
        providers.environmentVariable("BASADRITO_JDK").orNull
            ?: providers.gradleProperty("basadrito.jdkHome").orNull
    if (explicito != null) {
        val dir = file(explicito)
        require(tieneJpackage(dir)) { "El JDK indicado no trae jpackage: $dir" }
        return@run dir.absolutePath
    }
    val toolchain = desktopRuntime.get().metadata.installationPath.asFile
    if (tieneJpackage(toolchain)) return@run toolchain.absolutePath
    val cacheJdks =
        File(
            System.getenv("GRADLE_USER_HOME")
                ?: File(System.getProperty("user.home"), ".gradle").absolutePath,
            "jdks",
        )
    // El runtime debe poder cargar el bytecode de Java 25: se exige versión 25 y jpackage.
    fun esVeinticinco(dir: File): Boolean {
        val release = File(dir, "release")
        if (!release.isFile) return false
        val linea = release.readLines().firstOrNull { it.startsWith("JAVA_VERSION=") } ?: return false
        val version = linea.substringAfter('=').trim('"').substringBefore('.')
        return version.toIntOrNull() == 25
    }
    val provisionado =
        cacheJdks.listFiles()?.filter { tieneJpackage(it) && esVeinticinco(it) }
            ?.maxByOrNull { it.lastModified() }
    requireNotNull(provisionado) {
        "No hay un JDK con jpackage. Define BASADRITO_JDK o instala un JDK 17+ completo."
    }
    provisionado.absolutePath
}

compose.desktop {
    application {
        javaHome = jdkEmpaquetado
        mainClass = "org.basadrito.app.MainKt"
        jvmArgs += listOf(
            "--enable-native-access=ALL-UNNAMED",
            // Escritorio: SerialGC evita hilos/estructuras de GC de servidor y los ratios
            // devuelven el heap comprometido tras picos grandes (imágenes, curso, búsqueda).
            "-XX:+UseSerialGC",
            "-XX:MinHeapFreeRatio=10",
            "-XX:MaxHeapFreeRatio=25",
            "-XX:ReservedCodeCacheSize=128m",
        )

        nativeDistributions {
            modules("jdk.httpserver")
            // En Windows el instalador oficial lo produce Velopack desde release.yml
            // (Basadrito-Windows-x64-Setup.exe, con actualizaciones). Aquí solo quedan los
            // formatos nativos de macOS/Linux.
            targetFormats(TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "Basadrito"
            packageVersion =
                providers
                    .gradleProperty("basadrito.version")
                    .orElse("1.0.0")
                    .get()
                    .substringBefore('-')
            description = "Basadrito: tu aula virtual UNJBG en el escritorio"
            copyright = "© 2026 Basadrito"
            vendor = "Basadrito"
            windows {
                iconFile.set(project.file("packaging/basadrito.ico"))
                menuGroup = "Basadrito"
                // Estable entre versiones: permite actualizar la instalación sin duplicarla.
                upgradeUuid = "65B12EC2-A3EB-4846-80CE-85C4B14C149A"
                // Instalación por usuario: no requiere administrador.
                perUserInstall = true
                shortcut = true
                dirChooser = true
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "512m"
    javaLauncher.set(desktopRuntime)
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}
