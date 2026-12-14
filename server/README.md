# MCP académico

## Basadrito para escritorio

En Ajustes → Integraciones activa el servidor y copia la URL. Streamable HTTP escucha
solo en este equipo, en http://127.0.0.1:3847/mcp para estable y http://127.0.0.1:3848/mcp
para beta. Puedes cambiar el puerto. La app debe estar abierta con una cuenta activa.
La ventana puede permanecer en la bandeja.

### Permisos y sesiones

En **Ajustes → Integraciones → Añadir cliente**, crea una clave distinta para cada
aplicación. También puedes elegir **Permitir siempre** al recibir una solicitud.
El nombre del cliente lo declara la propia aplicación y no acredita su identidad.
Confirma únicamente conexiones que hayas iniciado. Quien tenga la clave podrá leer los
datos y archivos de esta cuenta y podría enviarlos a un proveedor de IA.

Copia la clave en el cliente como token Bearer. Debe enviar `Authorization: Bearer <clave>`
en todas las peticiones, incluida `initialize`. La clave se muestra para copiar una sola
vez y Basadrito solo conserva su huella. Si la pierdes, revócala y genera otra.
No la incluyas en la URL ni en el repositorio.

En Codex, guarda la clave en la variable de entorno `BASADRITO_MCP_TOKEN` disponible
para el proceso de Codex. Para la beta, usa este bloque en la configuración de Codex
y reinicia el cliente. Si cambiaste el puerto, usa la dirección que indica la app.

```toml
[mcp_servers.basadrito]
url = "http://127.0.0.1:3848/mcp"
bearer_token_env_var = "BASADRITO_MCP_TOKEN"
```

El permiso permanente cubre todas las herramientas de lectura y se conserva entre
reinicios hasta que se revoque en Ajustes. **Solo esta sesión** permite probar un
cliente sin guardar una clave. En ese caso una conexión nueva requiere otra confirmación.

En **Permisos** puedes activar o desactivar herramientas por cliente, incluso con
sesiones abiertas. Se filtran tanto el listado como las llamadas. Si el cliente
guarda el listado en caché, vuelve a conectarlo para descubrir herramientas nuevas.
El control es por herramienta. La agenda también contiene fechas de entrega.
Las sesiones de una misma clave comparten un máximo de 30 llamadas acumuladas,
con recuperación de dos por segundo. Si se agota el cupo, el servidor responde
HTTP 429 con `Retry-After: 1`. No hace falta volver a autorizar.

Cada sesión usa su propio `Mcp-Session-Id`. El servidor acepta varias sesiones y
serializa las llamadas dentro de cada una. Un `DELETE` cierra solo esa sesión.
Las sesiones abiertas se cuentan hasta que el cliente las cierre, se revoque el acceso
o se reinicie el servidor. Si el cliente termina sin avisar, la última actividad
permite detectar sesiones inactivas. Cambiar de cuenta corta las sesiones en curso.
Los permisos de una cuenta no funcionan en otra.

### Herramientas del aula

- **cursos** lista los identificadores sincronizados.
- **tareas** incluye todos los estados y los adjuntos disponibles. Admite courseId, desde y
  limite. Usa siguiente para la página posterior. tareas_pendientes mantiene su filtro.
- **items_curso** consulta las secciones, actividades y archivos del curso mediante Moodle.
- **leer_archivo** recibe el archivoId de un adjunto o material. Devuelve base64 hasta 4 MiB.
  Las referencias caducan con la sesión. Los enlaces externos y las credenciales se omiten.
- El acceso es de lectura. No permite enviar, modificar ni calificar tareas.

Los errores de escritorio se escriben en %LOCALAPPDATA%\BasadritoBetaData\logs\basadrito.log
(o Basadrito para estable). Los registros rotan a los 512 KiB y conservan una copia anterior.

## Servidor independiente para clientes stdio

