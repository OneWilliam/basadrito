package org.basadrito.app

import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** Cliente HTTP unico del Consultor: timeouts, pool de conexiones y HTTP/2. */
internal val consultantHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(true)
        .build()
}

/** Ejecuta la peticion reintentando fallos transitorios de DNS (al volver del navegador). */
internal fun httpExecute(request: Request, times: Int = 3): Response {
    var last: IOException? = null
    for (attempt in 0 until times) {
        try {
            return consultantHttpClient.newCall(request).execute()
        } catch (error: UnknownHostException) {
            last = error
            if (attempt < times - 1) Thread.sleep(1_000L * (attempt + 1))
        }
    }
    throw last!!
}

/** Crea una peticion GET (body null) o POST con el tipo indicado. */
internal fun jsonRequest(url: String, body: String?, mediaType: String, bearer: String? = null): Request {
    val builder = Request.Builder().url(url).header("Cache-Control", "no-store")
    if (bearer != null) builder.header("Authorization", "Bearer $bearer")
    if (body != null) builder.post(body.toRequestBody(mediaType.toMediaType()))
    return builder.build()
}

/** Lee el cuerpo completo con tope de 1 MB. */
internal fun Response.bodyTextLimited(limit: Int = 1_048_576): String {
    val reader = (body ?: return "").byteStream().bufferedReader(Charsets.UTF_8)
    reader.use {
        val buffer = CharArray(4096)
        val text = StringBuilder()
        while (true) {
            val count = it.read(buffer)
            if (count < 0) break
            require(text.length + count < limit)
            text.append(buffer, 0, count)
        }
        return text.toString()
    }
}

/** Llamada a Gemini generateContent con el cliente compartido del Consultor. */
internal fun geminiGenerate(apiKey: String, body: org.json.JSONObject): Pair<Int, String> {
    val request = Request.Builder()
        .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:generateContent")
        .header("x-goog-api-key", apiKey)
        .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        .build()
    httpExecute(request).use { response ->
        return response.code to (response.body?.string()?.take(64_000) ?: "")
    }
}
