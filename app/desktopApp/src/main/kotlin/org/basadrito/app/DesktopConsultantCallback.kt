package org.basadrito.app

import java.io.IOException
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Espera el callback OAuth en el loopback local (misma lógica que Android, reloj JVM). */
internal suspend fun <T> awaitCallback(socket: ServerSocket, parse: (String) -> T?): T? {
    val deadline = System.currentTimeMillis() + 180_000
    while (System.currentTimeMillis() < deadline) {
        currentCoroutineContext().ensureActive()
        val accepted = try { socket.accept() } catch (_: SocketTimeoutException) { continue }
        val result = try {
            accepted.use { client ->
                client.soTimeout = 1000
                callbackRequest(client, socket.localPort, parse)
            }
        } catch (_: IOException) {
            null
        }
        if (result != null) return result
    }
    return null
}

private fun <T> callbackRequest(client: Socket, port: Int, parse: (String) -> T?): T? {
    val reader = InputStreamReader(client.getInputStream(), Charsets.US_ASCII).buffered()
    val line = ChatGptOAuthProtocol.readLine(reader, 8192)?.split(' ') ?: return null
    if (line.size != 3 || line[0] != "GET" || line[2] !in setOf("HTTP/1.0", "HTTP/1.1")) return null
    var host: String? = null
    var ended = false
    repeat(32) {
        if (!ended) {
            val header = ChatGptOAuthProtocol.readLine(reader, 2048) ?: return null
            if (header.isEmpty()) ended = true
            else if (header.substringBefore(':').equals("Host", true)) {
                if (host != null) return null
                host = header.substringAfter(':').trim()
            }
        }
    }
    val result = if (ended && host == "127.0.0.1:$port") parse(line[1]) else null
    val status = if (result == null) "400 Bad Request" else "200 OK"
    val text = if (result == null) "Solicitud no válida." else "Puedes cerrar esta pestaña y volver a Basadrito para ver el resultado."
    val body = text.toByteArray(Charsets.UTF_8)
    client.getOutputStream().use { out ->
        out.write(("HTTP/1.1 $status\r\nContent-Type: text/plain; charset=utf-8\r\n" +
            "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\n" +
            "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII))
        out.write(body)
    }
    return result
}
