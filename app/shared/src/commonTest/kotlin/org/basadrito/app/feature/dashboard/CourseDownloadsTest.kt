package org.basadrito.app.feature.dashboard

import kotlin.test.*
import org.basadrito.app.domain.academic.CourseFile
import org.basadrito.app.domain.academic.DownloadedCourseFile

class CourseDownloadsTest {
    @Test
    fun repeatedNamesStayInTheirModuleAndSize() {
        val file = CourseFile("Guía.pdf", "application/pdf", 14, 900)
        val stored = DownloadedCourseFile("a".repeat(36) + "-" + file.storageName(), file.name, file.mimeType)
        val files = listOf(stored)
        assertEquals(stored, file.findSaved(files, false))
        assertNull(file.copy(moduleId = 12).findSaved(files, true))
        assertNull(file.copy(sizeBytes = 1000).findSaved(files, true))
        val legacy = listOf(stored.copy(id = "legacy.pdf"))
        assertNull(file.findSaved(legacy, false))
        assertEquals(legacy.single(), file.findSaved(legacy, true))
    }
}
