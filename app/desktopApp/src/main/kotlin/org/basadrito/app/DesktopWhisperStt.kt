package org.basadrito.app

import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.TargetDataLine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.basadrito.app.feature.tools.ConsultantStt
import org.basadrito.app.feature.tools.FaseStt
import org.basadrito.app.feature.tools.Transcripcion

/**
 * STT del consultor en escritorio con whisper.cpp en modo sesión continua: `whisper-server` corre
 * en 127.0.0.1 (modelo cargado una sola vez), el micrófono se captura con javax.sound y cada
 * silencio corto envía su trozo al server para confirmarlo. Mientras se habla, `textoVivo` muestra
 * lo ya confirmado más el trozo abierto en reconocimiento (que se corrige solo); al cerrar la
 * sesión llega la transcripción completa. El binario y el modelo (~62 MB) se descargan la primera
 * vez a `%APPDATA%\basadrito\stt`; después no hay red.
 */
class DesktopWhisperStt : ConsultantStt {
    // El orden importa: raiz debe existir antes de que _fase evalue archivosListos().
    private val raiz: File =
        File(
            System.getenv("APPDATA") ?: System.getProperty("user.home"),
            if (System.getenv("APPDATA") != null) "basadrito${File.separator}stt"
            else ".basadrito${File.separator}stt",
        )

    private val _fase =
        MutableStateFlow(if (archivosListos()) FaseStt.Lista else FaseStt.NoDescargado)
    override val fase: StateFlow<FaseStt> = _fase

    private val _progreso = MutableStateFlow<Float?>(null)
    override val progreso: StateFlow<Float?> = _progreso

    private val _escuchando = MutableStateFlow(false)
    override val escuchando: StateFlow<Boolean> = _escuchando

    private val _procesando = MutableStateFlow(false)
    override val procesando: StateFlow<Boolean> = _procesando

    private val _textoVivo = MutableStateFlow("")
    override val textoVivo: StateFlow<String> = _textoVivo

    private val _nivel = MutableStateFlow(0f)
    override val nivel: StateFlow<Float> = _nivel

    private val _transcripcion = MutableStateFlow<Transcripcion?>(null)
    override val transcripcion: StateFlow<Transcripcion?> = _transcripcion

