# Apariencia y componentes compartidos

La app ofrece Claro, Oscuro y Usar el sistema. La elección es una preferencia del dispositivo y no pertenece a una cuenta ni a Room. Android utiliza SharedPreferences, escritorio Preferences e iOS NSUserDefaults. La presentación recibe `AppearancePreferences` desde su contenedor.

## Referencia de diseño

Se usan los modos Light/Dark de la colección `Colores` y los mockups móviles del diseño del producto. Las variantes Neutra/Cálida/Fría de la colección de paletas son una selección diferente y todavía no tienen un control en la app.

| Rol | Claro | Oscuro |
|---|---|---|
| Fondo | `#FFFFFF` | `#111113` |
| Superficie | `#FFFFFF` | `#1E1E25` |
| Superficie elevada | Material claro | `#28282E` |
| Texto principal | `#141416` | `#F7F7F8` |
| Texto secundario | `#55565C` | `#B0B0B8` |

Los colores de texto secundarios se ajustan para legibilidad. El modo oscuro mantiene los inputs claros del mockup de acceso y utiliza roles específicos para texto y placeholder sobre ellos. El fondo blanco literal de la variante oscura de Cursos se sustituye por el rol oscuro de fondo, coherente con los demás destinos.

## Ubicación del código

| Archivo | Responsabilidad |
|---|---|
| [BasadritoTheme](../../app/shared/src/commonMain/kotlin/org/basadrito/app/designsystem/BasadritoTheme.kt) | Resuelve sistema/claro/oscuro y proporciona los roles Material. |
| [AppearancePreferences](../../app/shared/src/commonMain/kotlin/org/basadrito/app/designsystem/AppearancePreferences.kt) | Contrato observable de preferencia. |
| [FeatureHeader](../../app/shared/src/commonMain/kotlin/org/basadrito/app/designsystem/FeatureHeader.kt) | `FeatureScreen` fija los controles; `FeatureBackdrop` dibuja el fondo que se desplaza con el contenido. |
| [DarkBrandMark](../../app/shared/src/commonMain/kotlin/org/basadrito/app/designsystem/DarkBrandMark.kt) | Geometría y relleno angular del logotipo oscuro dibujados con primitivas nativas. |
| [SettingsScreen](../../app/shared/src/commonMain/kotlin/org/basadrito/app/feature/settings/SettingsScreen.kt) | Identidad, selección de apariencia, estado de acceso y logout. |

Las superficies, etiquetas y barra inferior consumen roles del tema. Los adornos, acentos de curso y paneles de onboarding conservan sus colores de marca. No se utilizan URLs de assets en ejecución. Las ilustraciones existentes de bienvenida/onboarding se conservan; sus variantes ilustradas oscuras siguen pendientes.

Cambiar apariencia actualiza la composición sin recrear la pila ni sus ViewModels. Android adapta también el contraste de las barras del sistema.

### Ventana de Windows

Escritorio conserva el marco nativo de Windows (`undecorated = false`), incluidos bordes, sombra y redimensionado. La barra de título del sistema se sustituye por contenido de la app: solo quedan los controles nativos de minimizar, maximizar/restaurar y cerrar superpuestos, con fondo transparente en reposo y contraste según el tema. No se añade una franja superior vacía; la cabecera reserva únicamente el ancho de los controles.

La ejecución y los paquetes de escritorio usan JetBrains Runtime 25 mediante el toolchain de Gradle. Gradle lo descarga si no encuentra una instalación compatible; la dependencia `jbr-api` por sí sola no habilita estas decoraciones en otros JDK. Ejecuta `:app:desktopApp:run` y reinicia cualquier instancia anterior para aplicar el cambio de runtime.

## Pantallas conectadas

Inicio presenta identidad, progreso académico, cursos y tareas. Cursos añade búsqueda por nombre, nombre corto o docente y tarjetas reutilizables. La actualización se solicita desde Inicio; ambos destinos conservan la última instantánea ante un fallo. Ajustes permite volver a comprobar la conexión cuando el acceso es exclusivamente local.

La cabecera se comparte entre los destinos de escritorio. En Inicio, la campana abre el centro de avisos; Herramientas abre Más herramientas. Créditos, horarios, docentes, asistencia y pendientes consumen los contratos de datos disponibles; un dato desconocido se representa como tal.

La composición se contrasta con Inicio, Cursos y Ajustes. Inicio sitúa el resumen dentro del bloque decorado y ofrece una fila horizontal de cursos; Cursos integra el buscador en la cabecera desplazable; Ajustes superpone el perfil al fondo y agrupa apariencia y cuentas vinculadas. El degradado oscuro tiene los tonos propios de esos mockups.

La flecha, el título y notificaciones permanecen fijos al hacer scroll. El fondo de color, buscador y tarjetas se desplazan. Al desplazarse, una superficie opaca mantiene legibles los controles. La barra inferior permanece en el contenedor de navegación. Las opciones Claro/Oscuro/Sistema se abren desde la fila Modo oscuro para conservar las tres posibilidades.

Inicio sigue las vistas contraída y extendida del diseño: resumen compacto, tarjetas de próxima clase y dos tareas iniciales; la flecha amplía la tarjeta y su fondo para mostrar créditos, promedio, asistencias y próximas evaluaciones. Las tarjetas de Inicio no reutilizan el detalle de Cursos. El promedio, créditos en curso, visualizador de malla y simulación siguen pendientes de sus contratos completos; se muestran sin cifras inventadas y sus accesos todavía no operativos se deshabilitan.

