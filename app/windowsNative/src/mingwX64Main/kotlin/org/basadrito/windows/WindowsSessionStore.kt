@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package org.basadrito.windows

import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.invoke
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.basadrito.app.data.http.AppJson
import org.basadrito.app.data.session.SavedSession
import org.basadrito.app.data.session.SessionStore

typealias LoadSession = CPointer<CFunction<(CPointer<UByteVar>?, Int) -> Int>>
typealias SaveGuard = CPointer<CFunction<(COpaquePointer?) -> Int>>
typealias SaveSession = CPointer<CFunction<(CPointer<UByteVar>?, Int, SaveGuard?, COpaquePointer?) -> Int>>
typealias ClearSession = CPointer<CFunction<() -> Int>>

internal class WindowsSessionStore(
    private val load: LoadSession,
    private val save: SaveSession,
    private val delete: ClearSession,
) : SessionStore {
    private val mutex = Mutex()

    override suspend fun load(): SavedSession? = withContext(Dispatchers.Default) {
        mutex.withLock {
            val bytes = ByteArray(512 * 1024)
            try {
                val size = bytes.usePinned { load(it.addressOf(0).reinterpret(), bytes.size) }
                if (size == 0) return@withLock null
                check(size in 1..bytes.size)
                AppJson.decodeFromString<SavedSession>(bytes.decodeToString(endIndex = size)).also {
                    require(it.version == 1 && it.moodle.userId > 0 && it.moodle.token.isNotBlank())
                }
            } finally {
                bytes.fill(0)
            }
        }
    }

    override suspend fun save(session: SavedSession, isCurrent: () -> Boolean): Boolean =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                if (!isCurrent()) return@withLock false
                val bytes = AppJson.encodeToString(SavedSession.serializer(), session).encodeToByteArray()
                try {
                    if (!isCurrent()) return@withLock false
                    val guard = StableRef.create(isCurrent)
                    val result = try {
                        bytes.usePinned {
                            save(it.addressOf(0).reinterpret(), bytes.size, staticCFunction(::isSaveCurrent), guard.asCPointer())
                        }
                    } finally {
                        guard.dispose()
                    }
                    check(result == 0 || result == 1)
                    result == 0
                } finally {
                    bytes.fill(0)
                }
            }
        }

    override fun clear(isCurrent: () -> Boolean) {
        runBlocking {
            mutex.withLock {
                if (isCurrent()) check(delete() == 0)
            }
        }
    }
}

internal fun isSaveCurrent(context: COpaquePointer?): Int =
    if (context?.asStableRef<() -> Boolean>()?.get()?.invoke() == true) 1 else 0