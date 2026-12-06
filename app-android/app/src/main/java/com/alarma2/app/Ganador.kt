package com.alarma2.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * El sonido ganador de cada alarma propia.
 *
 * Un minuto después de que cierra la votación (15 min antes de sonar) la app se despierta sola,
 * pregunta al servicio qué ganó y baja los audios al celular, en el orden del cierre.
 * Si no hay internet, lo vuelve a intentar apenas vuelva la conexión, hasta la hora.
 * A la hora, la alarma toca lo guardado; si no hay nada que sirva, suena la reserva.
 *
 * Lo guardado no se muestra en ninguna pantalla: el dueño no se entera hasta que suena.
 * Nada de esto puede impedir que la alarma suene: ante cualquier falla, reserva.
 */
object Ganador {
    private const val TAG = "Alarma2"
    const val EXTRA_ID = "alarma_id"
    private const val DESPUES_DEL_CIERRE_MS = 60_000L      // la votación cierra 15 min antes; bajamos 14 min antes
    private const val CIERRE_ANTES_MS = 15 * 60_000L
    private const val TRABAJO_BASE = 8100                    // + id de la alarma

    /** Un sonido listo para tocar: del banco (viene en la app) o un archivo bajado. */
    data class Pieza(val banco: String?, val archivo: String?) {
        fun aJson(): JSONObject = JSONObject().put("banco", banco ?: JSONObject.NULL).put("archivo", archivo ?: JSONObject.NULL)
        companion object {
            fun deJson(o: JSONObject) = Pieza(if (o.isNull("banco")) null else o.getString("banco"), if (o.isNull("archivo")) null else o.getString("archivo"))
        }
    }

    /** Lo bajado para una alarma: a qué hora suena (según el servicio), los sonidos en orden y cuál tocó por última vez. */
    data class Guardado(val votacion: Long, val sonar: Long, val piezas: List<Pieza>, var indice: Int) {
        fun aJson(): JSONObject = JSONObject().put("votacion", votacion).put("sonar", sonar).put("indice", indice)
            .put("piezas", JSONArray().apply { piezas.forEach { put(it.aJson()) } })
        companion object {
            fun deJson(o: JSONObject): Guardado {
                val arr = o.getJSONArray("piezas")
                return Guardado(o.getLong("votacion"), o.getLong("sonar"), List(arr.length()) { Pieza.deJson(arr.getJSONObject(it)) }, o.optInt("indice", 0))
            }
        }
    }

    // ---------- Guardado en el celular (disponible aunque el celular no se haya desbloqueado tras prender) ----------

    private fun seguro(ctx: Context) = ctx.createDeviceProtectedStorageContext()
    private fun prefs(ctx: Context) = seguro(ctx).getSharedPreferences("ganador", Context.MODE_PRIVATE)
    private fun carpeta(ctx: Context) = File(seguro(ctx).filesDir, "sonar")

    @Synchronized
    fun guardado(ctx: Context, id: Int): Guardado? = try {
        prefs(ctx).getString("a$id", null)?.let { Guardado.deJson(JSONObject(it)) }
    } catch (e: Exception) { null }

    @Synchronized
    private fun guardar(ctx: Context, id: Int, g: Guardado) { prefs(ctx).edit().putString("a$id", g.aJson().toString()).commit() }

    /** Borra lo bajado de una alarma (al borrarla o cambiarla). */
    @Synchronized
    fun olvidar(ctx: Context, id: Int) {
        prefs(ctx).edit().remove("a$id").commit()
        carpeta(ctx).listFiles()?.filter { it.name.startsWith("a${id}_") }?.forEach { it.delete() }
    }

    /** El audio ya bajado de una propuesta (por su lugar en el orden), si está en el celular. */
    fun archivoLocal(ctx: Context, id: Int, votacion: Long, posicion: Int): File? =
        File(carpeta(ctx), "a${id}_${votacion}_${posicion}.wav").takeIf { it.exists() && it.length() > 44 }

    /** Próxima vez que suena según su hora y días, sin contar si está pospuesta. */
    fun proximoSinPosponer(a: Alarma, ahora: Long = System.currentTimeMillis()) = a.copy(pospuestaHasta = 0).proximoDisparo(ahora)

