package org.basadrito.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.AtomicFile
import android.util.Log
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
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

/** Files stay in app-private storage, grouped by local account and course. */
internal class AndroidCourseFiles(private val context: Context) : AccountFileCleanup {
    private companion object {
        val fileLock = Mutex()
    }

    private fun journalRoot() = File(context.noBackupFilesDir, "account-deletions")

    private fun marker(accountId: AccountId): AtomicFile {
        require(accountId.value.matches(Regex("[A-Za-z0-9-]{1,100}")))
        return AtomicFile(File(journalRoot(), "${accountId.value}.delete"))
    }

    override suspend fun markPending(account: AccountIdentity) = fileLock.withLock {
        withContext(Dispatchers.IO) {
            val root = journalRoot()
            check(root.isDirectory || root.mkdirs()) { "No se pudo preparar el borrado." }
            val target = marker(account.id)
            val output = target.startWrite()
            try {
                output.write(account.universityCode.value.encodeToByteArray())
                target.finishWrite(output)
            } catch (error: Exception) {
                target.failWrite(output)
                throw error
            }
        }
    }

    override suspend fun pending(): List<PendingAccountDeletion> = fileLock.withLock {
        withContext(Dispatchers.IO) {
            val root = journalRoot()
            if (!root.exists()) return@withContext emptyList()
            val files =
                checkNotNull(root.listFiles()) { "No se pudo leer el registro de borrados." }
            files
                .mapNotNull { file ->
                    val name = file.name.removeSuffix(".bak")
                    if (!name.endsWith(".delete")) null else name.removeSuffix(".delete")
                }
                .distinct()
                .map { id ->
                    val accountId = AccountId(id)
                    val code = marker(accountId).openRead().use { it.readBytes().decodeToString() }
                    PendingAccountDeletion(AccountIdentity(accountId, UniversityCode(code)))
                }
        }
    }

    override suspend fun clearPending(accountId: AccountId) = fileLock.withLock {
        withContext(Dispatchers.IO) {
            val entry = marker(accountId)
            entry.delete()
            check(
                !entry.baseFile.exists() &&
                    !File(entry.baseFile.path + ".bak").exists() &&
                    !File(entry.baseFile.path + ".new").exists()
            ) {
                "No se pudo completar el registro del borrado."
            }
        }
    }

    suspend fun readSelection(uri: Uri): AssignmentUploadFile =
        withContext(Dispatchers.IO) {
            require(uri.scheme == "content") { "El archivo seleccionado no está disponible." }
            val resolver = context.contentResolver
            val name =
                resolver
                    .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                    ?.takeIf { it.isNotBlank() } ?: "archivo"
            val bytes =
                requireNotNull(resolver.openInputStream(uri)).use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        require(out.size() + read <= 20 * 1024 * 1024) {
                            "El archivo supera el límite de 20 MB."
                        }
                        out.write(buffer, 0, read)
                    }
                    out.toByteArray()
                }
            require(bytes.isNotEmpty()) { "El archivo está vacío." }
            AssignmentUploadFile(
                name.take(200),
                resolver.getType(uri) ?: "application/octet-stream",
                bytes,
            )
        }

    override suspend fun delete(accountId: AccountId) = fileLock.withLock {
        require(accountId.value.matches(Regex("[A-Za-z0-9-]{1,100}")))
        withContext(Dispatchers.IO) {
            AndroidSystemNotifications.clearGradeHistory(context, accountId.value)
            AndroidConsultantHistory(context).delete(accountId.value)
            AndroidConsultantModes(context).delete(accountId.value)
            val root = File(context.filesDir, "course-downloads").canonicalFile
            val directory = File(root, accountId.value).canonicalFile
            require(directory.parentFile == root) { "Ruta de cuenta inválida." }
            check(!directory.exists() || directory.deleteRecursively()) {
                "No se pudieron borrar los archivos de la cuenta."
            }
        }
    }

    suspend fun save(
        accountId: String,
        courseId: Int,
        name: String,
        mime: String,
        source: DownloadSource,
    ): DownloadedCourseFile = fileLock.withLock {
        require(accountId.matches(Regex("[A-Za-z0-9-]{1,100}")) && courseId > 0)
        val safeName =
            name.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.', '_').takeLast(100).ifBlank {
                "archivo"
            }
        var promotedFile: File? = null
        val file =
            try {
                withContext(Dispatchers.IO) {
                    val directory = File(context.filesDir, "course-downloads/$accountId/$courseId")
                    check(directory.isDirectory || directory.mkdirs()) {
                        "No se pudo crear la carpeta."
                    }
                    val temp = File.createTempFile("download-", ".part", directory)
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
                        check(temp.renameTo(target)) { "No se pudo guardar el archivo." }
                        promotedFile = target
                        target
                    } finally {
                        if (temp.exists() && !temp.delete())
                            Log.w("BasadritoFiles", "temporary_file_cleanup_failed")
                    }
                }
            } catch (error: Exception) {
                withContext(NonCancellable + Dispatchers.IO) {
                    promotedFile?.let { target ->
                        if (target.exists() && !target.delete())
                            Log.w("BasadritoFiles", "cancelled_file_cleanup_failed")
                    }
                }
                throw error
            }
        val safeMime =
            mime.takeIf { it.matches(Regex("[A-Za-z0-9.+-]+/[A-Za-z0-9.+-]+")) }
                ?: "application/octet-stream"
        DownloadedCourseFile(file.name, name.take(200).ifBlank { safeName }, safeMime)
    }

    suspend fun open(accountId: String, courseId: Int, file: DownloadedCourseFile) {
        require(accountId.matches(Regex("[A-Za-z0-9-]{1,100}")) && courseId > 0)
        require(file.id.matches(Regex("[0-9a-f-]{36}-[A-Za-z0-9._-]{1,100}")))
        val target = File(context.filesDir, "course-downloads/$accountId/$courseId/${file.id}")
        check(withContext(Dispatchers.IO) { target.isFile }) {
            "El archivo guardado no está disponible."
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.coursefiles", target)
        val safeMime =
            file.mimeType.takeIf { it.matches(Regex("[A-Za-z0-9.+-]+/[A-Za-z0-9.+-]+")) }
                ?: "application/octet-stream"
        val intent =
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, safeMime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (error: ActivityNotFoundException) {
            throw IllegalStateException("No hay una aplicación compatible.", error)
        }
    }

    suspend fun discard(accountId: String, courseId: Int, file: DownloadedCourseFile) {
        require(accountId.matches(Regex("[A-Za-z0-9-]{1,100}")) && courseId > 0)
        require(file.id.matches(Regex("[0-9a-f-]{36}-[A-Za-z0-9._-]{1,100}")))
        withContext(Dispatchers.IO) {
            val target = File(context.filesDir, "course-downloads/$accountId/$courseId/${file.id}")
            check(!target.exists() || target.delete()) { "No se pudo retirar el archivo." }
        }
    }
}
