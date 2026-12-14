package org.basadrito.app.mcp

import androidx.sqlite.SQLiteException
import java.io.File
import kotlinx.coroutines.flow.first
import org.basadrito.app.data.cache.AccountOwner
import org.basadrito.app.data.cache.CacheStorageException
import org.basadrito.app.data.cache.CachedCourses
import org.basadrito.app.database.AcademicDatabase
import org.basadrito.app.database.RoomAcademicCache
import org.basadrito.app.database.RoomAgendaCache
import org.basadrito.app.database.RoomCourseCache
import org.basadrito.app.database.openAcademicDatabase
import org.basadrito.app.domain.academic.AcademicClass
import org.basadrito.app.domain.academic.AcademicSnapshot
import org.basadrito.app.domain.academic.AcademicTask
import org.basadrito.app.domain.auth.AccountId
import org.basadrito.app.domain.calendar.CalendarMonth
import org.basadrito.app.domain.calendar.PersonalItem
import org.basadrito.app.domain.courses.CourseSummary

/** La base local no existe, no tiene datos sincronizados o no se puede leer. */
class LocalDataUnavailable(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Instantánea académica de una cuenta local más los cursos de Moodle ya guardados. */
data class LocalAcademicSnapshot(
    val snapshot: AcademicSnapshot,
    val courses: List<CourseSummary>,
    val coursesUpdatedAtMillis: Long?,
)

/**
 * Fuentes locales de un mes del calendario. Cada campo distingue "no descargado" ([classes] o
 * [tasks] en null) de una lista vacía correcta.
 */
data class LocalCalendarMonth(
    val classes: List<AcademicClass>?,
    val personal: List<PersonalItem>,
    val tasks: List<AcademicTask>?,
)

/**
 * Puerto mínimo de lectura que necesitan las herramientas MCP. No usa red ni la sesión web: solo la
 * base Room que la app de escritorio mantiene sincronizada.
 */
interface AcademicLocalStore : AutoCloseable {
    /** Datos de la cuenta local con la instantánea más reciente, o null si no hay ninguna. */
    suspend fun readAcademic(): LocalAcademicSnapshot?

    /** Datos de un mes concreto del calendario, o null si no hay ninguna cuenta con datos. */
    suspend fun readMonth(month: CalendarMonth): LocalCalendarMonth?

    override fun close() = Unit

    companion object {
        /** Variable de entorno para apuntar a otra copia de la base local. */
        const val DATABASE_PATH_ENV = "BASADRITO_DB_PATH"

        fun databasePath(): String =
            System.getenv(DATABASE_PATH_ENV)?.takeIf { it.isNotBlank() }
                ?: File(
                        File(
                            System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"),
                            if (System.getenv("BASADRITO_CHANNEL") == "beta") "BasadritoBetaData"
                            else "Basadrito",
                        ),
                        "academic-cache.db",
                    )
                    .path

        /**
         * Abre la misma base que usa la app de escritorio. Si el archivo todavía no existe no se
         * crea uno vacío: las herramientas responden sin datos.
         */
        fun open(path: String = databasePath()): AcademicLocalStore {
            val file = File(path)
            if (!file.isFile)
                return UnavailableStore(
                    LocalDataUnavailable(
                        "No se encontró la base local de Basadrito en '$path'. Abre la app de escritorio, " +
                            "inicia sesión y actualiza Inicio para sincronizar los datos académicos."
                    )
                )
            return RoomStore(openAcademicDatabase(file.absolutePath))
        }
    }
}

/**
 * Implementación sobre Room. Reutiliza los mismos adaptadores que la app ([RoomAcademicCache],
 * [RoomCourseCache], [RoomAgendaCache]) y solo emite lecturas.
 *
 * Room no expone un modo de apertura de solo lectura en KMP; la conexión es de escritura pero este
 * proceso nunca inserta, actualiza ni borra filas.
 */
class RoomStore(private val database: AcademicDatabase, private val activeId: AccountId? = null) :
    AcademicLocalStore {
    private val academic = RoomAcademicCache(database)
    private val courses = RoomCourseCache(database)
    private val agenda = RoomAgendaCache(database)
    private val identities = database.accountIdentityDao()

    private data class CachedAccount(
        val owner: AccountOwner,
        val snapshot: AcademicSnapshot?,
        val courses: CachedCourses?,
    )

    override suspend fun readAcademic(): LocalAcademicSnapshot? = storage {
        val account = newestAccount() ?: return@storage null
        LocalAcademicSnapshot(
            snapshot = account.snapshot ?: AcademicSnapshot(),
            courses = account.courses?.courses.orEmpty(),
            coursesUpdatedAtMillis = account.courses?.updatedAtMillis,
        )
    }

    override suspend fun readMonth(month: CalendarMonth): LocalCalendarMonth? = storage {
        val account = newestAccount() ?: return@storage null
        LocalCalendarMonth(
            classes = agenda.observeMonth(account.owner, month).first()?.classes,
            personal = agenda.observePersonal(account.owner).first(),
            tasks = account.snapshot?.tasks,
        )
    }

    /**
     * Sin sesión que indique la cuenta activa, se elige la cuenta local con la instantánea más
     * reciente. Es la única regla nueva de este módulo: no expone códigos universitarios ni permite
     * consultar una cuenta arbitraria.
     */
    private suspend fun newestAccount(): CachedAccount? {
        val owners =
            activeId?.let { listOf(AccountOwner(it)) }
                ?: identities.all().map { AccountOwner(AccountId(it.id)) }
        if (owners.isEmpty()) return null
        var selected: CachedAccount? = null
        var newest = Long.MIN_VALUE
        for (owner in owners) {
            val snapshot = academic.read(owner)
            val cached = courses.read(owner)
            val stamp =
                maxOf(
                    snapshot?.updatedAtMillis?.values?.maxOrNull() ?: Long.MIN_VALUE,
                    cached?.updatedAtMillis ?: Long.MIN_VALUE,
                )
            if (stamp > newest) {
                newest = stamp
                selected = CachedAccount(owner, snapshot, cached)
            }
        }
        return selected?.takeIf { newest != Long.MIN_VALUE }
    }

    private suspend fun <T> storage(block: suspend () -> T): T =
        try {
            block()
        } catch (error: CacheStorageException) {
            throw error
        } catch (error: SQLiteException) {
            throw LocalDataUnavailable("No se pudo leer la base local de Basadrito.", error)
        }

    override fun close() {
        if (activeId == null) database.close()
    }
}

/** Sustituto cuando la base no está disponible: cada lectura falla con un mensaje claro. */
private class UnavailableStore(private val error: LocalDataUnavailable) : AcademicLocalStore {
    override suspend fun readAcademic(): LocalAcademicSnapshot? = throw error

    override suspend fun readMonth(month: CalendarMonth): LocalCalendarMonth? = throw error
}
