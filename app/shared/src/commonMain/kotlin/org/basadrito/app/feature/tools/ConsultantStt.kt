package org.basadrito.app.feature.tools

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.StateFlow

/** Ciclo de vida del motor STT local; alimenta el chip de estado de la UI. */
enum class FaseStt {
    NoDisponible,
    NoDescargado,
    Descargando,
    Cargando,
    Lista,
}

/** Última transcripción terminada; el id cambia en cada captura para que la UI reaccione. */
data class Transcripcion(val id: Long, val texto: String)

/**
 * Reconocimiento de voz del consultor: cada plataforma aporta su motor (escritorio: whisper.cpp
 * como proceso local con servidor en 127.0.0.1, mismo patrón de descarga que [ConsultantVoice]). El
 * contrato es de SESIÓN (micrófono encendido/apagado), pensado para el modo llamada: mientras dura
 * la sesión [textoVivo] crece en vivo con lo que se reconoce, y al cerrarse llega la
 * [transcripcion] final.
 */
interface ConsultantStt {
    val fase: StateFlow<FaseStt>

    /** Progreso de descarga 0..1, o null cuando no hay descarga en curso. */
    val progreso: StateFlow<Float?>

    /** Micrófono abierto capturando audio ahora mismo. */
    val escuchando: StateFlow<Boolean>

    /** Sesión cerrada; queda el último trozo por confirmar. */
    val procesando: StateFlow<Boolean>

    /** Texto acumulado de la sesión en curso; se actualiza en vivo y se corrige solo. */
    val textoVivo: StateFlow<String>

    /** Nivel de micrófono 0..1 de la sesión en curso: la UI lo usa para mostrar "te escucho". */
    val nivel: StateFlow<Float>

    /** Última transcripción terminada (null si aún no hubo ninguna). */
    val transcripcion: StateFlow<Transcripcion?>

    /** Deja el motor listo: descarga el modelo si hace falta. Idempotente. */
    fun preparar()

    /** Alterna la sesión de escucha: abre el micro o cierra la sesión en curso. */
    fun alternarEscucha()

    /** Descarta la sesión en curso sin transcribir. */
    fun cancelar()
}

/** Sin motor STT (previews, pruebas, plataformas sin integración todavía). */
object ConsultantSttNulo : ConsultantStt {
    override val fase = kotlinx.coroutines.flow.MutableStateFlow(FaseStt.NoDisponible)
    override val progreso = kotlinx.coroutines.flow.MutableStateFlow<Float?>(null)
    override val escuchando = kotlinx.coroutines.flow.MutableStateFlow(false)
    override val procesando = kotlinx.coroutines.flow.MutableStateFlow(false)
    override val textoVivo = kotlinx.coroutines.flow.MutableStateFlow("")
    override val nivel = kotlinx.coroutines.flow.MutableStateFlow(0f)
    override val transcripcion = kotlinx.coroutines.flow.MutableStateFlow<Transcripcion?>(null)

    override fun preparar() {}

    override fun alternarEscucha() {}

    override fun cancelar() {}
}

/** La pantalla del consultor consume el STT por aquí; cada entrada la aporta. */
val LocalConsultantStt = staticCompositionLocalOf<ConsultantStt> { ConsultantSttNulo }

/** Reutiliza el chip visual de la voz mapeando las fases equivalentes. */
fun FaseStt.comoFaseVoz(): FaseVoz =
    when (this) {
        FaseStt.NoDisponible -> FaseVoz.NoDisponible
        FaseStt.NoDescargado -> FaseVoz.NoDescargado
        FaseStt.Descargando -> FaseVoz.Descargando
        FaseStt.Cargando -> FaseVoz.Cargando
        FaseStt.Lista -> FaseVoz.Lista
    }
