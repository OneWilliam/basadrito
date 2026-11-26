package org.basadrito.app

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import org.basadrito.app.data.cache.NoCourseCache
import org.basadrito.app.data.repository.AuthRepositoryImpl
import org.basadrito.app.data.repository.CoursesRepositoryImpl
import org.basadrito.app.data.session.AcademicSession
import org.basadrito.app.di.AppContainer

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    // Demo web: sesión y caché en memoria. El login real requiere el BFF por CORS.
    val session = AcademicSession()
    val cache = NoCourseCache
    val courses = CoursesRepositoryImpl(session, cache)
    val container = AppContainer(AuthRepositoryImpl(session, cache = cache), courses)
    ComposeViewport {
        App(container)
    }
}
