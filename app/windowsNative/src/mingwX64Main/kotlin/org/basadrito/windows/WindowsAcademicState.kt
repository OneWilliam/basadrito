package org.basadrito.windows

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.basadrito.app.data.cache.AcademicCache
import org.basadrito.app.data.cache.AccountOwner
import org.basadrito.app.domain.academic.AcademicSnapshot

internal class WindowsAcademicState : AcademicCache {
    private val snapshots = MutableStateFlow<Map<AccountOwner, AcademicSnapshot>>(emptyMap())
    private val mutex = Mutex()

    override fun observe(owner: AccountOwner) = snapshots.map { it[owner] }

    override suspend fun read(owner: AccountOwner): AcademicSnapshot? = snapshots.value[owner]

    override suspend fun replace(
        owner: AccountOwner,
        snapshot: AcademicSnapshot,
        isCurrent: () -> Boolean,
    ): Boolean = mutex.withLock {
        if (!isCurrent()) return@withLock false
        snapshots.value += owner to snapshot
        true
    }

    suspend fun clear() = mutex.withLock { snapshots.value = emptyMap() }
}