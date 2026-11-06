package org.basadrito.app.data.intranet

import org.basadrito.app.data.http.endpointUrl
import org.basadrito.app.data.http.apiCall
import org.basadrito.app.data.http.AppJson
import org.basadrito.app.data.http.getTextFollowingRedirects
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import org.basadrito.app.data.http.streamBoundedDownload

class IntranetClient(private val client: HttpClient,
    private val baseUrl: String = IntranetLoginClient.DEFAULT_INTRANET_URL,
) {
    suspend fun getText(path: String): Result<String> = apiCall {
        client.getTextFollowingRedirects(absolute(path))
    }

    suspend fun streamBytes(path: String, write: suspend (ByteArray) -> Unit): Result<Unit> = apiCall {
        client.prepareGet(absolute(path)).execute { it.streamBoundedDownload(write) }
    }

    fun absolute(path: String): String = endpointUrl(baseUrl, path)

}