Este proceso separado se limita a la caché. Usa BASADRITO_CHANNEL=beta para la base beta.
BASADRITO_DB_PATH tiene prioridad. Incluye cursos y tareas sin acceso a los binarios
de Moodle. Las herramientas que necesitan una sesión en línea solo existen en escritorio.

Servidor [MCP](https://modelcontextprotocol.io) de escritorio que expone, en **solo lectura**, los datos
académicos que Basadrito ya sincronizó en su base local. Habla **stdio** únicamente: no abre puertos,
no expone red y no consulta Intranet ni Moodle.

| Pieza | Ubicación |
|---|---|
| Entry point | `server/src/main/kotlin/org/basadrito/app/mcp/StdioMain.kt` (`org.basadrito.app.mcp.StdioMainKt`) |
| Registro de herramientas | `server/src/main/kotlin/org/basadrito/app/mcp/McpTools.kt` |
| Acceso a datos | `server/src/main/kotlin/org/basadrito/app/mcp/LocalAcademicStore.kt` |
| Dependencia | `io.modelcontextprotocol.sdk:mcp` 2.2.0 (`gradle/libs.versions.toml`, alias `mcp-sdk`) |

El servidor Ktor existente (`org.basadrito.app.ApplicationKt`) no cambia: el MCP es otro entry point
del mismo módulo `:server`.

```
# herramientas: promedio, proxima_clase, tareas_pendientes, asistencia, creditos, fecha_calendario
```

## Separación transporte / herramientas

`McpTools` construye la lista de `SyncToolSpecification` (nombre, título, descripción, JSON Schema de
entrada y handler). No conoce stdio. `StdioMain` solo crea el transporte y monta ese registro:

```kotlin
McpServer.sync(transport)
    .serverInfo(McpTools.SERVER_NAME, McpTools.SERVER_VERSION)
    .tools(McpTools(store).specifications())
    .build()
```

Montar las mismas herramientas sobre otro transporte (por ejemplo Streamable HTTP) no exige tocar
`McpTools`.

## Herramientas

Todas devuelven JSON estructurado en `content[0].text` y en `structuredContent`. Cuando una fuente no
está sincronizada responden `isError = true` con `{"error":{"codigo","mensaje"}}`; nunca inventan datos.

| Herramienta | Entrada (JSON Schema) | Salida principal |
|---|---|---|
| `promedio` | `{"type":"object","properties":{},"additionalProperties":false}` | Error controlado: las calificaciones no se guardan en local (ver limitaciones). |
| `proxima_clase` | `{"type":"object","properties":{},"additionalProperties":false}` | `clase`: curso, aula, día, fecha, horaInicio/horaFin, minutosParaInicio; `clase: null` si no hay más clases. |
| `tareas_pendientes` | `limite`: entero 1..100 (por defecto 20) | `totalPendientes`, `tareasSinConfirmar`, `estadoParcial`, `tareas[]` (id, nombre, curso, estado, venceEn, venceFecha). |
| `asistencia` | `{"type":"object","properties":{},"additionalProperties":false}` | `porcentajeGlobal`, `clasesAsistidas`, `clasesDictadas`, `cursos[]` con porcentaje por curso. |
| `creditos` | `{"type":"object","properties":{},"additionalProperties":false}` | `aprobados`, `total`, `faltantes`, `porcentaje`. |
| `fecha_calendario` | `fecha`: cadena `AAAA-MM-DD` (opcional; por defecto hoy) | `fecha`, `eventos[]` (clase, entrega, tarea/evento/examen propios) y `fuentes` con qué está descargado. |

Las fechas civiles y las horas usan la zona institucional UTC-05, igual que el resto de la app. Las
marcas `actualizadoEn` son instantes UTC en ISO-8601.

## Cómo se lanza

Requiere el mismo JDK 25 que el resto del proyecto.

```powershell
$env:JAVA_HOME="D:\DevData\Gradle\jdks\jetbrains_s_r_o_-25-amd64-windows.2"
.\gradlew.bat -p D:\Library\Kotlin\basadrito --no-daemon --quiet --console=plain :server:runMcpStdio
```

`--quiet` y `--no-daemon` importan: stdout pertenece al protocolo JSON-RPC y Gradle no debe escribir
ahí. Los logs del SDK van a stderr (`src/main/resources/logback-mcp.xml`). El proceso termina cuando
el cliente cierra stdin.

La primera ejecución compila; si el cliente corta por timeout, ejecuta antes
`.\gradlew.bat :server:classes` para dejar el build en caché.

### OpenCode (`opencode.json`)

```json
{
  "mcp": {
    "servers": {
      "basadrito-academico": {
        "type": "local",
        "command": [
          "cmd", "/c",
          "D:\\Library\\Kotlin\\basadrito\\gradlew.bat",
          "-p", "D:\\Library\\Kotlin\\basadrito",
          "--no-daemon", "--quiet", "--console=plain", ":server:runMcpStdio"
        ],
        "enabled": true
      }
    }
  }
}
```

### Claude Desktop (`claude_desktop_config.json`)

```json
{
  "mcpServers": {
    "basadrito-academico": {
      "command": "cmd",
      "args": [
        "/c",
        "D:\\Library\\Kotlin\\basadrito\\gradlew.bat",
        "-p", "D:\\Library\\Kotlin\\basadrito",
        "--no-daemon", "--quiet", "--console=plain", ":server:runMcpStdio"
      ]
    }
  }
}
```

En Linux/macOS se usa el `gradlew` del repo con los mismos argumentos, sin `cmd /c`.

## De dónde salen los datos

- Base Room de escritorio: `%LOCALAPPDATA%\Basadrito\academic-cache.db`.
- Se puede apuntar otra copia con la variable de entorno `BASADRITO_DB_PATH`.
- Se reutilizan los adaptadores de `:core:database` (`RoomAcademicCache`, `RoomCourseCache`,
  `RoomAgendaCache`) y los modelos de `:core:domain`: no hay SQL nuevo.
- La única agregación propia de este módulo es el porcentaje global de asistencia
  (asistidas sobre dictadas, con la misma regla de la app), calculado sobre campos de dominio ya
  validados.
- Si el archivo de la base no existe, no se crea uno vacío: las herramientas responden
  `sin_datos_locales`.
- Sin sesión web no hay "cuenta activa": se usa la cuenta local con la instantánea más reciente. Es una
  regla nueva y acotada de este módulo; no se exponen códigos universitarios ni se acepta un ID de
  cuenta por parámetro.

## Limitaciones de datos

1. **`promedio` no puede responder con datos locales.** El esquema Room (versión 10) guarda créditos,
   horario, asistencia, docentes, tareas y agenda, pero **no** las calificaciones: `courseGrades()`
   las pide en línea a Intranet y no las persiste. La herramienta devuelve un error controlado
   (`calificaciones_no_persistidas`) en lugar de fabricar un promedio. Para cerrarlo haría falta una
   tabla de notas por período y que el repositorio académico las guarde al consultar Promedios.
2. **Horario mensual:** `fecha_calendario` lee el mes descargado por Calendario. Si ese mes nunca se
   abrió en la app, la respuesta lo advierte (`fuentes.horarioDescargado = false`) y sigue devolviendo
   entregas y agenda propia.
3. **Tareas:** se descartan las de estado desconocido como "pendientes" y se informan en
   `tareasSinConfirmar`, respetando la regla de la app.
4. La base debe corresponder al esquema que compiló este módulo (v10). Una app más nueva exige recompilar.
5. **Concurrencia:** Room KMP no expone apertura en solo lectura, así que la conexión es de escritura
   aunque este proceso solo ejecute SELECT. No se ha probado leyendo mientras la app escribe una
   sincronización; si SQLite responde bloqueado, la herramienta devuelve `almacenamiento_local`.
