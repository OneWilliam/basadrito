package org.basadrito.app

import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicReference
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.basadrito.app.feature.tools.ConsultantVoice
import org.basadrito.app.feature.tools.FaseVoz

/**
 * Voz del consultor en escritorio con piper: TTS neuronal 100 % local. La primera vez que se pide,
 * descarga el binario de piper para Windows y una voz española de baja latencia (~90 MB en total)
 * hacia el perfil del usuario; de ahí en adelante no hay red. Hablar genera un WAV temporal y lo
 * reproduce con javax.sound; detener mata el proceso y el clip.
 */
class DesktopPiperVoice : ConsultantVoice {
    // El orden importa: raiz debe existir antes de que _fase evalue archivosListos().
    private val raiz: File =
        File(
            System.getenv("APPDATA") ?: System.getProperty("user.home"),
            if (System.getenv("APPDATA") != null) "basadrito${File.separator}voz"
            else ".basadrito${File.separator}voz",
        )

    private val _fase =
        MutableStateFlow(if (archivosListos()) FaseVoz.Lista else FaseVoz.NoDescargado)
    override val fase: StateFlow<FaseVoz> = _fase

    private val _progreso = MutableStateFlow<Float?>(null)
    override val progreso: StateFlow<Float?> = _progreso

    private val proceso = AtomicReference<Process?>(null)
    private val clip = AtomicReference<Clip?>(null)
    private val bytesHechos = java.util.concurrent.atomic.AtomicLong(0)
    private val bytesTotales = java.util.concurrent.atomic.AtomicLong(0)

    private fun archivosListos(): Boolean = binario().isFile && modelo().isFile && config().isFile

    private fun binario() = File(raiz, "piper${File.separator}piper.exe")

    private fun modelo() = File(raiz, VOZ)

    private fun config() = File(raiz, "$VOZ.json")

    override fun preparar() {
        if (_fase.value == FaseVoz.Lista) return
        // Si los archivos ya están (instalación previa o manual), no hace falta descargar.
        if (archivosListos()) {
            _fase.value = FaseVoz.Lista
            return
        }
        if (_fase.value != FaseVoz.NoDescargado) return
        _fase.value = FaseVoz.Descargando
        Thread(
                {
                    try {
                        descargarTodo()
                        _fase.value = FaseVoz.Lista
                    } catch (error: Exception) {
                        println("voz desktop: descarga falló — ${error.message}")
                        _fase.value = FaseVoz.NoDescargado
                    }
                },
                "consultor-voz-descarga",
            )
            .start()
    }

    private fun descargarTodo() {
        raiz.mkdirs()
        bytesHechos.set(0)
        bytesTotales.set(0)
        // Binario de piper para Windows: zip que se extrae tal cual (trae sus DLL).
        val zip = File(raiz, "piper.zip")
        descargarConProgreso(URL_PIPER, zip)
        val destino = File(raiz, "piper").apply { mkdirs() }
        val tmp = File(raiz, "piper-extraccion")
        tmp.deleteRecursively()
        tmp.mkdirs()
        extraerZip(zip, tmp)
        // El zip trae una carpeta piper/ adentro (con piper.exe y espeak-ng-data):
        // copiar con reemplazo para que reintentos sobre restos previos queden limpios.
        val fuente = tmp.listFiles()?.singleOrNull { it.isDirectory } ?: tmp
        fuente.listFiles()?.forEach { archivo ->
            archivo.copyRecursively(File(destino, archivo.name), overwrite = true)
        }
        tmp.deleteRecursively()
        zip.delete()

        descargarConProgreso(URL_MODELO, modelo())
        descargarConProgreso(URL_CONFIG, config())
        check(binario().isFile) { "piper.exe no quedó instalado" }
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

    override fun hablar(texto: String) {
        if (_fase.value != FaseVoz.Lista || texto.isBlank()) return
        detener()
        Thread(
                {
                    try {
                        val wav = File.createTempFile("consultor", ".wav")
                        // El log de piper a un archivo: así el stream fusionado no llena el
                        // buffer de la tubería (el proceso se colgaría) y queda evidencia si falla.
                        val log = File.createTempFile("consultor-piper", ".log")
                        val procesoLocal =
                            ProcessBuilder(
                                    binario().absolutePath,
                                    "--model",
                                    modelo().absolutePath,
                                    "--config",
                                    config().absolutePath,
                                    "--output_file",
                                    wav.absolutePath,
                                )
                                .directory(binario().parentFile)
                                .apply {
                                    redirectErrorStream(true)
                                    redirectOutput(log)
                                }
                                .start()
                        proceso.set(procesoLocal)
                        procesoLocal.outputStream.use { salida ->
                            salida.write(texto.toByteArray(Charsets.UTF_8))
                        }
                        val codigo = procesoLocal.waitFor()
                        proceso.set(null)
                        if (codigo != 0 || wav.length() == 0L) {
                            println(
                                "voz desktop: piper falló (código $codigo, ${wav.length()} bytes) — ${log.readText().take(600)}"
                            )
                        } else {
                            reproducir(wav)
                        }
                        wav.delete()
                        log.delete()
                    } catch (error: Exception) {
                        println("voz desktop: habla falló — ${error.message}")
                    }
                },
                "consultor-voz-habla",
            )
            .start()
    }

    private fun reproducir(wav: File) {
        AudioSystem.getAudioInputStream(wav).use { audio ->
            val clipLocal = AudioSystem.getClip()
            clip.set(clipLocal)
            try {
                clipLocal.open(audio)
                // No usar isRunning como señal de término: es false justo después de
                // start() y la clip se cerraba sin sonar. Esperar el evento STOP real.
                val termino = java.util.concurrent.CountDownLatch(1)
                clipLocal.addLineListener { evento ->
                    if (evento.type == javax.sound.sampled.LineEvent.Type.STOP) termino.countDown()
                }
                clipLocal.start()
                termino.await(120, java.util.concurrent.TimeUnit.SECONDS)
            } finally {
                clipLocal.stop()
                clipLocal.close()
                clip.set(null)
            }
        }
    }

    override fun detener() {
        proceso.getAndSet(null)?.destroy()
        clip.getAndSet(null)?.let { actual ->
            actual.stop()
            actual.close()
        }
    }

    private companion object {
        const val VOZ = "es_ES-carlfm-x_low.onnx"
        const val URL_PIPER =
            "https://github.com/rhasspy/piper/releases/download/2023.11.14-2/piper_windows_amd64.zip"
        const val URL_MODELO =
            "https://huggingface.co/rhasspy/piper-voices/resolve/main/es/es_ES/carlfm/x_low/$VOZ"
        const val URL_CONFIG =
            "https://huggingface.co/rhasspy/piper-voices/resolve/main/es/es_ES/carlfm/x_low/$VOZ.json"
    }
}
