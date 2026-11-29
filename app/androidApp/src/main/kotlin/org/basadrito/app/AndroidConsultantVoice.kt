package org.basadrito.app

import android.content.Context
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.basadrito.app.feature.tools.ConsultantVoice
import org.basadrito.app.feature.tools.FaseVoz
import java.util.Locale

/**
 * Voz del consultor con el motor TTS del sistema: sin descargas y ya instalado
 * en Android. Preferimos español de Perú y caemos al español genérico si el
 * dispositivo no trae datos de voz para la variante. Piper (neural local)
 * reemplazará esto en la fase de voz; el contrato no cambia.
 */
class AndroidConsultantVoice(context: Context) : ConsultantVoice {
    private val _fase = MutableStateFlow(FaseVoz.Cargando)
    override val fase: StateFlow<FaseVoz> = _fase

    private val _progreso = MutableStateFlow<Float?>(null)
    override val progreso: StateFlow<Float?> = _progreso

    private val alIniciar = TextToSpeech.OnInitListener { estado ->
        if (estado == TextToSpeech.SUCCESS) {
            val perú = motor.setLanguage(Locale("es", "PE"))
            if (perú == TextToSpeech.LANG_MISSING_DATA || perú == TextToSpeech.LANG_NOT_SUPPORTED) {
                motor.setLanguage(Locale("es", "ES"))
            }
            _fase.value = FaseVoz.Lista
        } else {
            _fase.value = FaseVoz.NoDisponible
        }
    }

    private val motor: TextToSpeech = TextToSpeech(context.applicationContext, alIniciar)

    override fun preparar() {}

    override fun hablar(texto: String) {
        if (_fase.value != FaseVoz.Lista || texto.isBlank()) return
        motor.setSpeechRate(1.05f)
        motor.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "consultor-basadrito")
    }

    override fun detener() {
        motor.stop()
    }

    fun liberar() {
        motor.shutdown()
    }
}
