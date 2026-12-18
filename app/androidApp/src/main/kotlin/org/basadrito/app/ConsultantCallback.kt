package org.basadrito.app

import java.io.IOException
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal suspend fun <T> awaitCallback(socket: ServerSocket, parse: (String) -> T?): T? {
    val deadline = android.os.SystemClock.elapsedRealtime() + 180_000
    while (android.os.SystemClock.elapsedRealtime() < deadline) {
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
    // La página vuelve a abrir Basadrito automáticamente con un deep link del canal actual.
    val scheme = BuildConfig.APPLICATION_ID
    val text =
        if (result == null) "<!doctype html><html><body><p>Solicitud no válida.</p></body></html>"
        else "<!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width'>" +
            "<title>Basadrito</title></head><body style='font-family:sans-serif;padding:24px'>" +
            "<p>Autorización recibida. Volviendo a Basadrito…</p>" +
            "<p><a href='$scheme://consultor'>Abrir Basadrito</a></p>" +
            "<script>window.location.href='$scheme://consultor';</script></body></html>"
    val body = text.toByteArray(Charsets.UTF_8)
    client.getOutputStream().use { out ->
        out.write(("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\n" +
            "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\n" +
            "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII))
        out.write(body)
    }
    return result
}
