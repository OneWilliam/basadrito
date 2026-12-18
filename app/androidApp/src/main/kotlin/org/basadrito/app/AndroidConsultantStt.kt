package org.basadrito.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import kotlinx.coroutines.flow.MutableStateFlow
import org.basadrito.app.feature.tools.*

internal class AndroidConsultantStt(context: Context) : ConsultantStt by ConsultantSttNulo {
    private val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-PE")
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
    var launch: ((Intent) -> Unit)? = null
    override val fase = MutableStateFlow(
        if (request.resolveActivity(context.packageManager) == null) FaseStt.NoDisponible else FaseStt.Lista
    )
    override val escuchando = MutableStateFlow(false)
    override val transcripcion = MutableStateFlow<Transcripcion?>(null)
    private var sequence = 0L

    override fun alternarEscucha() {
        val start = launch ?: return
        if (escuchando.value) return
        escuchando.value = true
        try {
            start(request)
        } catch (_: ActivityNotFoundException) {
            cancelar()
            fase.value = FaseStt.NoDisponible
        } catch (_: SecurityException) {
            cancelar()
            fase.value = FaseStt.NoDisponible
        }
    }

    fun finish(data: Intent?) {
        if (!escuchando.value) return
        escuchando.value = false
        val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!text.isNullOrBlank()) transcripcion.value = Transcripcion(++sequence, text)
    }

    override fun cancelar() {
        escuchando.value = false
        transcripcion.value = null
    }
}
