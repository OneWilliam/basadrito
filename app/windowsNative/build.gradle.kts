plugins {
    alias(libs.plugins.kotlinMultiplatform)
}

kotlin {
    mingwX64 {
        binaries.sharedLib {
            baseName = "basadrito_core"
        }
    }

    sourceSets {
        mingwX64Main.dependencies {
            implementation(project(":core:data"))
            implementation(project(":core:domain"))
            implementation(libs.kotlinx.serialization.json)
        }
    }
}
