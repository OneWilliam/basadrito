package org.basadrito.app

import java.awt.Desktop
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import javax.swing.JFileChooser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.basadrito.app.data.cache.AccountFileCleanup
import org.basadrito.app.data.cache.PendingAccountDeletion
import org.basadrito.app.domain.academic.AssignmentUploadFile
import org.basadrito.app.domain.academic.DownloadSource
import org.basadrito.app.domain.academic.DownloadedCourseFile
import org.basadrito.app.domain.auth.AccountId
import org.basadrito.app.domain.auth.AccountIdentity
import org.basadrito.app.domain.auth.UniversityCode

/** App-owned course files, separated by account, with a recoverable deletion journal. */
internal class DesktopCourseFiles(private val root: File) : AccountFileCleanup {
    private val lock = Mutex()
    private val filesRoot = File(root, "course-downloads")
    private val journalRoot = File(root, "account-deletions")

    private fun accountDirectory(accountId: String): File {
        require(accountId.matches(Regex("[A-Za-z0-9-]{1,100}")))
        return File(filesRoot, accountId)
    }

    private fun marker(accountId: AccountId): File {
        accountDirectory(accountId.value)
        return File(journalRoot, "${accountId.value}.delete")
    }

    override suspend fun markPending(account: AccountIdentity) = lock.withLock {
        withContext(Dispatchers.IO) {
            Files.createDirectories(journalRoot.toPath())
            val temp = Files.createTempFile(journalRoot.toPath(), "pending-", ".tmp")
            try {
                Files.writeString(temp, account.universityCode.value)
                Files.move(
                    temp,
                    marker(account.id).toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } finally {
                Files.deleteIfExists(temp)
            }
            Unit
        }
    }

    override suspend fun pending(): List<PendingAccountDeletion> = lock.withLock {
        withContext(Dispatchers.IO) {
            if (!journalRoot.exists()) return@withContext emptyList()
            checkNotNull(journalRoot.listFiles())
                .filter { it.isFile && it.name.endsWith(".delete") }
                .map {
                    val id = AccountId(it.name.removeSuffix(".delete"))
                    marker(id)
                    PendingAccountDeletion(AccountIdentity(id, UniversityCode(it.readText())))
                }
        }
    }

    override suspend fun clearPending(accountId: AccountId) = lock.withLock {
        withContext(Dispatchers.IO) {
            Files.deleteIfExists(marker(accountId).toPath())
            Unit
        }
    }

    override suspend fun delete(accountId: AccountId) = lock.withLock {
        withContext(Dispatchers.IO) {
            val directory = accountDirectory(accountId.value)
            check(!directory.exists() || directory.deleteRecursively()) {
                "No se pudieron borrar los archivos de la cuenta."
            }
        }
    }

    suspend fun save(
        account: String,
        course: Int,
        name: String,
        mime: String,
        source: DownloadSource,
    ): DownloadedCourseFile = lock.withLock {
        require(course > 0)
        val directory = File(accountDirectory(account), course.toString())
        val safeName =
            name.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.', '_').takeLast(100).ifBlank {
                "archivo"
            }
        var promoted: File? = null
        try {
            withContext(Dispatchers.IO) {
                Files.createDirectories(directory.toPath())
                val temp = Files.createTempFile(directory.toPath(), "download-", ".part").toFile()
                try {
                    var size = 0L
                    temp.outputStream().use { output ->
                        source { chunk ->
                            output.write(chunk)
                            size += chunk.size
                        }
                            .getOrThrow()
                    }
                    require(size > 0) { "El archivo descargado está vacío." }
                    val target = File(directory, "${UUID.randomUUID()}-$safeName")
                    Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
                    promoted = target
                    DownloadedCourseFile(target.name, name.take(200).ifBlank { safeName }, mime)
                } finally {
                    Files.deleteIfExists(temp.toPath())
                }
            }
        } catch (error: Exception) {
            withContext(NonCancellable + Dispatchers.IO) {
                promoted?.let { Files.deleteIfExists(it.toPath()) }
            }
            throw error
        }
    }

    private fun target(account: String, course: Int, file: DownloadedCourseFile): File {
        require(course > 0 && file.id.matches(Regex("[0-9a-f-]{36}-[A-Za-z0-9._-]{1,100}")))
        return File(File(accountDirectory(account), course.toString()), file.id)
    }

    suspend fun open(account: String, course: Int, file: DownloadedCourseFile) =
        withContext(Dispatchers.IO) {
            val target = target(account, course, file)
            check(
                target.isFile &&
                    Desktop.isDesktopSupported() &&
                    Desktop.getDesktop().isSupported(Desktop.Action.OPEN)
            )
            Desktop.getDesktop().open(target)
        }

    suspend fun discard(account: String, course: Int, file: DownloadedCourseFile) = lock.withLock {
        withContext(Dispatchers.IO) {
            Files.deleteIfExists(target(account, course, file).toPath())
            Unit
        }
    }

    suspend fun selectAssignment(): AssignmentUploadFile? {
        val selected =
            withContext(Dispatchers.Swing) {
                val chooser = JFileChooser()
                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION)
                    chooser.selectedFile
                else null
            } ?: return null
        return withContext(Dispatchers.IO) {
            val bytes = selected.inputStream().use { it.readNBytes(20 * 1024 * 1024 + 1) }
            require(bytes.isNotEmpty() && bytes.size <= 20 * 1024 * 1024) {
                "El archivo está vacío o supera 20 MB."
            }
            AssignmentUploadFile(
                selected.name.take(200),
                Files.probeContentType(selected.toPath()) ?: "application/octet-stream",
                bytes,
            )
        }
    }
}
