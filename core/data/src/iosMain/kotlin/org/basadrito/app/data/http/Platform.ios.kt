package org.basadrito.app.data.http

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.darwin.Darwin

actual val platformHttpEngine: HttpClientEngineFactory<*> = Darwin
