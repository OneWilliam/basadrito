plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.ktor)
}

group = "org.basadrito.app"

version = "1.0.0"

application {
    mainClass = "org.basadrito.app.ApplicationKt"
}

dependencies {
    implementation(libs.logback)
    implementation(libs.ktor.serverCore)
    implementation(libs.ktor.serverNetty)
    implementation(libs.mcp.sdk)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.sqlite.bundled)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:database"))
    testImplementation(libs.ktor.serverTestHost)
    testImplementation(libs.kotlin.testJunit)
}

/**
 * Servidor MCP académico sobre stdio. Es un entry point aparte del servidor Ktor: no abre puertos y
 * habla JSON-RPC por la entrada/salida estándar del proceso. La salida estándar queda reservada al
 * protocolo, por eso se envía el log a stderr.
 */
tasks.register<JavaExec>("runMcpStdio") {
    group = "application"
    description = "Ejecuta el servidor MCP académico de solo lectura sobre stdio."
    mainClass.set("org.basadrito.app.mcp.StdioMainKt")
    classpath = sourceSets["main"].runtimeClasspath
    systemProperty(
        "logback.configurationFile",
        layout.projectDirectory.file("src/main/resources/logback-mcp.xml").asFile.absolutePath,
    )
    // JavaExec usa una entrada vacía por defecto; el transporte stdio necesita la real.
    doFirst { standardInput = System.`in` }
}