    private val activo = AtomicBoolean(false)
    private val enVuelo = AtomicBoolean(false)
    private val generacion = AtomicLong(0) // cambia al confirmar: invalida parciales tardíos
    // El server de whisper no es seguro para requests concurrentes (segfault probado):
    // TODA inferencia pasa por esta cola de un solo hilo.
    private val colaPost =
        java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread(r, "consultor-stt-post").apply { isDaemon = true }
        }
    private val servidor = AtomicReference<Process?>(null)
    private val micLinea = AtomicReference<TargetDataLine?>(null)
    private val ids = AtomicLong(0)
    private var puerto = 0
    private val bytesHechos = java.util.concurrent.atomic.AtomicLong(0)
    private val bytesTotales = java.util.concurrent.atomic.AtomicLong(0)

    private fun modelo() = File(raiz, "ggml-$MODELO.bin")

    private fun archivoLlamado(nombre: String): File? =
        if (!raiz.isDirectory) null
        else
            raiz.walkTopDown().firstOrNull {
                it.isFile && it.name.equals(nombre, ignoreCase = true)
            }

    private fun servidorExe(): File? = archivoLlamado("whisper-server.exe")

    private fun archivosListos(): Boolean = servidorExe() != null && modelo().isFile

    override fun preparar() {
        if (_fase.value == FaseStt.Lista) return
        if (archivosListos()) {
            _fase.value = FaseStt.Lista
            return
        }
        if (_fase.value != FaseStt.NoDescargado) return
        _fase.value = FaseStt.Descargando
        Thread(
                {
                    try {
                        descargarTodo()
                        _fase.value = FaseStt.Lista
                    } catch (error: Exception) {
                        println("stt desktop: descarga falló — ${error.message}")
                        _fase.value = FaseStt.NoDescargado
                    }
                },
                "consultor-stt-descarga",
            )
            .start()
    }

    private fun descargarTodo() {
        raiz.mkdirs()
        bytesHechos.set(0)
        bytesTotales.set(0)
        val zip = File(raiz, "whisper.zip")
        descargarConProgreso(URL_WHISPER, zip)
        val destino = File(raiz, "whisper").apply { mkdirs() }
        val tmp = File(raiz, "whisper-extraccion")
        tmp.deleteRecursively()
        tmp.mkdirs()
        extraerZip(zip, tmp)
        // El zip trae Release/ adentro (whisper-server.exe y sus DLL): copiar con reemplazo.
        val fuente = tmp.listFiles()?.singleOrNull { it.isDirectory } ?: tmp
        fuente.listFiles()?.forEach { archivo ->
            archivo.copyRecursively(File(destino, archivo.name), overwrite = true)
        }
        tmp.deleteRecursively()
        zip.delete()

        descargarConProgreso(URL_MODELO, modelo())
        check(archivosListos()) { "whisper-server o el modelo no quedaron instalados" }
        _progreso.value = null
    }

    private fun descargarConProgreso(url: String, destino: File) {
        val conexion = URI.create(url).toURL().openConnection() as HttpURLConnection
        conexion.connectTimeout = 30_000
        conexion.readTimeout = 300_000
        conexion.setRequestProperty("User-Agent", "BasadritoDesktop/0.1")
        val totalArchivo = conexion.contentLengthLong
        if (totalArchivo > 0) bytesTotales.addAndGet(totalArchivo)
        conexion.inputStream.use { entrada ->
            java.io.BufferedOutputStream(Files.newOutputStream(destino.toPath())).use { salida ->
                val buffer = ByteArray(1 shl 16)
                var leidos = entrada.read(buffer)
                while (leidos >= 0) {
                    salida.write(buffer, 0, leidos)
                    if (totalArchivo > 0) {
                        val hechos = bytesHechos.addAndGet(leidos.toLong())
                        val total = bytesTotales.get()
                        if (total > 0) _progreso.value = (hechos.toFloat() / total).coerceIn(0f, 1f)
                    }
                    leidos = entrada.read(buffer)
                }
            }
        }
        conexion.disconnect()
    }

    private fun extraerZip(zip: File, destino: File) {
        java.util.zip.ZipInputStream(Files.newInputStream(zip.toPath())).use { flujo ->
            val destinoNormal = destino.toPath().toAbsolutePath().normalize()
            while (true) {
                val entrada = flujo.nextEntry ?: break
                val salida = destinoNormal.resolve(entrada.name).normalize()
                if (!salida.startsWith(destinoNormal)) continue // zip-slip: ignorar rutas trampa
                if (entrada.isDirectory) {
                    salida.toFile().mkdirs()
                } else {
                    salida.parent.toFile().mkdirs()
                    Files.copy(flujo, salida, StandardCopyOption.REPLACE_EXISTING)
                }
                flujo.closeEntry()
            }
        }
    }

    override fun alternarEscucha() {
        if (_escuchando.value) {
            activo.set(false)
            micLinea.get()?.stop() // desbloquea el read() de la sesión
            return
        }
        if (_fase.value == FaseStt.NoDescargado || _fase.value == FaseStt.Cargando) {
            preparar()
            return
        }
        if (_fase.value != FaseStt.Lista || activo.get()) return
        activo.set(true)
        _escuchando.value = true
        _textoVivo.value = ""
        Thread({ sesion() }, "consultor-stt-sesion").start()
    }

    override fun cancelar() {
        activo.set(false)
        micLinea.getAndSet(null)?.close()
        matarServidor()
        _escuchando.value = false
        _procesando.value = false
        _textoVivo.value = ""
        _nivel.value = 0f
    }

    // ------------------------------------------------------------------ sesión

    /** Graba en continuo, confirma trozos en cada pausa y publica el texto vivo. */
    private fun sesion() {
        val confirmado = StringBuilder()
        val abierto = AtomicReference("")
        var nPost = 0
        try {
            if (!asegurarServidor()) return
            val formato = AudioFormat(16_000f, 16, 1, true, false)
            val info = DataLine.Info(TargetDataLine::class.java, formato)
            if (!AudioSystem.isLineSupported(info)) {
                println("stt desktop: micrófono no disponible")
                return
            }
            val mic = (AudioSystem.getLine(info) as TargetDataLine).also { micLinea.set(it) }
            mic.open(formato)
            mic.start()
            val pcm = ByteArrayOutputStream()
            val posicion = AtomicLong(0) // bytes PCM disponibles para transcribir
            val buffer = ByteArray(3_200) // 100 ms
            val t0 = System.currentTimeMillis()
            var ruidoBase = 0.0
            var umbral = 0.0
            var cursor = 0 // offset del trozo abierto
            var ultimoHablado = 0L
            var ultimoParcial = 0L
            var tieneHabla = false

            // Confirmar [desde..hasta]: congela el trozo y lo manda a la cola.
            fun confirmar(desde: Int, hasta: Int) {
                if (hasta - desde < 16_000) return
                val wav = pcmSlice(pcm, desde, hasta) // instantánea en el hilo de sesión
                generacion.incrementAndGet() // invalida parciales de esta zona
                _procesando.value = true
                nPost++
                colaPost.submit {
                    try {
                        val texto = POST(wav)
                        if (!texto.isNullOrBlank()) {
                            synchronized(confirmado) {
                                if (confirmado.isNotEmpty()) confirmado.append(" ")
                                confirmado.append(texto.trim())
                            }
                            publicar(confirmado, "")
                        }
                    } finally {
                        _procesando.value = false
                    }
                }
            }

            try {
                while (activo.get()) {
                    val leidos = mic.read(buffer, 0, buffer.size)
                    if (leidos <= 0) continue
                    synchronized(pcm) {
                        pcm.write(buffer, 0, leidos)
                        posicion.set(pcm.size().toLong())
                    }
                    val ahora = System.currentTimeMillis() - t0
                    val rms = rms(buffer, leidos)
                    _nivel.value =
                        (rms * 10.0)
                            .coerceIn(0.0, 1.0)
                            .toFloat() // realimentación visual: te escucho
                    if (ahora < 400) {
                        ruidoBase = maxOf(ruidoBase, rms)
                        umbral = maxOf(0.01, ruidoBase * 4)
                        continue
                    }
                    val hasta = posicion.get().toInt()
                    if (rms > umbral) {
                        tieneHabla = true
                        ultimoHablado = ahora
                        // primer parcial a los 0.5 s del trozo abierto; luego cada 0.8 s
                        val maduro =
                            ahora - cursorMs(cursor) > if (abierto.get().isBlank()) 500 else 800
                        if (
                            !enVuelo.get() &&
                                maduro &&
                                ahora - ultimoParcial > 400 &&
                                hasta - cursor >= 16_000
                        ) {
                            ultimoParcial = ahora
                            enVuelo.set(true)
                            nPost++
                            val wav = pcmSlice(pcm, cursor, hasta)
                            val gen = generacion.get()
                            colaPost.submit {
                                try {
                                    val texto = POST(wav)
                                    if (texto != null && generacion.get() == gen) {
                                        abierto.set(texto)
                                        publicar(confirmado, abierto.get())
                                    }
                                } finally {
                                    enVuelo.set(false)
                                }
                            }
                        }
                    } else if (tieneHabla && ahora - ultimoHablado > 700) {
                        // pausa corta: se confirma el trozo sin el silencio final
                        confirmar(cursor, (hasta - 12_800).coerceAtLeast(cursor))
                        cursor = (hasta - 12_800).coerceIn(cursor, hasta)
                        abierto.set("")
                        tieneHabla = false
                    }
                    // habla continua > 12 s: se corta y confirma para que nada crezca sin tope
                    if (hasta - cursor > 12 * 32_000) {
                        val fin = cursor + 12 * 32_000
                        confirmar(cursor, fin)
                        cursor = fin
                        abierto.set("")
                        ultimoParcial = ahora
                    }
                    if (ahora > 60_000) break // sesión larga: se corta sola (llamada)
                }
            } finally {
                mic.close()
                micLinea.set(null)
            }
            // cola abierta al cerrar
            val fin = posicion.get().toInt()
            confirmar(cursor, fin)
            // barrera FIFO: esperarse aquí es esperar a que la cola termine todo
            try {
                colaPost.submit<Void> { null }.get(90, java.util.concurrent.TimeUnit.SECONDS)
            } catch (e: Exception) {
                println("stt desktop: la cola de inferencias no cerró a tiempo")
            }
            _procesando.value = false
            val final = synchronized(confirmado) { confirmado.toString().trim() }
            println(
                "stt desktop: sesión ${nowMs(t0) / 1000f} s · audio ${fin / 32000f} s · inferencias $nPost · texto '${final.take(80)}'"
            )
            if (final.isNotBlank()) {
                _transcripcion.value = Transcripcion(ids.incrementAndGet(), final)
            }
        } catch (error: Exception) {
            println("stt desktop: sesión falló — ${error.message}")
        } finally {
            activo.set(false)
            _escuchando.value = false
            _procesando.value = false
            _nivel.value = 0f
        }
    }

    private fun nowMs(t0: Long) = System.currentTimeMillis() - t0

    private fun cursorMs(offsetBytes: Int) = offsetBytes * 1000L / 32_000L

    private fun publicar(fijo: StringBuilder, voluble: String) {
        val base = synchronized(fijo) { fijo.toString().trim() }
        _textoVivo.value = listOf(base, voluble.trim()).filter { it.isNotBlank() }.joinToString(" ")
    }

    private fun pcmSlice(pcm: ByteArrayOutputStream, desde: Int, hasta: Int): ByteArray {
        val todo = synchronized(pcm) { pcm.toByteArray() }
        val d = desde.coerceIn(0, todo.size)
        val h = hasta.coerceIn(d, todo.size)
        return conCabeceraWav(todo.copyOfRange(d, h), 16_000)
    }

    // ---------------------------------------------------------------- servidor

    private fun asegurarServidor(): Boolean {
        servidor.get()?.let {
            if (it.isAlive && salud()) return true
            it.destroy()
        }
        val exe = servidorExe() ?: return false
        for (p in PUERTOS) {
            puerto = p
            val proceso =
                ProcessBuilder(
                        exe.absolutePath,
                        "-m",
                        modelo().absolutePath,
                        "--host",
                        "127.0.0.1",
                        "--port",
                        p.toString(),
                    )
                    .directory(exe.parentFile)
                    .apply {
                        redirectErrorStream(true)
                        redirectOutput(File.createTempFile("consultor-whisper-server", ".log"))
                    }
                    .start()
            servidor.set(proceso)
            // el modelo tarda ~1 s en cargar; se sondea /health hasta 15 s
            var listo = false
            for (intento in 0 until 30) {
                Thread.sleep(500)
                if (!proceso.isAlive) break
                if (salud()) {
                    listo = true
                    break
                }
            }
            if (listo) return true
            proceso.destroy()
        }
        println("stt desktop: no se pudo levantar whisper-server")
        return false
    }

    private fun salud(): Boolean =
        try {
            val c =
                URI.create("http://127.0.0.1:$puerto/health").toURL().openConnection()
                    as HttpURLConnection
            c.connectTimeout = 1_000
            c.readTimeout = 1_000
            val ok = c.responseCode == 200
            c.disconnect()
            ok
        } catch (e: Exception) {
            false
        }

    private fun matarServidor() {
        servidor.getAndSet(null)?.destroy()
    }

    /** POST multipart a /inference; null si el server no respondió. */
    private fun POST(pcmWav: ByteArray): String? {
        if (pcmWav.size <= 44) return null
        return try {
            val boundary = "----basadrito${System.nanoTime()}"
            val c =
                URI.create("http://127.0.0.1:$puerto/inference").toURL().openConnection()
                    as HttpURLConnection
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 2_000
            c.readTimeout = 30_000
            c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            c.outputStream.use { salida ->
                salida.write(
                    "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"s.wav\"\r\nContent-Type: audio/wav\r\n\r\n"
                        .toByteArray()
                )
                salida.write(pcmWav)
                salida.write(
                    "\r\n--$boundary\r\nContent-Disposition: form-data; name=\"language\"\r\n\r\nes\r\n--$boundary\r\nContent-Disposition: form-data; name=\"prompt\"\r\n\r\n$PROMPT_DOMINIO\r\n--$boundary\r\nContent-Disposition: form-data; name=\"response_format\"\r\n\r\njson\r\n--$boundary--\r\n"
                        .toByteArray()
                )
            }
            val cuerpo = c.inputStream.bufferedReader(Charsets.UTF_8).readText()
            c.disconnect()
            extraerTexto(cuerpo)
        } catch (error: Exception) {
            println("stt desktop: inference falló — ${error.message}")
            null
        }
    }

    /** JSON mínimo: "text": "...". */
    private fun extraerTexto(json: String): String? {
        val i = json.indexOf("\"text\"")
        if (i < 0) return null
        var k = json.indexOf(':', i) + 1
        while (k < json.length && json[k] != '"') k++
        k++
        val sb = StringBuilder()
        var esc = false
        while (k < json.length) {
            val ch = json[k]
            when {
                esc -> {
                    when (ch) {
                        'n' -> sb.append('\n')
                        'u' -> {
                            val hex = json.substring(k + 1, (k + 5).coerceAtMost(json.length))
                            runCatching { sb.append(hex.toInt(16).toChar()) }
                            k += 4
                        }
                        else -> sb.append(ch)
                    }
                    esc = false
                }
                ch == '\\' -> esc = true
                ch == '"' -> return sb.toString()
                else -> sb.append(ch)
            }
            k++
        }
        return sb.toString()
    }

    // ------------------------------------------------------------------ audio

    private fun rms(muestra: ByteArray, len: Int): Double {
        var suma = 0.0
        var n = 0
        var i = 0
        while (i + 1 < len) {
            val s = ((muestra[i + 1].toInt() shl 8) or (muestra[i].toInt() and 0xFF)).toShort()
            val f = s / 32768.0
            suma += f * f
            n++
            i += 2
        }
        return if (n == 0) 0.0 else kotlin.math.sqrt(suma / n)
    }

    private fun conCabeceraWav(pcm: ByteArray, tasa: Int): ByteArray {
        val total = pcm.size + 44
        fun int32(v: Int) =
            byteArrayOf(
                v.toByte(),
                (v shr 8).toByte(),
                (v shr 16).toByte(),
                (v shr 24).toByte(),
            )

        fun int16(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte())
        val cab = ByteArrayOutputStream(44)
        cab.write("RIFF".toByteArray())
        cab.write(int32(total - 8))
        cab.write("WAVE".toByteArray())
        cab.write("fmt ".toByteArray())
        cab.write(int32(16))
        cab.write(int16(1))
        cab.write(int16(1))
        cab.write(int32(tasa))
        cab.write(int32(tasa * 2))
        cab.write(int16(2))
        cab.write(int16(16))
        cab.write("data".toByteArray())
        cab.write(int32(pcm.size))
        return cab.toByteArray() + pcm
    }

    private companion object {
        const val MODELO = "base-q5_1"
        // Sesgo de vocabulario para el modelo chico: términos del dominio UNJBG.
        const val PROMPT_DOMINIO =
            "Calendario académico UNJBG, matrícula, admisión, cursos, créditos, promedio, " +
                "asistencia, sílabus, DASA, secretaría académica, facultad de ciencias empresariales."
        val PUERTOS = intArrayOf(8191, 8192, 8193, 8194)
        const val URL_WHISPER =
            "https://github.com/ggml-org/whisper.cpp/releases/download/b5907/whisper-bin-Win32.zip"
        const val URL_MODELO =
            "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-$MODELO.bin"
    }
}
