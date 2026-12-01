package org.basadrito.app.data.cache

import kotlinx.coroutines.flow.Flow
import org.basadrito.app.domain.calendar.*

interface AgendaCache {
    fun observeMonth(owner: AccountOwner, month: CalendarMonth): Flow<CalendarMonthData?>

    suspend fun replaceMonth(
        owner: AccountOwner,
        month: CalendarMonth,
        data: CalendarMonthData,
        isCurrent: () -> Boolean,
    ): Boolean

    fun observePersonal(owner: AccountOwner): Flow<List<PersonalItem>>

    suspend fun savePersonal(owner: AccountOwner, item: PersonalItem, isCurrent: () -> Boolean)

    suspend fun deletePersonal(owner: AccountOwner, id: String, isCurrent: () -> Boolean)
}
