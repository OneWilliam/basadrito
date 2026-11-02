# Inspección local con Flocon

Android incorpora Flocon 1.10.0 únicamente en la variante `debug`. La variante `release` usa una implementación sin inspector y no incluye su SDK. La inicialización está en `DebugInspector`, dentro de los fuentes de cada variante; los repositorios y los contratos de dominio no dependen de Flocon.

Se registra `academic-cache.db` por su ruta en almacenamiento privado de no respaldo. Room conserva su controlador SQLite empaquetado y la apertura habitual de la base. El inspector consulta directamente el archivo registrado. No se instala `Room.QueryCallback`: Room 2.8.5 rechaza ese callback cuando se configura un `SQLiteDriver`.

## Conexión

1. Abrir Flocon Desktop 1.10.0.
2. En sus ajustes, indicar la ruta absoluta de `adb.exe` si la búsqueda automática no funciona.
3. Comprobar que `adb devices -l` reconoce una conexión autorizada.
4. Instalar y abrir el APK de depuración de Basadrito.
5. Seleccionar Basadrito y la base `academic-cache.db` en el explorador de bases de datos.

El escritorio utiliza los puertos locales 9023 y 9024. ADB establece el túnel inverso hacia ellos. Si es necesario configurarlo manualmente para una conexión concreta:

```text
adb -s SERIAL reverse tcp:9023 tcp:9023
adb -s SERIAL reverse tcp:9024 tcp:9024
```

Flocon 1.10.0 construye comandos de ADB que no admiten correctamente ciertos alias inalámbricos con espacios. Para esa situación, utilizar una única conexión USB o una conexión sin espacios evita que falle el comando del inspector.

## Uso desde Codex mediante MCP

Con Flocon Desktop abierto, su servidor MCP local escucha en `http://127.0.0.1:9042/mcp`. Para registrarlo en Codex se puede usar `codex mcp add flocon --url http://127.0.0.1:9042/mcp`. Codex puede necesitar una nueva sesión para descubrir un servidor añadido mientras ya estaba abierto.

Las herramientas `list_devices`, `list_databases`, `list_database_tables` y `query_database` permiten consultar la aplicación seleccionada y su base. El MCP acepta consultas SQL de lectura: para demostrar una creación, modificación o eliminación, se realiza la operación en Basadrito y se consulta de nuevo la tabla. La inspección de red requiere integrar el interceptor correspondiente; el registro de la base no lo instala.

## Demostrar el CRUD de Calendario

Los eventos, exámenes y tareas propios se guardan en `personal_agenda`. Las clases importadas se conservan en `calendar_classes`; no son registros personales editables desde Calendario.

En el editor SQL del inspector:

```sql
SELECT p.accountId, a.universityCode, p.id, p.title, p.kind,
       p.date, p.time, p.completed
FROM personal_agenda AS p
JOIN accounts AS a ON a.id = p.accountId
ORDER BY p.date, p.time, p.id;
```

Crear un evento desde Calendario añade su fila. Editarlo conserva el ID y cambia sus campos. Eliminarlo retira la fila. Volver a ejecutar la consulta o usar la actualización automática del inspector permite observar cada operación sobre los datos persistidos. Esta integración no registra las sentencias internas de Room.

La ausencia de dispositivos en Flocon no significa necesariamente que ADB no reconozca Android: la app debe tener el SDK de depuración inicializado y conectarse al escritorio. El APK de distribución no se registra en el inspector.

## Diagnósticos académicos

En Android, los fallos de consulta se registran con la etiqueta `BasadritoAcademic`. Cada entrada identifica la operación, el tipo de excepción, el estado HTTP cuando está disponible y códigos de Moodle pertenecientes a una lista conocida. Las advertencias se cuentan; códigos desconocidos se muestran como `other`. En compilaciones depurables se añaden como máximo cinco identificadores numéricos de módulos, cursos o tareas afectados; en distribución se omiten. No se registran mensajes del servidor, URLs, tokens ni credenciales.

Por ejemplo, `operation=ASSIGNMENTS` identifica la descarga de tareas y `operation=SUBMISSION_STATUS` la consulta de estados de entrega. Las advertencias pueden mostrar los códigos numéricos conocidos `1` o `2` y el tipo `course`, `module` o `assignment`. `MONTH_SCHEDULE` corresponde al horario de Intranet del mes. El registro de estado de entregas resume el primer error de una actualización para evitar una entrada por cada tarea. La consulta de red de Flocon sigue necesitando su interceptor: estos diagnósticos no dependen de él.

Referencias: [Flocon 1.10.0](https://github.com/openflocon/Flocon/tree/1.10.0), [explorador de bases de datos](https://openflocon.github.io/Flocon/database/).

## Comprobaciones

| Comprobación | Resultado |
|---|---|
| Android 16 | 14 pruebas instrumentadas aprobadas, 0 omitidas. |
| Conexión | Basadrito registrado en Flocon y consulta SQL en vivo de `personal_agenda` en el esquema anterior; el esquema 5 aún no está comprobado en Android. |
| Distribución | APK `release` compilado y sin clases del SDK Flocon. |
