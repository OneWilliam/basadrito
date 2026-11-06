# Datos, DB y persistencia de sesión

## Almacenamiento implementado

| Contenido | Adaptador | Alcance |
|---|---|---|
| Cursos de Moodle y fecha de actualización | Room 2.8.5 / SQLite 2.7.1, módulo `core/database` | Android y JVM; entrada iOS preparada. |
| Créditos, horario, asistencia, docentes, tareas, clases mensuales y agenda propia | Mismo archivo Room, esquema 7 | Separados por cuenta local; se conservan al cerrar sesión. |
| Archivos descargados | Archivos privados y metadatos en Room | Separados por cuenta y curso; la tabla conserva solo el identificador relativo, nombre y tipo. |
| Apariencia claro/oscuro/sistema | Preferencias de plataforma | Independiente de las cuentas y de Room. |
| Token, identidad y cookies | `AndroidSessionStore` | Android: AES-256-GCM y Android Keystore. |
| Sesiones web y datos propios del servidor | Pendiente | BFF y almacenamiento web pospuestos. |

Room no almacena contraseñas, tokens ni cookies. Su archivo Android reside en el directorio privado `noBackupFilesDir`, excluido del respaldo y transferencia. La DB académica no está cifrada por Room: su aislamiento frente a otras aplicaciones depende del almacenamiento privado del sistema. El cifrado de la sesión es una responsabilidad distinta.

El esquema 7 usa una cuenta local, vínculos externos y claves foráneas. Room migra de 5 a 6 y de 6 a 7 conservando los datos. La marca de lista parcial se incorpora en el paso 5 a 6. No existe una ruta desde los esquemas 1 o 2 hasta el esquema actual; los datos anteriores no se eliminan automáticamente.