    // ---------- Despertador propio: bajar un minuto después del cierre ----------

    private fun intentBajar(ctx: Context, id: Int) = PendingIntent.getBroadcast(
        ctx, 50_000 + id, Intent(ctx, BajarReceiver::class.java).putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Arma (o desarma) el despertador que baja el ganador de esta alarma. Nunca toca la alarma en sí. */
    fun programarBajada(ctx: Context, a: Alarma, cuandoForzado: Long? = null) {
        try {
            val am = ctx.getSystemService(AlarmManager::class.java)
            if (!a.activa) { am.cancel(intentBajar(ctx, a.id)); return }
            val ahora = System.currentTimeMillis()
            val sonar = proximoSinPosponer(a, ahora)
            val g = guardado(ctx, a.id)
            if (cuandoForzado == null && g != null && abs(g.sonar - sonar) < 90_000) { am.cancel(intentBajar(ctx, a.id)); return } // ya está bajado
            val normal = sonar - CIERRE_ANTES_MS + DESPUES_DEL_CIERRE_MS
            // Un reintento solo vale dentro de la ventana entre el cierre y la hora; si no, la bajada normal.
            var cuando = if (cuandoForzado != null && cuandoForzado >= normal - 2 * 60_000) cuandoForzado else normal
            if (cuando < ahora + 5_000) cuando = ahora + 5_000
            if (cuando > sonar - 20_000) { am.cancel(intentBajar(ctx, a.id)); return } // ya no llega: suena la reserva
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, intentBajar(ctx, a.id))
            Log.i(TAG, "Bajar ganador de la alarma ${a.id}: a las ${hora(cuando)} (suena ${hora(sonar)})")
        } catch (e: Throwable) {
            Log.w(TAG, "No se pudo armar la bajada del ganador: ${e.message}")
        }
    }

    fun cancelarBajada(ctx: Context, id: Int) {
        try { ctx.getSystemService(AlarmManager::class.java).cancel(intentBajar(ctx, id)) } catch (_: Throwable) {}
    }

    private fun hora(ms: Long) = Calendar.getInstance().apply { timeInMillis = ms }.let { "%02d:%02d:%02d".format(it.get(Calendar.HOUR_OF_DAY), it.get(Calendar.MINUTE), it.get(Calendar.SECOND)) }

    enum class Resultado { LISTO, TODAVIA_ABIERTA, SIN_INTERNET, NO_VA }

