package org.basadrito.app

import android.content.Context

/** Release builds contain no inspector SDK, connection or SQL observer. */
internal object DebugInspector {
    fun initialize(@Suppress("UNUSED_PARAMETER") context: Context) = Unit
}
