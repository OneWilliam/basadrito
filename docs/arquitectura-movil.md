# Arquitectura móvil — diseño de la arquitectura

Esta es la arquitectura objetivo de Basadrito para cubrir los requerimientos del cliente móvil. Integra la consulta académica, la organización personal, el consultor universitario, el campus y las comunidades. Describe la planificación del sistema completo dentro de ese alcance; no es un inventario de funciones implementadas. Las decisiones de código y su validación se consultan en [arquitectura](arquitectura.md).

![Diseño objetivo de la arquitectura móvil](diagramas/arquitectura-movil.svg)

[Abrir la lámina en HTML](diagramas/arquitectura-movil.html). El SVG es vectorial y puede incluirse en un informe. El HTML es su fuente visual y utiliza fuentes del sistema para abrirse sin conexión.

## Alcance y lectura

El contorno agrupa lo que se ejecuta en Android. Fuera se representan los proveedores universitarios y los servicios necesarios de Basadrito. El cliente web, la aplicación de escritorio y su despliegue quedan fuera de esta vista. Los contratos y la presentación compartida permiten adaptar otras entradas móviles sin trasladar dependencias Android al dominio.

Las flechas continuas expresan uso de una capacidad; las de red expresan comunicación HTTPS. La flecha discontinua indica que los repositorios implementan contratos del dominio. No es un diagrama de secuencia: las respuestas, emisiones de estado y todos los enlaces de construcción no se dibujan como flechas adicionales.

## Componentes y responsabilidades

| Componente | Responsabilidad y ubicación |
|---|---|
| Presentación | `app/shared`: pantallas Compose, navegación, ViewModels y estado unidireccional. Las funcionalidades se agrupan por capacidad. La UI no consulta HTTP ni SQL directamente. |
| Dominio | `core/domain`: modelos, contratos y reglas de promedios, simulación, avance curricular, asistencia, calendario y consultor. No depende de Compose, Ktor, Room ni de un motor de IA. |
| Repositorios y coordinación | `core/data`: composición de fuentes, normalización, sincronización, actualización parcial y aislamiento de cuenta. Las capacidades tienen contratos separados; no se concentran en un repositorio universal. |
| Adaptadores de datos | `core/data`: Moodle, Intranet y API propia; clientes HTTP, DTO, parsers y descarga de recursos. Preservan origen, período y fechas al producir modelos propios. |
| Servicios Android | Entrada y fuentes Android: construcción de dependencias, permisos, ciclo de vida, notificaciones, ubicación, cámara/AR, archivos y preferencias. Las capacidades de plataforma se exponen mediante contratos. |
| Persistencia | `core/database` implementa los puertos SQL de datos académicos y propios. La sesión protegida usa un adaptador distinto; corpus, índice y modelos se gestionan como archivos/índices versionados, no como blobs dentro de las tablas académicas. |
| Consultor normativo | Coordina recuperación de evidencia, ejecución del modelo y respuesta con citas mediante contratos. Puede seleccionar un ejecutor local o un servicio remoto sin cambiar la pantalla. |
| Fuentes universitarias | Moodle, Intranet y el inventario aprobado de documentos oficiales. Las consultas académicas del cliente móvil pueden acceder directamente a sus adaptadores. |
| Servicios de Basadrito | API para los datos propios que requieran un servidor: comunidades, distribución del catálogo del campus, paquetes del consultor y entrega remota de avisos. Puede alojar o delegar la ejecución remota del consultor. Son responsabilidades lógicas; no implican un microservicio por cada función. |

## Relación con los requerimientos

La tabla agrupa requerimientos por capacidad para mantener legible la lámina. No asigna identificadores de un catálogo nuevo ni introduce estados de implementación.

| Capacidad requerida | Componentes que la resuelven | Regla de diseño |
|---|---|---|
| Acceso académico y recuperación de sesión | Presentación, autenticación, adaptadores universitarios y almacén protegido | Validar identidad y acceso por proveedor; recuperar o solicitar autenticación según el estado. No entregar tokens a la presentación. |
| Perfil, cursos, notas y resumen por período | Presentación, dominio, repositorios académicos y adaptadores | Normalizar fuentes, conservar procedencia y presentar éxito parcial, vacío, error y reintento. |
| Promedios y simulación sin conexión | Reglas de dominio y datos locales | Utilizar fórmulas y redondeo aprobados; las hipótesis no alteran las notas oficiales. |
| Asistencia y riesgo académico | Repositorio de asistencia, reglas de dominio y notificaciones | Separar cálculo del riesgo, detección del cambio y entrega del aviso; aplicar reglas por modalidad. |
| Malla, créditos y avance curricular | Dominio, repositorio curricular, Room y presentación | Identificar el plan vigente, prerrequisitos, equivalencias y repeticiones sin doble contabilización. |
| Calendario y tareas propias | Contratos de calendario/agenda, repositorios y Room | Unificar clases, entregas, exámenes y eventos con fuente, zona horaria y deduplicación; conservar los elementos propios por cuenta. |
| Alertas y recordatorios configurables | Preferencias por cuenta, reglas temporales, servicios Android y entrega remota | Diferenciar permisos del sistema, preferencias y canales. La recepción de una notificación no equivale a haber detectado un cambio en la fuente. |
| Consulta local y sincronización | Repositorios, Room y ejecución de plataforma | Conservar instantáneas por cuenta, origen y fecha; definir retención, datos incluidos y comportamiento sin caché. |
| Materiales y sílabos | Adaptadores de descarga y servicios de archivos | Asociar el recurso al curso correcto y manejar descarga, apertura, almacenamiento y errores de plataforma. |
| Consultor universitario con IA | Contrato de consultor, corpus oficial, recuperación y ejecutor local/remoto | Responder con fuentes verificables y contemplar ausencia de evidencia, documentos obsoletos y consultas fuera de alcance. |
| Mapa del campus y realidad aumentada | Presentación, catálogo geográfico y adaptadores de ubicación/cámara/AR | Usar puntos validados y proporcionar el recorrido alternativo acordado cuando falten permisos o soporte AR. |
| Comunidades | Presentación, contrato de comunidades y servicio propio | Implementar las operaciones y permisos que se aprueben; membresía, publicación y moderación no se presuponen. |
| Navegación, onboarding, idioma y apariencia | Presentación, sistema de diseño, recursos y preferencias | Compartir componentes, conservar estado de navegación y ofrecer retroalimentación accesible. Validar recorridos y tamaños acordados. |
| Seguridad, calidad y disponibilidad | Todos los límites y adaptadores | Aislar cuentas, evitar secretos en registros, probar transformación de fuentes y medir disponibilidad y tiempos con un protocolo reproducible. |

