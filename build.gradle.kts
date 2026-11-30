import com.diffplug.gradle.spotless.SpotlessExtension
import org.gradle.api.tasks.testing.Test

plugins {
    // this is necessary to avoid the plugins to be loaded multiple times
    // in each subproject's classloader
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidMultiplatformLibrary) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.ktor) apply false
    alias(libs.plugins.hotswanCompiler) apply false
    // Spotless sí se aplica en la raíz: además de configurar a los módulos,
    // formatea los scripts Gradle de la raíz (build y settings).
    alias(libs.plugins.spotless)
}

// ---------------------------------------------------------------------------
// Formato: Spotless + ktfmt con el estilo oficial de Kotlin (kotlinlang).
// Se eligió kotlinlangStyle porque el repositorio ya usa 4 espacios y 100
// columnas y `gradle.properties` declara `kotlin.code.style=official`; así el
// formato coincide con la convención de Kotlin y no con la de Google.
// Se configura una sola vez aquí y se replica en cada subproyecto, de modo que
// un módulo nuevo queda cubierto sin tocar su build.gradle.kts.
// ---------------------------------------------------------------------------
val ktfmtVersion = libs.versions.ktfmt.get()
val formatoKotlin: SpotlessExtension.() -> Unit = {
    kotlin {
        target("src/**/*.kt")
        targetExclude("**/build/**", "**/*.generated.kt")
        ktfmt(ktfmtVersion).kotlinlangStyle()
    }
    kotlinGradle {
        target("*.gradle.kts")
        ktfmt(ktfmtVersion).kotlinlangStyle()
    }
}

spotless.apply(formatoKotlin)

tasks.matching { it.name == "check" }.configureEach { dependsOn("spotlessCheck") }

subprojects {
    apply(plugin = "com.diffplug.spotless")
    extensions.configure<SpotlessExtension> { formatoKotlin() }
    // `check` pasa a incluir el formato sin quitar ninguna dependencia previa.
    tasks.matching { it.name == "check" }.configureEach { dependsOn("spotlessCheck") }
    // Tercer consumidor de memoria: los tests corren en su propio proceso y no
    // heredaban límite (el pico real es Gradle + Kotlin + tests).
    tasks.withType<Test>().configureEach {
        maxHeapSize = "768m"
        maxParallelForks = 1
    }
}