La [guía de Room KMP](https://developer.android.com/kotlin/multiplatform/room) orienta la configuración. `core/database` declara Android, JVM e iOS; no se introduce Room en los fuentes compartidos que compilan a JS/Wasm. Room exporta los esquemas JSON para registrar sus cambios.

## Archivos y recorrido

| Archivo | Responsabilidad |
|---|---|
| [CoursesRepository](../../core/domain/src/commonMain/kotlin/org/basadrito/app/domain/courses/CoursesRepository.kt) | Modelo propio de cursos, origen y actualización, sin SQL. |
| [AccountOwner](../../core/data/src/commonMain/kotlin/org/basadrito/app/data/cache/AccountOwner.kt) | Identificador local que delimita los datos de una cuenta. |
| [AccountIdentityDao](../../core/database/src/commonMain/kotlin/org/basadrito/app/database/AccountIdentityDao.kt) | Crea y resuelve la cuenta local y su vínculo verificado con Moodle, y borra la cuenta. |
| [CourseCache](../../core/data/src/commonMain/kotlin/org/basadrito/app/data/cache/CourseCache.kt) | Puerto de almacenamiento de cursos. |
| [CoursesRepositoryImpl](../../core/data/src/commonMain/kotlin/org/basadrito/app/data/repository/CoursesRepositoryImpl.kt) | Obtiene el propietario de la sesión activa, consulta caché y Moodle, normaliza y guarda. |
| [AcademicDatabase](../../core/database/src/commonMain/kotlin/org/basadrito/app/database/AcademicDatabase.kt) | Entidades, consultas por propietario y transacciones. |
| [RoomCourseCache](../../core/database/src/commonMain/kotlin/org/basadrito/app/database/RoomCourseCache.kt) | Implementa el puerto y serializa operaciones. |
| [DashboardViewModel](../../app/shared/src/commonMain/kotlin/org/basadrito/app/feature/dashboard/DashboardViewModel.kt) | Observa los cursos de la cuenta y solicita una actualización compartida entre destinos. |
| [AuthRepositoryImpl](../../core/data/src/commonMain/kotlin/org/basadrito/app/data/repository/AuthRepositoryImpl.kt) | Recupera acceso protegido, valida proveedores y decide si permite lectura local. |

La UI llama al ViewModel; este consume el contrato de dominio. El repositorio obtiene el ID local de `AcademicSession` para consultar Room y usa el ID de Moodle únicamente para llamadas al proveedor. Room reemplaza solo la instantánea de esa cuenta en una transacción. El resultado llega a `UiState` con origen, fecha y fallo de actualización; Compose lo representa sin conocer SQL ni tokens.

## Observación y actualización coordinada

`CoursesRepository.observeCourses()` ofrece datos y progreso de actualización de la sesión activa. `CourseCache.observe(owner)` conecta ese contrato con Room. El DAO observa ambas tablas con un único `LEFT JOIN`: cursos y fecha pertenecen a la misma instantánea confirmada. Distingue una instantánea vacía de la ausencia de una descarga y filtra por ID local de cuenta.

Inicio y Cursos conservan sus propios ViewModels y scroll, pero reciben los cambios de la misma DB. La primera entrada solicita `refreshCourses(initial = true)`; tras una descarga correcta, abrir el otro destino reutiliza el resultado. Una actualización manual fuerza otra consulta. Las solicitudes simultáneas comparten el trabajo HTTP, su progreso y los fallos. Un intento fallido permite reintentar; no completa la descarga inicial.

El trabajo pertenece a la conexión autenticada, no al ViewModel que lo pidió. Cancelar un consumidor no interrumpe al otro. Logout cancela el trabajo y la observación deja de entregar sus cursos. Un nuevo login, incluso con el mismo ID, obtiene otra coordinación. Se mantienen las comprobaciones de vigencia antes de guardar y el rollback dentro de la transacción.

Un fallo al guardar conserva el resultado remoto en memoria con un aviso. Si falla la consulta observable, se informa del error y una nueva actualización vuelve a abrir la observación. No hay temporizador, sincronización en segundo plano ni cola de escrituras pendientes.

## Operaciones por funcionalidad

El SQL vive en los DAO de `core/database`; los contratos de pantalla en `core/domain`, y la coordinación con proveedores y caché en `core/data`. El ViewModel no ejecuta SQL ni llama al cliente Moodle/Intranet. Los diagnósticos separan `StorageArea` y `StorageAction`: no hay una constante por combinación de operación y funcionalidad.

Calendario tiene su propio `CalendarRepository`, modelos y consultas por cuenta y mes. Combina horario de Intranet, entregas de Moodle y agenda propia. `PersonalAgendaRepository` realiza las operaciones locales de crear, editar, completar y eliminar tareas/eventos/exámenes. Sus escrituras no pasan por `CoursesRepository`. No hay un servidor de sincronización de eventos propios en esta entrega.

La futura sincronización de escrituras con un servidor necesita una cola persistente, identificadores estables, reintentos e idempotencia, además de una política de conflictos. Eso sigue siendo una propuesta. Hoy las consultas académicas actualizan sus instantáneas locales de forma transaccional y la agenda propia se escribe directamente en Room, también sin conexión.

## Esquema actual

![Cuentas y datos locales en Room](../diagramas/cuentas-room.svg)

| Tabla | Clave primaria | Contenido |
|---|---|---|
| `accounts` | ID local | Código universitario único; no representa una sesión activa. |
| `moodle_identities` | Proveedor + ID externo de usuario | Vínculo único con la cuenta local. |
| `course_snapshots` | ID local de cuenta | Fecha de la última actualización correcta. |
| `courses` | ID local de cuenta + ID externo de curso | Nombre, nombre corto, orden y fechas opcionales de inicio y fin. |
| `academic_snapshots` | ID local de cuenta | Créditos y fechas independientes por fuente. |
| `academic_classes`, `academic_attendance`, `academic_teachers`, `academic_tasks` | Propietario + posición o ID externo | Horario, asistencia, docentes y entregas; relaciones con la instantánea de la cuenta. |
| `calendar_months`, `calendar_classes` | Propietario + mes y posición | Descarga de clases por intervalo, incluida una descarga vacía correcta. |
| `personal_agenda` | ID local de cuenta + UUID | Tareas, eventos y exámenes propios, fecha/hora opcional según tipo y estado de finalización. |

Un resultado correcto sin cursos también tiene una instantánea. Una red fallida sin instantánea se presenta como error. Las fuentes académicas se guardan por separado: una actualización parcial conserva el último resultado correcto de las demás. Ausencia y lista vacía son estados distintos. Las relaciones de Room se consultan en transacciones. Notas detalladas, historial por períodos y archivos adjuntos todavía no tienen persistencia en este esquema.

Las fechas `...AtMillis` son instantes UTC en milisegundos (`Long`/`INTEGER`), no contadores de filas. Las fechas de Moodle `...AtEpochSeconds` usan segundos y lo indican en el nombre. SQLite utiliza enteros con representación de hasta 8 bytes; el número de dígitos no se almacena como texto. Las fechas civiles de agenda usan `AAAA-MM-DD` y horas `HH:mm` en la zona institucional UTC-05. Se comprueban mes, día y hora antes de guardar; no se ordenan fechas con formato dependiente del idioma. [Tipos de SQLite](https://www.sqlite.org/datatype3.html).

Los créditos se calculan con la malla y las aprobaciones explícitas del historial, sin duplicar códigos ni intentos. Los encabezados de ciclo pueden estar fuera de las tablas. Cuando un ciclo identifica una plaza electiva genérica y sus alternativas con igual valor, se cuenta la capacidad de la plaza; las alternativas no aumentan el total y su aprobación se limita a esa capacidad. Equivalencias con créditos diferentes requieren una regla explícita. No se usa el total del mockup como dato institucional. Una fila sin intento ni nota no es un curso aprobado; un intento con resultado desconocido impide afirmar un total aprobado completo. Las entregas con estado desconocido no cuentan como cero pendientes. Las uniones entre Moodle e Intranet usan código exacto, incluidos códigos alfanuméricos de electivos, o nombre normalizado inequívoco sin envoltorios de período/escuela/sección.

La semana usa el calendario institucional publicado para `2026-II`: inicio de clases el 24 de agosto y culminación del semestre el 31 de diciembre de 2026. Son 19 semanas de calendario contando la última parcial; incluye el cierre y no equivale a afirmar 19 semanas lectivas. El intervalo procede del [calendario académico publicado](https://www.facebook.com/photo/?fbid=122262817520168250&set=pcb.122262818240168250), se conserva con procedencia en `InstitutionalAcademicCalendar` y se selecciona únicamente si los cursos identifican un período inequívoco. Otros períodos requieren su entrada verificada; no se reutilizan esas fechas por año. Como alternativa se admiten fechas comunes completas de todos los cursos Moodle. Fuera del intervalo o con períodos mezclados no se inventa una semana actual.

La asistencia usa clases asistidas sobre dictadas. El porcentaje de faltas que reporta Intranet puede usar el total programado, por lo que no se transforma en asistencia restándolo de 100. Sin clases dictadas el porcentaje de asistencia es desconocido. Se respeta el período seleccionado por el proveedor y no se toma la primera opción de una lista como selección vigente.

## Retención y cuentas

Se admite una sesión activa y cachés de varias cuentas. `accounts.id` es un UUID local estable y `universityCode` es único. Tras autenticarse en ambos portales con el código, la identidad Moodle verificada se vincula a la cuenta. La tabla `moodle_identities` impide vincular un mismo ID externo a dos cuentas o dos IDs del mismo servidor a una cuenta. El código por sí solo no concede acceso a la caché: se necesita una sesión autenticada o una recuperación protegida previamente validada.

Las tablas principales referencian el ID local mediante claves foráneas; las clases y el detalle académico dependen de sus instantáneas. No se guarda aún una identidad externa independiente para Intranet: el acceso usa el mismo código institucional autenticado. Ajustes permite elegir una cuenta local o introducir otra; el cambio cierra la sesión activa y requiere autenticarse de nuevo. No se mantienen varias sesiones protegidas simultáneas.

| Acción | Acceso protegido | Caché académica |
|---|---|---|
| Cerrar la app | Se conserva en Android. | Se conserva por cuenta. |
| Cerrar sesión | Se elimina el archivo cifrado y su clave; se invalida la conexión. | Se conserva, bloqueada para la cuenta deslogueada. |
| Ingresar con otra cuenta | Se crea una sesión independiente. | Solo se consulta la del nuevo ID. |
| Volver a una cuenta deslogueada | Exige autenticarse nuevamente. | Se reutiliza la instantánea de su ID. |
| Fallo al actualizar | No ejecuta un borrado global. | Conserva el último resultado correcto. |

La UI no recibe una operación para consultar un ID arbitrario. Las respuestas pendientes comprueban que su conexión sigue vigente antes de publicar o escribir; si cambia durante la transacción SQL, se revierte la sustitución. Al salir se retira la navegación privada y se liberan sus ViewModels. Este aislamiento es una regla de acceso de la aplicación, no cifrado por cuenta: Room conserva los datos sin cifrar en el almacenamiento privado de Android.

La caché no caduca por tiempo en este primer alcance; conserva la fecha de actualización y permite solicitar otra consulta. Ajustes ofrece borrar la cuenta local activa, sus datos relacionados y sus archivos privados en Android, y cerrar su sesión. Como los archivos y SQLite no comparten una transacción, Android registra el borrado pendiente antes de eliminar los datos y vuelve a intentar la limpieza antes del siguiente acceso. Si la limpieza queda pendiente después de cerrar la cuenta, se informa al usuario.

## Recuperación y lectura local

Android guarda token y cookies con [Android Keystore](https://developer.android.com/privacy-and-security/keystore), AES-256-GCM, IV nuevo por escritura y escritura atómica en `noBackupFilesDir`. Los detalles del formato y los secretos permanecen en `data`. No se almacenan contraseñas ni se utiliza Room para recuperar sesiones.

1. `restoreSession()` abre la instantánea protegida y reconstruye el cliente con sus cookies.
2. Comprueba identidad Moodle y acceso a Intranet. Un ID diferente, token rechazado o redirección de login exige autenticarse otra vez.
3. Una evaluación pendiente mantiene su barrera de acceso. Solo un acceso completo permite guardar la autorización para lectura local posterior.
4. Si falla la conexión o hay HTTP 5xx, puede abrirse `LOCAL_ONLY` cuando existe acceso protegido previamente validado y una instantánea del mismo propietario. No se afirma que los proveedores hayan validado la sesión durante esa apertura.
5. Una respuesta desconocida, un fallo al abrir el almacén o datos de otra cuenta no habilitan lectura local. Sin caché propia se ofrece reintentar.
6. En `LOCAL_ONLY`, las consultas de cursos no hacen solicitudes HTTP. Ajustes permite comprobar la conexión para recuperar acceso verificado.

Una caché por sí sola nunca recupera la cuenta después de logout. Un fallo temporal conserva el archivo protegido para reintentar; un acceso rechazado elimina ese archivo y conserva los datos académicos bloqueados. Las cookies mantienen sus restricciones y caducidad absoluta: reiniciar no renueva `Max-Age`.

## Manejo de fallos de almacenamiento

Una lectura sin filas devuelve ausencia; una consulta fallida devuelve un error de almacenamiento. El adaptador Room traduce `SQLiteException` a `CacheStorageException`; la cancelación y las excepciones inesperadas se propagan.

| Fallo | Comportamiento |
|---|---|
| Leer cursos guardados | Se informa del fallo. Si hay conexión, se intenta consultar Moodle. |
| Guardar cursos descargados | Se conservan en pantalla con un aviso de que no quedaron disponibles sin conexión. |
| Leer caché durante recuperación local | Se devuelve un fallo de almacenamiento y se conserva el acceso protegido para reintentar. |
| Guardar acceso protegido | El resultado marca que la sesión no quedó recordada y registra el diagnóstico. |
| Cancelación | Se propaga y no se convierte en ausencia, éxito ni aviso de almacenamiento. |

Los diagnósticos de almacenamiento registran únicamente área, acción y tipo de excepción, sin mensajes originales, rutas, identificadores ni secretos. El diagnóstico de autenticación conserva proveedor, etapa, tipo y estado HTTP. Los fallos de los propios callbacks de diagnóstico no se silencian; la recuperación libera el cliente provisional mediante `finally`, incluso si falla ese callback.

En Android, los diagnósticos de autenticación, almacenamiento y actualización académica llegan al destino común de log4k. Cada actualización académica genera un identificador aleatorio para relacionar sus fallos sin identificar a la cuenta; las advertencias detalladas de Moodle solo incluyen identificadores en compilaciones de depuración.

Autenticación, almacenamiento y datos académicos usan el mismo contrato de eventos. La correlación actual corresponde a cada actualización académica; no vincula todavía todos los flujos de la aplicación. La salida de log4k en ejecución queda pendiente de comprobación.

Escritorio tiene DB y preferencias persistentes, pero su sesión sigue en memoria: al reabrir exige login. iOS tiene composición de DB y preferencias preparada; Keychain y validación de esa plataforma quedan pendientes. La caché iOS usa el directorio de cachés del sistema y puede ser depurada por este.

## Pruebas y evolución

| Pruebas | Verifican |
|---|---|
| Room JVM | Separación de cuentas/proveedores, reapertura, borrado selectivo, instantánea vacía y rollback al cambiar de cuenta. |
| Repositorios con proveedores controlados | Lectura de la cuenta activa, retención ante fallos, rechazo de respuestas tardías y recuperación local solo con acceso protegido propio. |
| Android 16 | Almacén cifrado, reapertura de Room, separación de cuentas y preferencias de apariencia. |

Las descargas en Android se escriben por bloques en archivos privados de la cuenta y se registran en Room al terminar. El límite actual es de 50 MB por archivo; ante cancelación o error se intenta limpiar el temporal. Quedan fuera de este alcance la sincronización en segundo plano y el historial por períodos en Room. El BFF podrá incorporar PostgreSQL cuando necesite datos propios persistentes; no se replica la DB universitaria.

Las pruebas comprueban la cancelación de una descarga, la limpieza de su temporal, el cambio de sesión durante la transferencia y la serialización de una descarga con el borrado de sus archivos. También comprueban la recuperación de borrados pendientes ante fallos simulados del almacén de identidad, la sesión protegida y la limpieza de archivos. Estas pruebas no simulan una interrupción abrupta del proceso ni todos los fallos posibles de Room.
