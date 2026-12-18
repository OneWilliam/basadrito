package org.basadrito.app.feature.tools

import androidx.compose.runtime.staticCompositionLocalOf

interface ConsultantHistoryStore {
    suspend fun read(accountId: String): String?
    suspend fun write(accountId: String, json: String)
}

val LocalConsultantHistory = staticCompositionLocalOf<ConsultantHistoryStore?> { null }
