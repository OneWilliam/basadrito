package org.basadrito.app.mcp

import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper
import io.modelcontextprotocol.server.McpServer
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider
import io.modelcontextprotocol.spec.McpSchema
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import kotlin.system.exitProcess
import tools.jackson.databind.json.JsonMapper

/**
 * Entry point del servidor MCP por stdio: JSON-RPC por stdin/stdout, sin puerto ni exposición de
 * red. El registro de herramientas vive en [McpTools] y no depende de este transporte; aquí solo se
 * monta sobre [StdioServerTransportProvider].
 */
fun main() {
    val closed = CountDownLatch(1)
    val transport =
        StdioServerTransportProvider(
            JacksonMcpJsonMapper(JsonMapper.builder().build()),
            EofInputStream(System.`in`, closed),
            System.out,
        )
    val store = AcademicLocalStore.open()
    try {
        McpServer.sync(transport)
            .serverInfo(McpTools.SERVER_NAME, McpTools.SERVER_VERSION)
            .instructions(McpTools.INSTRUCTIONS)
            .capabilities(McpSchema.ServerCapabilities.builder().tools(false).build())
            .tools(McpTools(store).specifications())
            .build()
        // El transporte mantiene hilos no daemon; se cierra cuando el cliente cierra stdin.
        closed.await()
        Thread.sleep(SHUTDOWN_GRACE_MILLIS)
    } catch (error: Throwable) {
        System.err.println("basadrito-mcp: " + (error.message ?: error::class.simpleName))
        runCatching { store.close() }
        exitProcess(1)
    }
    runCatching { store.close() }
    exitProcess(0)
}

private const val SHUTDOWN_GRACE_MILLIS = 150L

/** Delata el cierre de la entrada estándar, que es la señal de fin de sesión MCP. */
private class EofInputStream(private val source: InputStream, private val closed: CountDownLatch) :
    InputStream() {
    override fun read(): Int = source.read().also { if (it == -1) closed.countDown() }

    override fun read(bytes: ByteArray, offset: Int, length: Int): Int =
        source.read(bytes, offset, length).also { if (it == -1) closed.countDown() }

    override fun available(): Int = source.available()
}
