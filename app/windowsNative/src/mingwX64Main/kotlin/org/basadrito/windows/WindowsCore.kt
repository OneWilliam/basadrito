@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package org.basadrito.windows

import kotlin.native.CName
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.set
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.toKString
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.basadrito.app.data.repository.AcademicRepositoryImpl
import org.basadrito.app.data.repository.AuthRepositoryImpl
import org.basadrito.app.data.repository.CoursesRepositoryImpl
import org.basadrito.app.data.session.AcademicSession

private class WindowsCore(
    store: WindowsSessionStore,
    accounts: WindowsAccountStore,
    cache: WindowsCourseCache,
) {
    val session = AcademicSession(store = store, identities = accounts)
    val auth = AuthRepositoryImpl(session, cache = cache)
    val courses = CoursesRepositoryImpl(session, cache)
    val academicState = WindowsAcademicState()
    val academic = AcademicRepositoryImpl(session, courses, academicState)
}

// The WinUI host owns the handle and calls the blocking operations from a worker thread.
@CName("basadrito_create")
fun createWindowsCore(
    load: LoadSession?,
    save: SaveSession?,
    clear: ClearSession?,
    query: AccountQuery?,
    release: FreeAccountRows?,
    replace: ReplaceCourses?,
): COpaquePointer? {
    if (load == null || save == null || clear == null || query == null || release == null || replace == null) return null
    return runCatching {
        val accounts = WindowsAccountStore(query, release)
        val core = WindowsCore(
            WindowsSessionStore(load, save, clear),
            accounts,
            WindowsCourseCache(accounts, replace),
        )
        StableRef.create(core).asCPointer()
    }.getOrNull()
}

@CName("basadrito_destroy")
fun destroyWindowsCore(handle: COpaquePointer?) {
    if (handle == null) return
    val ref = handle.asStableRef<WindowsCore>()
    try {
        ref.get().session.close()
    } finally {
        ref.dispose()
    }
}

@CName("basadrito_sign_in")
fun signInWindowsCore(
    handle: COpaquePointer?,
    username: CPointer<ByteVar>?,
    moodlePassword: CPointer<ByteVar>?,
    intranetPassword: CPointer<ByteVar>?,
): Int {
    if (handle == null || username == null || moodlePassword == null || intranetPassword == null) return 1
    return runCatching {
        runBlocking {
            handle.asStableRef<WindowsCore>().get().auth
                .signIn(username.toKString(), moodlePassword.toKString(), intranetPassword.toKString())
                .getOrThrow()
        }
        0
    }.getOrDefault(2)
}

@CName("basadrito_restore_session")
fun restoreWindowsSession(handle: COpaquePointer?): Int {
    if (handle == null) return -1
    return runCatching {
        val restored = runBlocking { handle.asStableRef<WindowsCore>().get().auth.restoreSession().getOrThrow() }
        if (restored == null) 0 else 1
    }.getOrDefault(-1)
}

@CName("basadrito_get_courses")
fun getWindowsCourses(handle: COpaquePointer?): CPointer<ByteVar>? {
    if (handle == null) return null
    return runCatching {
        val courses = runBlocking { handle.asStableRef<WindowsCore>().get().courses.getCourses().getOrThrow() }
        buildJsonArray {
            courses.forEach { course ->
                add(buildJsonObject {
                    put("id", course.id)
                    put("name", course.name)
                    put("shortName", course.shortName)
                })
            }
        }.toString().let(::allocateText)
    }.getOrNull()
}

@CName("basadrito_free_text")
fun freeWindowsText(text: CPointer<ByteVar>?) {
    if (text != null) nativeHeap.free(text.rawValue)
}

@CName("basadrito_course_contents")
fun getWindowsCourseContents(handle: COpaquePointer?, courseId: Int): CPointer<ByteVar>? {
    if (handle == null || courseId <= 0) return null
    return runCatching {
        val sections = runBlocking {
            handle.asStableRef<WindowsCore>().get().academic.courseContents(courseId).getOrThrow()
        }
        buildJsonArray {
            sections.forEach { section ->
                add(buildJsonObject {
                    put("name", section.name)
                    put("modules", buildJsonArray {
                        section.modules.forEach { module ->
                            add(buildJsonObject {
                                put("name", module.name)
                                put("type", module.type)
                            })
                        }
                    })
                })
            }
        }.toString().let(::allocateText)
    }.getOrNull()
}

@CName("basadrito_sign_out")
fun signOutWindowsCore(handle: COpaquePointer?): Int {
    if (handle == null) return -1
    return runCatching {
        val core = handle.asStableRef<WindowsCore>().get()
        core.auth.signOut()
        runBlocking { core.academicState.clear() }
        0
    }.getOrDefault(-1)
}
private fun allocateText(value: String): CPointer<ByteVar> {
    val bytes = value.encodeToByteArray()
    val result = nativeHeap.allocArray<ByteVar>(bytes.size + 1)
    bytes.forEachIndexed { index, byte -> result[index] = byte }
    result[bytes.size] = 0
    return result
}