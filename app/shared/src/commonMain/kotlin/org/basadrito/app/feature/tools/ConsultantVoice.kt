package org.basadrito.app.feature.tools

import kotlinx.coroutines.flow.StateFlow

/** Ciclo de vida del motor de voz local; alimenta el chip de estado de la UI. */
enum class FaseVoz {
    NoDisponible,
    NoDescargado,
    Descargando,
    Cargando,
    Lista,
}

/**
 * Voz del consultor: cada entrada de plataforma aporta su motor de TTS local. El contrato es mínimo
 * a propósito; el STT llegará como contrato aparte cuando exista el modelo de voz. Nada aquí sabe
 * de Android ni de escritorio.
 */
interface ConsultantVoice {
    /** Fase observable; [FaseVoz.Lista] habilita los botones de la UI. */
    val fase: StateFlow<FaseVoz>

    /** Progreso de descarga 0..1, o null cuando no hay descarga en curso. */
    val progreso: StateFlow<Float?>

    /** Deja el motor listo: descarga e inicializa si hace falta. Idempotente. */
    fun preparar()

    fun hablar(texto: String)

    fun enterChat() {}
    fun leaveChat() { detener() }
    fun detener()
}

/** Sin motor de voz (previews, pruebas, plataformas sin integración todavía). */
object ConsultantVoiceNula : ConsultantVoice {
    override val fase = kotlinx.coroutines.flow.MutableStateFlow(FaseVoz.NoDisponible)
    override val progreso = kotlinx.coroutines.flow.MutableStateFlow<Float?>(null)

    override fun preparar() {}

    override fun hablar(texto: String) {}

    override fun detener() {}
}

/** La pantalla del consultor consume la voz por aquí; cada entrada la aporta. */
val LocalConsultantVoice =
    androidx.compose.runtime.staticCompositionLocalOf<ConsultantVoice> { ConsultantVoiceNula }
