package com.alarma2.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

/** Sonidos del banco: vienen dentro de la app (assets/banco), hechos por Claude con tools/generar_banco.py. */
object Banco {
    data class Sonido(val id: String, val nombre: String, val duracionMs: Int)

    val sonidos = listOf(
        Sonido("sirena", "Sirena de patrullero", 6000),
        Sonido("bocina_barco", "Bocina de barco", 4600),
        Sonido("diana", "Trompeta de cuartel", 4500),
        Sonido("campana", "Campana de iglesia", 6000),
        Sonido("despertador", "Despertador de abuela", 5000),
        Sonido("marcha_atras", "Camión marcha atrás", 6000),
        Sonido("laser", "Batalla espacial", 3500),
        Sonido("tambores", "Redoble y platillo", 4200),
        Sonido("payaso", "Bocina de payaso", 2800),
        Sonido("submarino", "Alarma de submarino", 4300),
        Sonido("arpa", "Arpa tranqui", 5600),
        Sonido("guitarrita", "Guitarrita", 5600),
    )

    fun buscar(id: String?) = sonidos.firstOrNull { it.id == id }
}

/**
 * Prepara un audio para proponerlo: lo pasa a WAV mono de 22 kHz, le recorta el silencio
 * del principio y del final, y lo rechaza si no se escucha o si dura más de 30 segundos.
 */
object Audio {
    private const val TAG = "Alarma2"
    const val SR = 22050
    const val MAX_MS = 30_000
    private const val UMBRAL_SILENCIO = 0.02f   // por debajo de esto se considera silencio (-34 dB)
    private const val PICO_MINIMO = 0.08f       // si lo más fuerte no llega a esto, no se escucha (-22 dB)
    private const val FUERZA_MINIMA = 0.015f    // promedio mínimo de lo que suena

    class Listo(val archivo: File, val duracionMs: Int)
    class Rechazo(val motivo: String) : Exception(motivo)

    /** Devuelve el WAV listo o tira [Rechazo] con el mensaje para mostrar. Bloquea: llamar fuera del hilo principal. */
    fun preparar(ctx: Context, fuente: Uri, destino: File): Listo {
        val (muestras, sr) = try { decodificar(ctx, fuente) } catch (e: Rechazo) { throw e } catch (e: Exception) {
            Log.w(TAG, "No se pudo leer el audio", e)
            throw Rechazo("No pudimos leer ese archivo. Probá con otro audio.")
        }
        val mono = if (sr == SR) muestras else remuestrear(muestras, sr, SR)
        // Recorte del silencio de las puntas (con un margen de 50 ms).
        var ini = mono.indexOfFirst { abs(it) > UMBRAL_SILENCIO }
        var fin = mono.indexOfLast { abs(it) > UMBRAL_SILENCIO }
        if (ini < 0 || fin <= ini) throw Rechazo("Este audio no se escucha, grabá otro.")
        val margen = SR / 20
        ini = (ini - margen).coerceAtLeast(0)
        fin = (fin + margen).coerceAtMost(mono.size - 1)
        val corte = mono.copyOfRange(ini, fin + 1)
        val pico = corte.maxOf { abs(it) }
        val sonando = corte.filter { abs(it) > UMBRAL_SILENCIO }
        val fuerza = sqrt(sonando.sumOf { (it * it).toDouble() } / sonando.size.coerceAtLeast(1)).toFloat()
        val ms = (corte.size * 1000L / SR).toInt()
        Log.i(TAG, "Audio analizado: ${ms} ms, pico ${"%.3f".format(pico)}, fuerza ${"%.3f".format(fuerza)}")
        if (pico < PICO_MINIMO || fuerza < FUERZA_MINIMA) throw Rechazo("Este audio no se escucha, grabá otro.")
        if (ms > MAX_MS) throw Rechazo("Dura ${ms / 1000} segundos y el máximo es 30. Cortalo y probá de nuevo.")
        if (ms < 300) throw Rechazo("Es demasiado cortito. Probá con algo un poco más largo.")
        escribirWav(destino, corte)
        return Listo(destino, ms)
    }

