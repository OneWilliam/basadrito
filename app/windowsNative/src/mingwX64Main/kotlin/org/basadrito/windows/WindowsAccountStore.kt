@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package org.basadrito.windows

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.alloc
import kotlinx.cinterop.cstr
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.basadrito.app.data.cache.AccountIdentityConflictException
import org.basadrito.app.data.cache.AccountIdentityStorageException
import org.basadrito.app.data.cache.AccountIdentityStore
import org.basadrito.app.data.cache.MoodleIdentity
import org.basadrito.app.data.http.AppJson
import org.basadrito.app.domain.auth.AccountId
import org.basadrito.app.domain.auth.AccountIdentity
import org.basadrito.app.domain.auth.UniversityCode

typealias AccountQuery = CPointer<CFunction<(
    Int, CPointer<ByteVar>?, CPointer<ByteVar>?, Int, SaveGuard?, COpaquePointer?,
    CPointer<CPointerVar<ByteVar>>?,
) -> Int>>
typealias FreeAccountRows = CPointer<CFunction<(CPointer<ByteVar>?) -> Unit>>

internal class WindowsAccountStore(
    private val query: AccountQuery,
    private val release: FreeAccountRows,
) : AccountIdentityStore {
    override suspend fun list(): List<AccountIdentity> = ask(0).jsonArray.map { it.toAccount() }

    override suspend fun find(moodle: MoodleIdentity): AccountIdentity? =
        ask(1, provider = moodle.provider, userId = moodle.userId)
            .takeUnless { it == JsonNull }?.toAccount()

    override suspend fun resolve(
        code: UniversityCode,
        moodle: MoodleIdentity,
        isCurrent: () -> Boolean,
    ): AccountIdentity = ask(2, code.value, moodle.provider, moodle.userId, isCurrent).toAccount()

    override suspend fun delete(accountId: AccountId, isCurrent: () -> Boolean) {
        ask(3, accountId.value, isCurrent = isCurrent)
    }

    suspend fun ask(
        action: Int,
        key: String? = null,
        provider: String? = null,
        userId: Int = 0,
        isCurrent: (() -> Boolean)? = null,
    ): JsonElement = withContext(Dispatchers.Default) {
        memScoped {
            val guard = isCurrent?.let { StableRef.create(it) }
            val output = alloc<CPointerVar<ByteVar>>()
            output.value = null
            try {
                val result = query(
                    action,
                    key?.cstr?.getPointer(this),
                    provider?.cstr?.getPointer(this),
                    userId,
                    staticCFunction(::isSaveCurrent),
                    guard?.asCPointer(),
                    output.ptr,
                )
                when (result) {
                    0 -> AppJson.parseToJsonElement(checkNotNull(output.value).toKString())
                    1 -> throw AccountIdentityConflictException()
                    2 -> throw CancellationException("La sesión cambió.")
                    else -> throw AccountIdentityStorageException(IllegalStateException("SQLite no disponible"))
                }
            } finally {
                output.value?.let { release(it) }
                guard?.dispose()
            }
        }
    }
}

private fun JsonElement.toAccount(): AccountIdentity = AccountIdentity(
    AccountId(jsonObject.getValue("id").jsonPrimitive.content),
    UniversityCode(jsonObject.getValue("code").jsonPrimitive.content),
)