    /**
     * Pregunta al servicio y baja lo que ganó. Bloquea: llamar fuera del hilo principal.
     * hasta: si se pasa ese momento, deja de bajar (para no pasarse del tiempo que da Android).
     */
    fun bajar(ctx: Context, id: Int, hasta: Long = Long.MAX_VALUE): Resultado {
        val a = Almacen.buscar(ctx, id)
        if (a == null || !a.activa) return Resultado.NO_VA
        if (!Nube.conCuenta(ctx) || Nube.perfilGuardado(ctx) == null) {
            // Sin cuenta no hay complot. Celular recién prendido y bloqueado: se reintenta.
            val bloqueado = !(ctx.getSystemService(android.os.UserManager::class.java)?.isUserUnlocked ?: true)
            return if (bloqueado) Resultado.SIN_INTERNET else Resultado.NO_VA
        }
        val ahora = System.currentTimeMillis()
        val sonar = proximoSinPosponer(a, ahora)
        val ms = try { Nube.misSonidos(ctx, id) } catch (e: Nube.Falla) {
            Log.w(TAG, "Ganador: el servicio dijo ${e.codigo}"); return if (e.codigo == 401) Resultado.NO_VA else Resultado.SIN_INTERNET
        } catch (e: Exception) {
            Log.w(TAG, "Ganador: sin internet (${e.javaClass.simpleName})"); return Resultado.SIN_INTERNET
        }
        if (ms == null || ms.sonar <= ahora) return Resultado.TODAVIA_ABIERTA
        if (abs(ms.sonar - sonar) > 90_000) {
            Log.w(TAG, "Ganador: el servicio tiene otra hora (${hora(ms.sonar)}) que el celular (${hora(sonar)})")
            return Resultado.TODAVIA_ABIERTA
        }
        val dir = carpeta(ctx).apply { mkdirs() }
        val piezas = ArrayList<Pieza>()
        var faltoInternet = false
        var bytes = 0L
        for (s in ms.sonidos) {
            if (s.banco != null) {
                if (Banco.buscar(s.banco) != null) piezas.add(Pieza(s.banco, null))
                else Log.w(TAG, "Ganador: sonido del banco desconocido (${s.banco}), se saltea")
                continue
            }
            val ruta = s.audio ?: continue
            val f = File(dir, "a${id}_${ms.votacion}_${s.posicion}.wav")
            if (!(f.exists() && f.length() > 44)) {
                if (System.currentTimeMillis() > hasta) { faltoInternet = true; break }
                try {
                    val tmp = File(dir, f.name + ".tmp")
                    Nube.bajarAudioA(ctx, ruta, tmp)
                    tmp.renameTo(f)
                } catch (e: Nube.Falla) {
                    Log.w(TAG, "Ganador: audio ${s.posicion} no se pudo bajar (${e.codigo}), se saltea"); continue
                } catch (e: Exception) {
                    Log.w(TAG, "Ganador: se cortó internet bajando el audio ${s.posicion}"); faltoInternet = true; break
                }
            }
            if (seEscucha(f)) { piezas.add(Pieza(null, f.absolutePath)); bytes += f.length() }
            else { Log.w(TAG, "Ganador: audio ${s.posicion} roto o mudo, se saltea"); f.delete() }
        }
        // Lo que ya se haya bajado sirve igual: mejor el ganador solo que la reserva.
        val g = Guardado(ms.votacion, ms.sonar, piezas, 0)
        guardar(ctx, id, g)
        // Limpiar lo de votaciones anteriores de esta alarma.
        dir.listFiles()?.filter { it.name.startsWith("a${id}_") && !it.name.startsWith("a${id}_${ms.votacion}_") }?.forEach { it.delete() }
        Log.i(TAG, "Ganador de la alarma $id bajado: ${piezas.size} de ${ms.sonidos.size} sonidos, ${bytes / 1024} KB (votación ${ms.votacion}, suena ${hora(ms.sonar)})")
        return if (faltoInternet) Resultado.SIN_INTERNET else Resultado.LISTO
    }

    /** ¿El archivo es un WAV que se puede leer y que suena (no está mudo)? */
    fun seEscucha(f: File): Boolean = try {
        val b = f.readBytes()
        val buf = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        if (b.size < 46 || String(b, 0, 4) != "RIFF" || String(b, 8, 4) != "WAVE") false
        else {
            // Buscar el bloque "data" (16 bits, como los arma la app).
            var p = 12; var ini = -1; var largo = 0
            while (p + 8 <= b.size) {
                val nom = String(b, p, 4); val tam = buf.getInt(p + 4)
                if (nom == "data") { ini = p + 8; largo = minOf(tam, b.size - ini); break }
                p += 8 + tam + (tam and 1)
            }
            if (ini < 0 || largo < 2000) false
            else {
                var suma = 0.0; var pico = 0; var n = 0
                var i = ini
                while (i + 1 < ini + largo) { val v = buf.getShort(i).toInt(); suma += v.toDouble() * v; if (abs(v) > pico) pico = abs(v); n++; i += 2 }
                val rms = sqrt(suma / n) / 32768
                pico / 32768f > 0.05f && rms > 0.005
            }
        }
    } catch (e: Exception) { false }

    /**
     * Qué tocar ahora, en orden de prueba (si uno falla, el siguiente).
     * Vacío = reserva. posponiendo = esta vuelta viene de posponer: toca el siguiente de la lista.
     */
    fun elegir(ctx: Context, a: Alarma, posponiendo: Boolean): List<Pair<Int, Pieza>> {
        val g = guardado(ctx, a.id) ?: run { Log.i(TAG, "Sin ganador bajado para la alarma ${a.id}: suena la reserva"); return emptyList() }
        val ahora = System.currentTimeMillis()
        val c = Calendar.getInstance().apply { timeInMillis = g.sonar }
        val mismaHora = c.get(Calendar.HOUR_OF_DAY) == a.hora && c.get(Calendar.MINUTE) == a.minuto
        // Vale desde 2 min antes de la hora hasta 3 h después (posponer).
        if (!mismaHora || ahora < g.sonar - 120_000 || ahora > g.sonar + 3 * 3600_000L) {
            Log.i(TAG, "Lo bajado para la alarma ${a.id} es de otra vez (${hora(g.sonar)}): suena la reserva")
            return emptyList()
        }
        if (g.piezas.isEmpty()) { Log.i(TAG, "Nadie propuso (o nada sirvió) para la alarma ${a.id}: suena la reserva"); return emptyList() }
        val desde = if (posponiendo) g.indice + 1 else 0
        return List(g.piezas.size) { k -> val i = (desde + k) % g.piezas.size; i to g.piezas[i] }
    }

