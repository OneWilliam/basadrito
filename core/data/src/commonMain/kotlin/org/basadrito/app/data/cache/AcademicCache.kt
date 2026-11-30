package org.basadrito.app.data.cache

import kotlinx.coroutines.flow.Flow
import org.basadrito.app.domain.academic.AcademicSnapshot
import org.basadrito.app.domain.academic.NewAcademicTask

interface AcademicCache {
    fun observe(owner: AccountOwner): Flow<AcademicSnapshot?>

    suspend fun read(owner: AccountOwner): AcademicSnapshot?

    suspend fun replace(
        owner: AccountOwner,
        snapshot: AcademicSnapshot,
        isCurrent: () -> Boolean,
    ): Boolean

    fun observeNewTasks(owner: AccountOwner): Flow<List<NewAcademicTask>> =
        kotlinx.coroutines.flow.flowOf(emptyList())

    suspend fun acknowledgeNewTask(owner: AccountOwner, taskId: Int, isCurrent: () -> Boolean) =
        Unit
}