    /** Lee cualquier audio que entienda el celular y lo devuelve en mono (-1..1) con su frecuencia. */
    private fun decodificar(ctx: Context, fuente: Uri): Pair<FloatArray, Int> {
        val ex = MediaExtractor()
        ex.setDataSource(ctx, fuente, null)
        val pista = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
            ?: throw Rechazo("Ese archivo no tiene audio.")
        ex.selectTrack(pista)
        val formato = ex.getTrackFormat(pista)
        // Si avisa que dura más de dos minutos, ni lo abrimos.
        if (formato.containsKey(MediaFormat.KEY_DURATION) && formato.getLong(MediaFormat.KEY_DURATION) > 120_000_000L) {
            ex.release()
            throw Rechazo("Dura más de 30 segundos. Cortalo y probá de nuevo.")
        }
        val codec = MediaCodec.createDecoderByType(formato.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(formato, null, null, 0)
        codec.start()
        var sr = formato.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var canales = formato.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var flotante = false
        var salida = FloatArray(sr * 40)
        var n = 0
        val tope = { sr * 65 } // como mucho 65 s de audio: alcanza para saber que es largo
        val info = MediaCodec.BufferInfo()
        var finEntrada = false
        var finSalida = false
        try {
            while (!finSalida && n < tope()) {
                if (!finEntrada) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!
                        val leido = ex.readSampleData(buf, 0)
                        if (leido < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); finEntrada = true
                        } else {
                            codec.queueInputBuffer(i, 0, leido, ex.sampleTime, 0); ex.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        canales = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        flotante = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    }
                    o >= 0 -> {
                        val buf = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                        buf.position(info.offset); buf.limit(info.offset + info.size)
                        val cuadros = if (flotante) info.size / 4 / canales else info.size / 2 / canales
                        if (n + cuadros > salida.size) salida = salida.copyOf((n + cuadros) * 2)
                        repeat(cuadros) {
                            var s = 0f
                            repeat(canales) { s += if (flotante) buf.float else buf.short / 32768f }
                            salida[n++] = s / canales
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) finSalida = true
                    }
                }
            }
        } finally {
            try { codec.stop() } catch (_: Exception) {}
            codec.release(); ex.release()
        }
        return salida.copyOf(n) to sr
    }

    private fun remuestrear(x: FloatArray, de: Int, a: Int): FloatArray {
        if (x.isEmpty()) return x
        val n = (x.size.toLong() * a / de).toInt()
        return FloatArray(n) { i ->
            val p = i.toDouble() * de / a
            val j = p.toInt().coerceAtMost(x.size - 1)
            val k = (j + 1).coerceAtMost(x.size - 1)
            val f = (p - j).toFloat()
            x[j] * (1 - f) + x[k] * f
        }
    }

    private fun escribirWav(destino: File, x: FloatArray) {
        val datos = ByteBuffer.allocate(44 + x.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        datos.put("RIFF".toByteArray()).putInt(36 + x.size * 2).put("WAVE".toByteArray())
        datos.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(SR).putInt(SR * 2).putShort(2).putShort(16)
        datos.put("data".toByteArray()).putInt(x.size * 2)
        for (v in x) datos.putShort((v.coerceIn(-1f, 1f) * 32767).toInt().toShort())
        destino.parentFile?.mkdirs()
        destino.writeBytes(datos.array())
    }
}

/** Graba del micrófono hasta 30 segundos. */
class Grabadora(private val ctx: Context) {
    val archivo = File(ctx.cacheDir, "grabacion.m4a")
    private var rec: MediaRecorder? = null
    var empezo = 0L
        private set

    fun empezar(alLlegarAlMaximo: () -> Unit) {
        archivo.delete()
        rec = MediaRecorder(ctx).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(44100)
            setAudioEncodingBitRate(128_000)
            setAudioChannels(1)
            setMaxDuration(Audio.MAX_MS)
            setOutputFile(archivo.absolutePath)
            setOnInfoListener { _, que, _ -> if (que == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) alLlegarAlMaximo() }
            prepare()
            start()
        }
        empezo = System.currentTimeMillis()
    }

    /** Para y devuelve true si quedó algo grabado. */
    fun parar(): Boolean {
        val r = rec ?: return false
        rec = null
        return try { r.stop(); true } catch (e: Exception) { false } finally { r.release() }
    }

    val grabando get() = rec != null
}

/** Reproduce un sonido por vez (al tocar otro, corta el anterior). */
object Parlante {
    private var mp: MediaPlayer? = null
    var sonando: String? = null
        private set
    var alCambiar: (() -> Unit)? = null

    fun tocar(ctx: Context, clave: String, archivo: File? = null, asset: String? = null) {
        parar()
        try {
            val p = MediaPlayer()
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            if (asset != null) ctx.assets.openFd(asset).use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            else p.setDataSource(archivo!!.absolutePath)
            p.setOnCompletionListener { parar() }
            p.prepare()
            p.start()
            mp = p; sonando = clave
        } catch (e: Exception) {
            Log.w("Alarma2", "No se pudo reproducir $clave", e)
        }
        alCambiar?.invoke()
    }

    fun parar() {
        mp?.let { try { it.stop() } catch (_: Exception) {}; it.release() }
        mp = null
        val habia = sonando != null
        sonando = null
        if (habia) alCambiar?.invoke()
    }
}
