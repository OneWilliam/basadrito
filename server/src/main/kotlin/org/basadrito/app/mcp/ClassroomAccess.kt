package org.basadrito.app.mcp

import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.UUID
import kotlinx.serialization.json.*
import org.basadrito.app.domain.academic.*
import org.basadrito.app.mcp.McpTools.ToolOutcome

internal fun fileInfo(name: String, mime: String, size: Long, key: String?) = buildJsonObject {
    put("nombre", name)
    put("mime", mime)
    put("bytes", size)
    if (key != null) put("archivoId", key)
}

/** Las referencias pertenecen a una sesión MCP y nunca proceden de una URL del cliente. */
class ClassroomAccess(
    private val store: AcademicLocalStore,
    private val repository: AcademicRepository,
    private val authorized: () -> Boolean,
) {
    private data class Resource(
        val name: String,
        val mime: String,
        val size: Long,
        val stream: suspend (DownloadConsumer) -> Result<Unit>,
    )

    private val resources =
        object : LinkedHashMap<String, Resource>() {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Resource>?) =
                size > 4096
        }

    private fun register(resource: Resource): String =
        UUID.randomUUID().toString().also { resources[it] = resource }

    fun taskKey(task: AcademicTask, index: Int): String {
        val file = task.attachments[index]
        return register(
            Resource(file.name, file.mimeType, file.sizeBytes) { write ->
                repository.streamTaskAttachment(task.courseId, task.id, file, write)
            }
        )
    }

    suspend fun items(id: Int?): ToolOutcome {
        if (
            id == null ||
                store.readAcademic()?.courses?.none { it.id == id } != false ||
                !authorized()
        )
            return ToolOutcome.failure(
                "curso_invalido",
                "Elige un curso sincronizado de esta cuenta.",
            )
        val sections =
            repository.courseContents(id).getOrNull()
                ?: return ToolOutcome.failure(
                    "aula_no_disponible",
                    "Comprueba la conexión con Moodle.",
                )
        return ToolOutcome.success(
            buildJsonObject {
                put("courseId", id)
                put(
                    "secciones",
                    buildJsonArray {
                        sections.forEach { section ->
                            add(
                                buildJsonObject {
                                    put("nombre", section.name)
                                    put(
                                        "items",
                                        buildJsonArray {
                                            section.modules.forEach { item ->
                                                add(
                                                    buildJsonObject {
                                                        put("nombre", item.name)
                                                        put("tipo", item.type)
                                                        put("modulo", item.modName)
                                                        put("instancia", item.instanceId)
                                                        put(
                                                            "tieneEnlace",
                                                            !item.url.isNullOrBlank(),
                                                        )
                                                        put(
                                                            "archivos",
                                                            buildJsonArray {
                                                                item.files.forEach { file ->
                                                                    val key =
                                                                        register(
                                                                            Resource(
                                                                                file.name,
                                                                                file.mimeType,
                                                                                file.sizeBytes,
                                                                            ) { write ->
                                                                                repository
                                                                                    .streamCourseFile(
                                                                                        id,
                                                                                        file,
                                                                                        write,
                                                                                    )
                                                                            }
                                                                        )
                                                                    add(
                                                                        fileInfo(
                                                                            file.name,
                                                                            file.mimeType,
                                                                            file.sizeBytes,
                                                                            key,
                                                                        )
                                                                    )
                                                                }
                                                            },
                                                        )
                                                    }
                                                )
                                            }
                                        },
                                    )
                                }
                            )
                        }
                    },
                )
            }
        )
    }

    suspend fun read(key: String?): ToolOutcome {
        val file =
            resources[key]
                ?: return ToolOutcome.failure(
                    "archivo_invalido",
                    "Vuelve a consultar los ítems o las tareas.",
                )
        val limit = 4 * 1024 * 1024
        fun tooBig() =
            ToolOutcome.failure("archivo_grande", "El archivo supera 4 MiB. Ábrelo en Basadrito.")
        if (file.size > limit) return tooBig()
        val output = ByteArrayOutputStream()
        var oversized = false
        check(authorized())
        val result = runCatching {
            file
                .stream { bytes ->
                    oversized = bytes.size > limit - output.size()
                    check(!oversized && authorized())
                    output.write(bytes)
                }
                .getOrThrow()
        }
        if (oversized) return tooBig()
        if (result.isFailure || !authorized())
            return ToolOutcome.failure("no_disponible", "No se pudo descargar el archivo.")
        return ToolOutcome.success(
            buildJsonObject {
                put("nombre", file.name)
                put("mime", file.mime)
                put("base64", Base64.getEncoder().encodeToString(output.toByteArray()))
            }
        )
    }
}