La semana usa el calendario institucional cuando el período de los cursos es inequívoco; como alternativa, requiere fechas comunes completas de Moodle. Los detalles y límites están en [datos y persistencia](datos-y-persistencia.md). La vista extendida ofrece el porcentaje de asistencia calculado con asistidas/dictadas y acceso a Cursos y Calendario.

El modal de notificaciones incluye Todas/Tareas/Avisos, contador y marcado de lectura. Los avisos actuales se derivan de tareas con entrega próxima y clases que comienzan en la siguiente hora. El estado de lectura es guardable dentro del destino de la cuenta; no es un historial persistente ni un servicio push. No se generan advertencias de asistencia sin reglas de riesgo aprobadas.

Los recordatorios de tareas y clases también pueden solicitar una notificación del sistema mientras la sesión académica está activa y el proceso de la aplicación sigue ejecutándose. Android solicita permiso cuando corresponde y usa un canal propio; en escritorio se utiliza la bandeja del sistema cuando está disponible. La entrega se deduplica por cuenta y recordatorio. Los avisos de errores permanecen en el centro de la aplicación. Todavía no se programan recordatorios para cuando el proceso está cerrado, ni hay sincronización de lectura con las notificaciones del sistema.

Cursos añade filtros Todos/Hoy/Con pendientes y búsqueda por docente. Sus tarjetas muestran aula, marcadores L/M/X/J/V/S, pendientes, entregas vencidas y asistencia. Los marcadores se activan con el horario semanal de Intranet y la unión inequívoca con el curso Moodle; se normalizan el código, los prefijos institucionales y las secciones entre paréntesis o al final del nombre. El nombre corto Moodle `año.semestre.código+sección` se descompone antes de comparar códigos: la letra de sección no forma parte del código curricular. Los marcadores usan una altura de línea propia para centrar la letra dentro del círculo. Calendario incluye mes compacto con puntos por origen, selección de día, tarjetas de actividad y filtros Todo/Académico/Universidad/Mis eventos. Universidad permanece deshabilitado hasta integrar su fuente. El botón Agregar evento queda fijo; la actualización se abre desde los controles de filtros. La agenda permite administrar tareas, eventos y exámenes personales. Las tareas propias también se administran desde Inicio. Los ajustes de paleta, preferencias de notificación e idioma siguen pendientes. Las fuentes institucionales de eventos y los recordatorios necesitan su definición de datos y reglas.

La versión web y el BFF se posponen. La separación entre secciones, pila y contenedor visual permite reutilizar los destinos en una presentación web.

## Escritorio

Las pantallas de escritorio se implementan con un ancho de referencia de 1440 × 1024 y se adaptan desde 840 dp: cabecera con marca, buscador y perfil; rieles de tema, navegación y sesión; y contenido con scroll propio.

| Pantalla | Código |
|---|---|
| Inicio v2 | `feature/dashboard/HomeDesktop.kt` |
| Notificaciones | `feature/dashboard/HomeNotifications.kt` |
| Cursos · cuadrícula / lista | `feature/dashboard/DashboardScreen.kt` |
| Curso · Notas / Asistencia / Aula virtual | `feature/dashboard/CourseDetailDesktop.kt` |
| Más herramientas | `feature/tools/ToolsScreens.kt` |
| Promedios | `feature/averages/AveragesScreen.kt` |
| Promedios · Curso · Meta automática | `feature/averages/AveragesScreen.kt` y `TargetPlanning.kt` |
| Mapa AR | `feature/tools/CampusMapScreen.kt` |
| Consultor | `feature/tools/ConsultantScreen.kt` |
| Calendario | `feature/calendar/CalendarRoute.kt` |
| Agregar evento | `feature/agenda/PersonalItemEditor.kt` |
| Ajustes | `feature/settings/SettingsScreen.kt` |

Las primitivas compartidas viven en `designsystem/DesktopUi.kt` y `DeskIcons.kt`; las pantallas consumen roles de `LocalGlassPalette` y no redefinen radios ni tipografía. El swatch de color seleccionado de la colección de paletas no es una pantalla: se representa en Ajustes como selector de paleta, todavía sin temas alternativos aplicables.

Los límites de datos se muestran explícitamente y no se rellenan con valores simulados: el desglose Teoría/Laboratorio de asistencia no existe en el dominio; Intranet no publica el historial semanal ni permite marcar asistencia; las evaluaciones se aproximan con la primera tarea pendiente; el recordatorio del editor de agenda no se persiste; y las fuentes Universidad, Comunidades, idioma y paletas alternativas permanecen deshabilitadas con su estado visible. La meta por curso se calcula y se conserva solo durante la sesión.

## Comprobaciones

| Comprobación | Alcance |
|---|---|
| Contraste de roles | Texto oscuro, errores, botones e inputs claros con relación mínima de 4.5:1 en los pares comprobados. |
| Preferencias Android | La elección se recupera desde otra instancia. |
| Navegación y apariencia | Cambiar tema conserva destino, ViewModel y scroll de Cursos. |

La compilación y ejecución de iOS siguen pendientes.

El desplazamiento cambia la cabecera solo al pasar entre el inicio y el contenido desplazado; no vuelve a ordenar cursos ni construir avisos por cada píxel. Estos cálculos se conservan hasta cambiar sus entradas. Calendario agrupa las actividades por fecha y compone las filas visibles con claves estables. El scroll no dispara solicitudes de actualización.

La descomposición del nombre corto Moodle con sección está cubierta por pruebas JVM e instrumentadas. En Android 16 se comprueba el nombre corto completo, el día seleccionado, un día sin selección, el aula y la asistencia; también se revisa el centrado de los marcadores.
