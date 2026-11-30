package org.basadrito.app

import android.content.Context
import io.github.openflocon.flocon.Flocon
import io.github.openflocon.flocon.plugins.database.floconRegisterDatabase
import java.io.File

/** Debug-only inspector. The cache uses private no-backup storage and Room's bundled driver. */
internal object DebugInspector {
    private const val DATABASE_NAME = "academic-cache.db"

    fun initialize(context: Context) {
        Flocon.initialize(context)
        floconRegisterDatabase(
            displayName = DATABASE_NAME,
            absolutePath = File(context.noBackupFilesDir, DATABASE_NAME).absolutePath,
        )
    }
}
