package org.basadrito.app.data.cache

import org.basadrito.app.domain.academic.DownloadedCourseFile

interface CourseFileCache {
    suspend fun list(owner: AccountOwner, courseId: Int): List<DownloadedCourseFile>

    suspend fun save(
        owner: AccountOwner,
        courseId: Int,
        file: DownloadedCourseFile,
        isCurrent: () -> Boolean,
    )
}
