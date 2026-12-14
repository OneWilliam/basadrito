import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.storytale)
}

kotlin {
    // El plugin de Storytale añade .dependsOn() manuales para sus source sets
    // *Stories, lo que cancela el template jerárquico automático de KMP.
    // Se re-aplica explícitamente para que iosMain/jsMain/etc. queden cableados.
    applyDefaultHierarchyTemplate()

    listOf(
            iosArm64(),
            iosSimulatorArm64(),
        )
        .forEach { iosTarget ->
            iosTarget.binaries.framework {
                baseName = "Shared"
                isStatic = true
            }
        }

    jvm()

    js {
        browser()
        binaries.executable()
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
        binaries.executable()
    }

    android {
        namespace = "org.basadrito.app.app.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
        androidResources {
            enable = true
        }
        withHostTest {
            isIncludeAndroidResources = true
        }
        withDeviceTestBuilder {
            sourceSetTreeName = "test"
        }
            .configure {
                instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            }
    }

    sourceSets {
        iosMain.dependencies {
            implementation(project(":core:data"))
            implementation(project(":core:database"))
        }
        androidMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.compose.uiTooling)
            // Render 3D del avatar con Filament (solo Android; el resto usa la mascota 2D).
            implementation(libs.sceneview.compose)
        }
        jvmMain.dependencies {
            // Mismo render 3D que Android también en escritorio (Filament KMP, JDK 21+).
            implementation(libs.sceneview.compose)
        }
        commonMain.dependencies {
            implementation(project(":core:domain"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.androidx.navigation3.ui)
            implementation(libs.androidx.lifecycle.viewmodelNavigation3)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        jvmTest.dependencies { runtimeOnly(compose.desktop.currentOs) }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        jsMain.dependencies {
            implementation(libs.wrappers.browser)
        }
        // La galería desktop necesita la nativa de Skiko del sistema actual,
        // igual que el desktopApp; sin ella jvmStoriesRun no puede abrir ventana.
        getByName("jvmStories").apply {
            dependencies {
                implementation(compose.desktop.currentOs)
            }
            // El plugin reemplaza los srcDirs de esta compilación por los suyos
            // (solo el Main generado); re-agregamos el nuestro para GalleryWindow.
            kotlin.srcDir("src/jvmStories/kotlin")
        }
    }
}

// Galería propia: canvas completo, código colapsado y parámetros a un lado.
// Corre la misma compilación de stories pero con nuestro Main (GalleryWindow).
tasks.register("jvmGalleryRun", JavaExec::class) {
    group = "storytale"
    description = "Abre la galería propia de Basadrito (canvas completo)"
    mainClass = "org.basadrito.app.gallery.GalleryWindowKt"
    val storiesCompilation = kotlin.jvm().compilations.named("Stories")
    dependsOn(storiesCompilation.map { it.compileTaskProvider })
    classpath = files(storiesCompilation.map { it.output.allOutputs + it.runtimeDependencyFiles })
    doFirst { println("GALLERY CLASSPATH: " + classpath.asPath) }
}

dependencies {
    androidRuntimeClasspath(libs.compose.uiTooling)
}
