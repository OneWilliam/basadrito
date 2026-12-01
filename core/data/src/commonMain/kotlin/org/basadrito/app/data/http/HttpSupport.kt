package org.basadrito.app.data.http

import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.encodedPath
import io.ktor.http.takeFrom
import io.ktor.utils.io.exhausted
import io.ktor.utils.io.readRemaining
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.io.readByteArray
import org.basadrito.app.domain.academic.DownloadLimitExceededException

/** HTTP status without retaining a URL, body or credentials in the exception. */
class HttpStatusFailure(val status: Int) : IllegalStateException("Respuesta HTTP no válida.")

private const val MAX_DOWNLOAD_BYTES = 50 * 1024 * 1024

internal suspend fun HttpResponse.streamBoundedDownload(write: suspend (ByteArray) -> Unit) {
    val channel = bodyAsChannel()
    var total = 0L
    while (!channel.exhausted()) {
        val chunk = channel.readRemaining(64 * 1024L).readByteArray()
        total += chunk.size
        if (total > MAX_DOWNLOAD_BYTES) throw DownloadLimitExceededException()
        if (chunk.isNotEmpty()) write(chunk)
    }
}

suspend fun <T> apiCall(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

internal fun endpointUrl(baseUrl: String, path: String): String {
    val base = Url(baseUrl)
    require(
        base.protocol.name in setOf("https", "http") &&
            base.user == null &&
            base.password == null &&
            base.parameters.isEmpty() &&
            base.fragment.isEmpty()
    ) {
        "URL base no válida."
    }
    val target =
        URLBuilder(base)
            .apply {
                encodedPath = encodedPath.trimEnd('/') + "/"
                takeFrom(if (path.startsWith("//")) path else path.removePrefix("/"))
            }
            .build()
    require(
        target.protocol == base.protocol &&
            target.host == base.host &&
            target.port == base.port &&
            target.user == null &&
            target.password == null
    ) {
        "Origen de la solicitud no permitido."
    }
    return target.toString()
}

internal fun resolveLocation(currentUrl: String, location: String): String {
    val target =
        io.ktor.http.URLBuilder(io.ktor.http.Url(currentUrl)).apply { takeFrom(location) }.build()
    require(
        target.protocol == io.ktor.http.URLProtocol.HTTPS &&
            target.port == 443 &&
            target.user == null &&
            target.password == null &&
            target.host in setOf("campus.unjbg.edu.pe", "intranet.unjbg.edu.pe")
    ) {
        "Redirección de autenticación no permitida."
    }
    return target.toString()
}

internal suspend fun HttpClient.getTextFollowingRedirects(url: String, maxHops: Int = 10): String {
    var current = url
    var hops = 0
    while (hops < maxHops) {
        val response: HttpResponse = get(current) { expectSuccess = false }
        val location = response.headers[HttpHeaders.Location]
        if (response.status.value in 300..399) {
            require(!location.isNullOrBlank()) { "Redirección sin destino." }
            current = resolveLocation(current, location)
            hops++
            continue
        }
        if (response.status.value !in 200..299) throw HttpStatusFailure(response.status.value)
        return response.bodyAsText()
    }
    error("Demasiadas redirecciones de autenticación.")
}