    /** Anota cuál sonó, para que al posponer toque el siguiente. */
    fun anotarSonado(ctx: Context, id: Int, indice: Int) {
        val g = guardado(ctx, id) ?: return
        g.indice = indice
        guardar(ctx, id, g)
    }

    // ---------- Reintentos ----------

    /** Sin internet: Android corre esto apenas vuelve la conexión (aunque la app esté cerrada). */
    fun reintentarConConexion(ctx: Context, id: Int) {
        try {
            val js = ctx.getSystemService(JobScheduler::class.java) ?: return
            val b = JobInfo.Builder(TRABAJO_BASE + id, ComponentName(ctx, BajarTrabajo::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setExtras(android.os.PersistableBundle().apply { putInt(EXTRA_ID, id) })
            if (Build.VERSION.SDK_INT >= 31) b.setExpedited(true) else b.setPersisted(true)
            js.schedule(b.build())
            Log.i(TAG, "Bajar ganador ${id}: se hace apenas vuelva internet")
        } catch (e: Throwable) {
            Log.w(TAG, "No se pudo dejar pendiente la bajada: ${e.message}")
        }
    }

    /** Decide qué hacer después de un intento. */
    fun despues(ctx: Context, id: Int, r: Resultado) {
        val a = Almacen.buscar(ctx, id) ?: return
        val ahora = System.currentTimeMillis()
        when (r) {
            Resultado.LISTO, Resultado.NO_VA -> {
                cancelarBajada(ctx, id)
                ctx.getSystemService(JobScheduler::class.java)?.cancel(TRABAJO_BASE + id)
            }
            Resultado.TODAVIA_ABIERTA -> programarBajada(ctx, a, ahora + 60_000)
            Resultado.SIN_INTERNET -> {
                reintentarConConexion(ctx, id)
                programarBajada(ctx, a, ahora + 3 * 60_000)
            }
        }
    }
}

/** Lo despierta el sistema un minuto después del cierre de la votación: baja el ganador. */
class BajarReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getIntExtra(Ganador.EXTRA_ID, -1)
        if (id < 0) return
        val pendiente = goAsync()
        Thread {
            try {
                Log.i("Alarma2", "Despertador propio: bajar ganador de la alarma $id")
                val r = Ganador.bajar(ctx.applicationContext, id, hasta = System.currentTimeMillis() + 35_000)
                Log.i("Alarma2", "Bajar ganador $id: $r")
                Ganador.despues(ctx.applicationContext, id, r)
            } catch (e: Throwable) {
                Log.w("Alarma2", "Bajar ganador $id falló: ${e.message}")
            } finally { pendiente.finish() }
        }.start()
    }
}

/** Trabajo que Android corre cuando hay internet: reintenta bajar el ganador. */
class BajarTrabajo : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        val id = p.extras.getInt(Ganador.EXTRA_ID, -1)
        Thread {
            val r = try { Ganador.bajar(applicationContext, id) } catch (e: Throwable) { Ganador.Resultado.SIN_INTERNET }
            Log.i("Alarma2", "Volvió internet: bajar ganador $id: $r")
            val reintentar = r == Ganador.Resultado.SIN_INTERNET
            if (r == Ganador.Resultado.TODAVIA_ABIERTA) Almacen.buscar(applicationContext, id)?.let { Ganador.programarBajada(applicationContext, it, System.currentTimeMillis() + 60_000) }
            jobFinished(p, reintentar)
        }.start()
        return true
    }

    override fun onStopJob(p: JobParameters) = true
}
