# Basadrito



Aplicación para consultar y organizar la vida académica de estudiantes de la Universidad Nacional Jorge Basadre Grohmann. Integra información de Moodle e Intranet y busca ofrecer una experiencia clara para cursos, notas, asistencia y calendario.

## Contenido

- [Estado y alcance](#estado-y-alcance)
- [Arquitectura](#arquitectura)
- [Estructura del proyecto](#estructura-del-proyecto)
- [Estrategia de datos y DB](#estrategia-de-datos-y-db)
- [Tecnologías y herramientas](#tecnologías-y-herramientas)
- [Comenzar](#comenzar)
- [Formato del código](#formato-del-código)
- [Pruebas y contribuciones](#pruebas-y-contribuciones)
- [Documentación](#documentación)

## Estado y alcance

El proyecto está en desarrollo. La base de autenticación Moodle/Intranet, la sesión en memoria, la herramienta de comprobación y las pruebas funcionan en JVM.

| Área | Estado |
|---|---|
| Autenticación y comprobación de perfil | Implementadas y probadas en JVM. |
| Herramienta de integración por consola | Disponible para acceso, perfil y consulta de cursos. |
| Navegación compartida | Navigation 3, barra inferior nativa en compacto y rieles de escritorio; Inicio, Cursos, Herramientas, Calendario y Ajustes, con detalle de curso, promedios, mapa y consultor. |
| Recuperación protegida de sesión | Implementada en Android con token/cookies cifrados y validación al abrir. |
| Caché académica local | Cursos persistidos con Room por cuenta; lectura local y actualización. |
| Apariencia | Claro, oscuro y sistema, con preferencia persistente. |
| Escritorio e iOS | Entradas con composición de dependencias; sesión en memoria. Escritorio compilado con los destinos de 1440 × 1024; iOS pendiente de validar en macOS. |
| Web/BFF | Implementación posterior. |

## Arquitectura

**Clean Architecture** define los límites y la dirección de dependencias. **MVVM** organiza la presentación. Las pantallas se agrupan por funcionalidad —autenticación, inicio, cursos, notas, asistencia y calendario— dentro de la UI compartida.

![Dependencias de los módulos](docs/diagramas/dependencias.svg)

`domain` define modelos y contratos propios. `data` implementa esos contratos con HTTP, parsers, sesión y almacenamiento. `shared` representa pantallas y estado. Las entradas de plataforma ensamblan las implementaciones y las entregan por constructor; la UI trabaja con contratos de dominio.

Android y escritorio usarán integración directa con los proveedores. Web consumirá una API propia mediante un **BFF** —servidor que adapta los servicios al cliente web— con sesiones aisladas por usuario.

### De una acción a los datos

![Recorrido de consulta y actualización de pantalla](docs/diagramas/recorrido-consulta.svg)

El ViewModel transforma acciones en operaciones y resultados en `UiState`. El repositorio decide cómo consultar, actualizar y conservar los datos. Con caché, la DB local permitirá observar una instantánea y mantenerla cuando falle una actualización remota. Los formatos originales se convierten a modelos propios dentro de `data`.

<details>
<summary>Vista axonométrica de las responsabilidades</summary>

![Presentación, dominio y datos](docs/diagramas/capas.svg)

Las flechas del mapa de dependencias definen sus conexiones; la posición de estas capas no representa el orden de ejecución.

</details>

Consulta [arquitectura](docs/arquitectura.md) para composición, navegación, comunicación entre plataformas y reglas de sesión.

## Estructura del proyecto

```text
app/
  androidApp/       arranque y composición Android
  desktopApp/       arranque y composición JVM
  webApp/           arranque del navegador
  iosApp/           entrada iOS
  shared/           features, ViewModels, UiState, navegación y diseño
core/
  domain/           modelos, contratos y reglas independientes
  data/             HTTP, proveedores, repositorios y almacenamiento
server/             API propia y composición del BFF
tools/
  integration-probe/ comprobación manual de las integraciones
docs/               arquitectura, guías, diseño y diagramas
```

Cada módulo KMP tiene su `src/commonMain` y fuentes específicas como `androidMain` o `jvmMain`. Estos conjuntos indican dónde puede compilar el código; los paquetes y contratos delimitan responsabilidades. `core` es un directorio agrupador: las dependencias apuntan a `:core:domain` o `:core:data`.

Por lo que se siguen los siguientes lineamentos.

| Funcionalidad| Nombre del módulo |
|---|---|
| Una regla o contrato de consulta | `core/domain` |
| Un endpoint, DTO, parser o repositorio concreto | `core/data` |
| Una pantalla, evento o estado | `app/shared/feature/<feature>` |
| Un componente visual reutilizable | `app/shared/designsystem` |
| Un motor HTTP, permisos o apertura de DB | Composición y fuentes de la plataforma |
| Una ruta HTTP de Basadrito | `server` |

La [guía de estructura KMP](docs/estructura-del-proyecto.md) desarrolla el árbol y el uso de `expect`/`actual`.

## Estrategia de datos y DB

![Almacenamiento previsto y límites de los datos](docs/diagramas/persistencia.svg)

La persistencia se incorporará por responsabilidad:

- **Caché académica local:** Room/SQLite conserva cursos de Moodle por proveedor e ID de cuenta, con fecha de actualización. El módulo nativo/JVM está separado de los fuentes JS/Wasm; web tendrá su adaptador cuando lo necesite.
- **Sesión:** Android conserva tokens y cookies con AES-256-GCM y una clave de Keystore, en un archivo privado excluido de copias de seguridad. Al abrir comprueba Moodle e Intranet; permite reintentar ante falta de conexión y solicita login si el acceso dejó de ser válido. No guarda contraseñas. La persistencia de otras plataformas sigue pendiente.
- **Preferencias:** tema y filtros pequeños usarán un almacén de preferencias.
- **Datos propios del BFF:** SQLite se preve cuando existan requisitos de persistencia del servicio, como preferencias entre dispositivos o recordatorios.

La UI muestra origen y antigüedad, permite actualizar y conserva la última instantánea ante un fallo de red. El acceso inicial exige ambos proveedores. Android permite lectura local con acceso protegido previamente validado y caché propia. Cerrar sesión elimina el acceso y conserva bloqueados los cursos de esa cuenta.

Consulta [datos y persistencia](docs/diseno/datos-y-persistencia.md) para esquema inicial, elección de librería, actualización y pruebas previstas.

## Tecnologías y herramientas

| Tecnología / herramienta | Uso | Situación |
|---|---|---|
| Kotlin Multiplatform | Compartir contratos, lógica y adaptadores compatibles | Configurado. |
| Compose Multiplatform + lifecycle | UI declarativa, estado y ViewModels | Base configurada; conexión por features en desarrollo. |
| Ktor Client + kotlinx.serialization | HTTP y conversión de JSON | Integración JVM disponible. |
| Coroutines y Flow | Operaciones asíncronas y estado observable | Coroutines utilizadas; observación de caché prevista. |
| Gradle Wrapper y catálogo de versiones | Compilación y dependencias reproducibles | Configurados. |
| kotlin.test, coroutines-test y Ktor MockEngine | Pruebas de reglas, coordinación y protocolo controlado | Pruebas JVM disponibles. |
| Spotless + ktfmt | Formato único de `.kt` y `.kts`, incluidos los scripts Gradle | Configurado; `check` incluye `spotlessCheck`. |
| Integration probe + dotenv | Comprobar los proveedores desde consola | Disponible. |
| DevTools / Network | Analizar formularios, solicitudes y redirecciones | Herramienta de investigación. |
| ADB y emulador/dispositivo | Instalar y observar Android | Necesarios al ejecutar la app. |
| Diseño visual | Flujos, componentes y pantallas | Referencia del producto. |
| Room / SQLite | Caché y consultas por cuenta | Cursos persistidos en Android/JVM; esquema inicial versionado. |
| GitHub Actions | Repetir comprobaciones de build y pruebas | Planificado. |
| WorkManager | Sincronización Android que deba sobrevivir al cierre | Previsto si el requisito lo necesita. |
| Docker Compose y cliente PostgreSQL o SQLite | Entorno local de servicios del BFF | Previstos cuando se incorpore esa persistencia. |

Las librerías se eligen comprobando plataformas y compatibilidad con el catálogo. Empezamos con composición manual e inyección por constructor; incorporaremos otras herramientas cuando resuelvan una necesidad concreta.

## Comenzar

Necesitas un JDK compatible con el wrapper y Android SDK con plataforma **37** para ensamblar Android. La configuración local comprobada y las versiones están en [entorno de desarrollo](docs/desarrollo/entorno.md). Usa el wrapper incluido en el repositorio.

Desde PowerShell, en la raíz:

```powershell
.\gradlew.bat :core:data:jvmTest :tools:integration-probe:classes
.\gradlew.bat :app:androidApp:assembleDebug
```

El primer comando ejecuta las pruebas JVM y compila el probe. El segundo genera el APK debug. Para instalar, conecta un dispositivo o inicia un emulador:

```powershell
adb devices
.\gradlew.bat :app:androidApp:installDebug
```

### Comprobar las integraciones

Copia `.env.example` a `.env` en la raíz y completa tus credenciales localmente. Después:

```powershell
.\gradlew.bat :tools:integration-probe:run
```

El probe informa acceso a Moodle/Intranet, comprobación del perfil y resultado de cursos. Su salida distingue fallos de integración aunque Gradle termine correctamente. `classes` solo compila; `run` ejecuta. Los archivos `.env` y `local.properties` permanecen fuera de Git.

## Formato del código

El repositorio usa **Spotless** con **ktfmt** (estilo `kotlinlang`) como único formateador. Cubre todos los archivos `.kt` de `src/` en cada módulo y todos los `*.gradle.kts`, incluidos los `build.gradle.kts` de los módulos y los scripts de la raíz.

La configuración vive una sola vez en el `build.gradle.kts` de la raíz y se replica en los subproyectos, así que un módulo nuevo queda cubierto sin configuración extra. Se eligió `kotlinlangStyle` porque el repositorio ya usa 4 espacios y 100 columnas y `gradle.properties` declara `kotlin.code.style=official`; el estilo de Google (2 espacios) no correspondía.

```powershell
.\gradlew.bat spotlessApply   # reescribe los archivos
.\gradlew.bat spotlessCheck   # solo verifica, sin escribir
```

`spotlessCheck` forma parte de `check`, de modo que `.\gradlew.bat check` falla si el código no está formateado. Antes de abrir un cambio, ejecuta `spotlessApply` y revisa que el diff solo contenga formato. Se excluyen `build/`, `.gradle/`, `**/build/**` y los archivos `*.generated.kt`.

## Pruebas y contribuciones

Para contribuir, entrega una funcionalidad o corrección revisable: describe su comportamiento, añade pruebas de sus reglas y errores, y actualiza el documento afectado. Mantén los contratos independientes de formatos externos y evita imports de implementaciones de `data` en las pantallas y ViewModels compartidos. Antes de entregar, ejecuta `spotlessApply` para que el cambio llegue ya formateado.

La [estrategia de calidad](docs/desarrollo/calidad.md) distingue pruebas de dominio, repositorio, parser, DB, ViewModel y UI. La comprobación manual complementa las pruebas automáticas; no las sustituye. Las fixtures y registros deben estar anonimizados y sin tokens, cookies o contraseñas.

## Documentación

| Documento |Contenido |
|---|---|
| [Arquitectura](docs/arquitectura.md) | Entender límites, composición, navegación y plataformas. |
| [Estructura KMP](docs/estructura-del-proyecto.md) | Ubicar código y comprender conjuntos de fuentes. |
| [Entorno](docs/desarrollo/entorno.md) | Configurar JDK/SDK y ejecutar comandos. |
| [Datos y persistencia](docs/diseno/datos-y-persistencia.md) | Entender DB, caché, recuperación y sincronización. |
| [Apariencia](docs/diseno/apariencia.md) | Tema, preferencias y componentes compartidos. |
| [Autenticación](docs/integraciones/autenticacion.md) | Seguir el flujo Moodle/Campus/Intranet y sus pruebas. |
| [Calidad](docs/desarrollo/calidad.md) | Diseñar pruebas y revisar evidencia. |
| [Diseño y trazabilidad](docs/diseno/proceso-y-trazabilidad.md) | Relacionar requisitos, OOHDM, interfaz, implementación y pruebas. |

Los diagramas siguen el estilo de [diagram-design](https://github.com/cathrynlavery/diagram-design). Cada SVG tiene su HTML editable en la misma carpeta.
