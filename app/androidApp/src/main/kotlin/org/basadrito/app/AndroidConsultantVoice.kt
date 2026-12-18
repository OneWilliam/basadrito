package org.basadrito.app

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.basadrito.app.feature.tools.ConsultantVoice
import org.basadrito.app.feature.tools.FaseVoz

class AndroidConsultantVoice(context: Context) : ConsultantVoice {
    private val app = context.applicationContext
    private var motor: TextToSpeech? = null
    private var generation = 0
    private val _fase = MutableStateFlow(FaseVoz.Cargando)
    override val fase: StateFlow<FaseVoz> = _fase

    private val _progreso = MutableStateFlow<Float?>(null)
    override val progreso: StateFlow<Float?> = _progreso

    override fun preparar() {
        if (motor != null) return
        start("com.google.android.tts")
    }

    private fun start(engine: String?) {
        val id = ++generation
        _fase.value = FaseVoz.Cargando
        motor = TextToSpeech(app, { status ->
            android.os.Handler(app.mainLooper).post {
                if (id != generation) return@post
                val tts = motor ?: return@post
                if (status == TextToSpeech.SUCCESS &&
                    (tts.setLanguage(Locale("es", "PE")) >= 0 || tts.setLanguage(Locale("es", "ES")) >= 0)) {
                    _fase.value = FaseVoz.Lista
                } else {
                    tts.shutdown()
                    motor = null
                    if (engine != null) start(null) else _fase.value = FaseVoz.NoDisponible
                }
            }
        }, engine)
    }

    override fun hablar(texto: String) {
        val tts = motor ?: return
        if (_fase.value != FaseVoz.Lista || texto.isBlank()) return
        texto.chunked(TextToSpeech.getMaxSpeechInputLength()).forEachIndexed { index, part ->
            tts.speak(part, if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
                null, "consultor-$index")
        }
    }

    override fun detener() { motor?.stop() }

    override fun enterChat() = preparar()

    override fun leaveChat() {
        generation++
        motor?.shutdown()
        motor = null
        _fase.value = FaseVoz.NoDisponible
    }
}