## Consultor: modelo local o alojado

El contrato devuelve respuesta, evidencias con documento/fragmento/versión y estado del resultado. El motor de generación es intercambiable; no se fija todavía un proveedor, familia de modelos ni SDK. La inferencia en el dispositivo es técnicamente posible; su viabilidad para el producto debe medirse con el modelo, corpus y dispositivos seleccionados. Véase la [documentación de inferencia local de Google AI Edge](https://developers.google.com/edge/mediapipe/solutions/genai/llm_inference).

| Ejecución | Recorrido | Dependencias |
|---|---|---|
| Local | Consulta → recuperación del índice local → contexto con evidencias → modelo ligero → respuesta y citas | Modelo compatible y corpus descargados, memoria y espacio suficientes. Puede funcionar sin red mientras esos recursos estén disponibles. |
| Remota | Consulta → API del consultor → recuperación del corpus del servidor → modelo alojado → respuesta y citas | Conexión, autorización del servicio, disponibilidad y política de datos. El proveedor y sus claves se administran en el servidor. |

La selección local/remota pertenece a la configuración del consultor. Un fallo de ejecución local no debe convertirse en un envío remoto implícito. Si no hay un modelo compatible, puede ofrecerse búsqueda documental con fuentes o el modo remoto configurado. La conversación no necesita incorporar calificaciones, contraseñas ni sesiones universitarias para consultar normativa pública.

El conocimiento normativo se apoya en recuperación de documentos —RAG— para conservar trazabilidad y permitir actualizaciones del corpus. Ajustar un modelo con ejemplos del dominio es una opción adicional para mejorar su comportamiento, no el mecanismo que acredita vigencia o exactitud de una norma. El entrenamiento, ajuste y cuantización se realizan fuera de la app; al dispositivo llega el artefacto preparado.

La preparación contempla inventario oficial, extracción, fragmentación, indexación, evaluación y publicación de paquetes versionados. Deben comprobarse licencia, procedencia, integridad y compatibilidad del modelo/índice antes de activarlos. La actualización conserva una versión utilizable si la descarga o validación falla. Se mide respuesta en español, recuperación y fidelidad de citas, memoria, tamaño, tiempo de carga y latencia; no se promete una huella concreta sin esas pruebas.

## Recorridos principales

1. **Consulta académica:** pantalla → ViewModel → contrato → repositorio → fuente universitaria. Los datos normalizados actualizan la instantánea transaccional de la cuenta; la observación publica el estado de pantalla.
2. **Operación propia:** pantalla → contrato de agenda → repositorio → Room. Una futura sincronización con servidor requiere identificadores estables, cola persistente, reintentos y política de conflictos.
3. **Aviso:** detectar cambio o vencimiento → evaluar reglas → consultar preferencias y permiso → programar aviso local o solicitar entrega remota. El mecanismo de detección y las restricciones de segundo plano forman parte del diseño, no los resuelve por sí solo un proveedor push.
4. **Consulta normativa:** pantalla → contrato de consultor → recuperar evidencias → ejecutar motor local/remoto → devolver respuesta con fuentes o resultado sin evidencia suficiente.
5. **Campus/comunidades:** pantalla → contrato de capacidad → repositorio → catálogo/servicio. Los permisos y las capacidades Android se resuelven mediante adaptadores; no se incorporan al núcleo académico.

## Decisiones que necesitan definición detallada

La arquitectura reserva los componentes, pero quedan por concretar las fórmulas oficiales y equivalencias, umbrales de asistencia, fuentes de eventos, permisos de comunidades, cobertura geográfica/AR y corpus/modelo del consultor. Los objetivos temporales de sincronización y avisos necesitan condiciones de medición, mecanismo de detección y evaluación de restricciones de plataforma. Esta vista no elige proveedores ni promete prestaciones todavía no medidas.

La apariencia es una preferencia del dispositivo; los avisos y datos propios se asocian a la cuenta. Cerrar sesión invalida el acceso protegido y cancela su trabajo. Conservar datos locales no autoriza a otra identidad a consultarlos.
