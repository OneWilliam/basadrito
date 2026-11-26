package org.basadrito.app.data.http

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.js.Js

/** Navegador: Ktor usa fetch tanto para JS como para Wasm. */
actual val platformHttpEngine: HttpClientEngineFactory<*> = Js
