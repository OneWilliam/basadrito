package org.basadrito.app.data.cache

import kotlinx.coroutines.flow.Flow
import org.basadrito.app.domain.academic.AcademicSnapshot

interface AcademicCache {
    fun observe(owner: AccountOwner): Flow<AcademicSnapshot?>
    suspend fun read(owner: AccountOwner): AcademicSnapshot?
    suspend fun replace(owner: AccountOwner, snapshot: AcademicSnapshot, isCurrent: () -> Boolean): Boolean
}
