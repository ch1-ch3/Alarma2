package com.alarma2.app

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

/**
 * La revelación: qué queda pendiente de mostrar después de que sonó una alarma.
 *
 * - Al apagar del todo (no al posponer) queda anotada una revelación pendiente.
 * - Si se apagó desde la pantalla con el celular desbloqueado, se abre al toque.
 *   Si se apagó desde el aviso o bloqueado, queda esperando y aparece al abrir la app (y hay un aviso).
 * - Si el celular estuvo apagado a la hora, al prenderlo avisa "te perdiste la alarma".
 *
 * Todo se guarda en la parte del celular que se puede leer antes de desbloquear.
 * Nada de esto participa en hacer sonar la alarma.
 */
object Revelar {
    private const val TAG = "Alarma2"
    private const val CANAL_REVELAR = "revelacion"
    private const val CANAL_PERDIDA = "alarma_perdida"
    private const val NOTIF_BASE = 3000
    private const val GUARDAR_MS = 3 * 24 * 3600_000L
    const val EXTRA_CLAVE = "revelacion"

    /** Una revelación. datos: lo que dijo el servicio (null hasta que se pudo pedir). */
    data class Pendiente(
        val clave: String, val alarma: Int, val hora: String, val sonar: Long,
        val perdida: Boolean, val reserva: Boolean, val creada: Long,
        var vista: Long = 0, var datos: String? = null,
    ) {
        fun aJson(): JSONObject = JSONObject().put("clave", clave).put("alarma", alarma).put("hora", hora).put("sonar", sonar)
            .put("perdida", perdida).put("reserva", reserva).put("creada", creada).put("vista", vista)
            .put("datos", datos ?: JSONObject.NULL)
        companion object {
            fun deJson(o: JSONObject) = Pendiente(o.getString("clave"), o.getInt("alarma"), o.getString("hora"), o.getLong("sonar"),
                o.optBoolean("perdida"), o.optBoolean("reserva"), o.optLong("creada"), o.optLong("vista"),
                if (o.isNull("datos")) null else o.optString("datos"))
        }
    }

    private fun prefs(ctx: Context) = ctx.createDeviceProtectedStorageContext().getSharedPreferences("revelar", Context.MODE_PRIVATE)

    // ---------- La "ronda": desde que suena hasta que se apaga (con posponer en el medio) ----------

    /** Arranca una ronda nueva (la alarma suena a su hora, no por posponer). sonar = la hora original. */
    @Synchronized
    fun empezarRonda(ctx: Context, id: Int, sonar: Long) {
        prefs(ctx).edit().putString("ronda_a$id", JSONObject().put("sonar", sonar).put("reserva", -1).toString()).commit()
    }

    /** Anota si la primera vez sonó el complot o la reserva. */
    @Synchronized
    fun anotarComoSono(ctx: Context, id: Int, reserva: Boolean) {
        val o = ronda(ctx, id) ?: return
        if (o.optInt("reserva", -1) >= 0) return
        prefs(ctx).edit().putString("ronda_a$id", o.put("reserva", if (reserva) 1 else 0).toString()).commit()
    }

    private fun ronda(ctx: Context, id: Int): JSONObject? = try { prefs(ctx).getString("ronda_a$id", null)?.let { JSONObject(it) } } catch (_: Exception) { null }

    fun rondaSonar(ctx: Context, id: Int): Long? = ronda(ctx, id)?.optLong("sonar")

    /** Se apagó del todo: la ronda termina y queda una revelación pendiente. Se puede llamar dos veces. */
    @Synchronized
    fun cerrarRonda(ctx: Context, a: Alarma): Pendiente? {
        val o = ronda(ctx, a.id) ?: return null
        prefs(ctx).edit().remove("ronda_a${a.id}").commit()
        return anotar(ctx, a, o.getLong("sonar"), perdida = false, reserva = o.optInt("reserva", -1) == 1)
    }

    @Synchronized
    private fun anotar(ctx: Context, a: Alarma, sonar: Long, perdida: Boolean, reserva: Boolean): Pendiente? {
        // Sin cuenta no hay complot que revelar (si el celular no se desbloqueó todavía, se decide al mostrarla).
        val desbloqueado = ctx.getSystemService(android.os.UserManager::class.java)?.isUserUnlocked ?: true
        if (desbloqueado && !Nube.conCuenta(ctx)) { Log.i(TAG, "Sin cuenta: no hay revelación"); return null }
        val lista = todas(ctx)
        val clave = "a${a.id}_$sonar"
        lista.firstOrNull { it.clave == clave }?.let { return it }
        val p = Pendiente(clave, a.id, a.textoHora(), sonar, perdida, reserva, System.currentTimeMillis())
        lista.add(p)
        guardarTodas(ctx, lista)
        Log.i(TAG, "Revelación pendiente ${p.clave} (${if (perdida) "perdida" else if (reserva) "sonó la reserva" else "sonó el complot"})")
        return p
    }

    // ---------- Pendientes ----------

    @Synchronized
    fun todas(ctx: Context): MutableList<Pendiente> = try {
        val arr = JSONArray(prefs(ctx).getString("lista", "[]"))
        MutableList(arr.length()) { Pendiente.deJson(arr.getJSONObject(it)) }
    } catch (_: Exception) { mutableListOf() }

    @Synchronized
    private fun guardarTodas(ctx: Context, lista: List<Pendiente>) {
        val ahora = System.currentTimeMillis()
        val arr = JSONArray()
        lista.filter { ahora - it.creada < GUARDAR_MS }.forEach { arr.put(it.aJson()) }
        prefs(ctx).edit().putString("lista", arr.toString()).commit()
    }

    @Synchronized
    fun guardar(ctx: Context, p: Pendiente) {
        val lista = todas(ctx).filter { it.clave != p.clave }.toMutableList()
        lista.add(p)
        guardarTodas(ctx, lista)
    }

    fun buscar(ctx: Context, clave: String?) = todas(ctx).firstOrNull { it.clave == clave }

    /** La primera revelación que todavía no se vio. */
    fun pendiente(ctx: Context): Pendiente? = todas(ctx).filter { it.vista == 0L }.minByOrNull { it.creada }

    /** La última revelación ya vista de esta alarma (para volver a verla durante el día). */
    fun ultimaVista(ctx: Context, id: Int): Pendiente? =
        todas(ctx).filter { it.alarma == id && it.vista > 0 && System.currentTimeMillis() - it.sonar < 18 * 3600_000L }.maxByOrNull { it.sonar }

    fun olvidarAlarma(ctx: Context, id: Int) {
        guardarTodas(ctx, todas(ctx).filter { it.alarma != id })
        prefs(ctx).edit().remove("ronda_a$id").remove("esperado_a$id").commit()
    }

    // ---------- Avisos ----------

    private fun canales(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CANAL_REVELAR) == null) {
            nm.createNotificationChannel(NotificationChannel(CANAL_REVELAR, "Revelación", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Quién te despertó, después de apagar la alarma"
                setSound(null, null)
            })
        }
        if (nm.getNotificationChannel(CANAL_PERDIDA) == null) {
            nm.createNotificationChannel(NotificationChannel(CANAL_PERDIDA, "Alarma perdida", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Cuando el celular estuvo apagado a la hora de una alarma"
            })
        }
    }

    fun abrir(ctx: Context, clave: String?): Intent =
        Intent(ctx, RevelacionActivity::class.java).putExtra(EXTRA_CLAVE, clave)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    /** Aviso que lleva a la revelación (queda esperando hasta que se toque o se abra la app). */
    fun avisar(ctx: Context, p: Pendiente) {
        try {
            canales(ctx)
            val pi = PendingIntent.getActivity(ctx, NOTIF_BASE + p.alarma, abrir(ctx, p.clave),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = Notification.Builder(ctx, if (p.perdida) CANAL_PERDIDA else CANAL_REVELAR)
                .setSmallIcon(R.drawable.ic_complot)
                .setContentTitle(if (p.perdida) "Te perdiste la alarma de las ${p.hora}" else "¿Quién te despertó?")
                .setContentText(if (p.perdida) "El celular estaba apagado. Mirá qué te tenían preparado." else "Tocá para destapar el complot de las ${p.hora}.")
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setCategory(if (p.perdida) Notification.CATEGORY_REMINDER else Notification.CATEGORY_SOCIAL)
                .build()
            ctx.getSystemService(NotificationManager::class.java).notify(NOTIF_BASE + p.alarma, n)
            Log.i(TAG, "Aviso de revelación ${p.clave}")
        } catch (e: Throwable) {
            Log.w(TAG, "No se pudo avisar la revelación: ${e.message}")
        }
    }

    fun sacarAviso(ctx: Context, p: Pendiente) {
        try { ctx.getSystemService(NotificationManager::class.java).cancel(NOTIF_BASE + p.alarma) } catch (_: Throwable) {}
    }

    /**
     * Se apagó la alarma. Desde la pantalla y desbloqueado: se abre la revelación ya.
     * Si no (aviso, bloqueado, o no se pudo abrir), queda el aviso.
     */
    fun alApagar(ctx: Context, a: Alarma, origen: String) {
        try {
            val p = cerrarRonda(ctx, a) ?: buscarSinVer(ctx, a.id) ?: return
            val bloqueado = ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked ?: true
            if (origen == "pantalla" && !bloqueado) {
                try { ctx.startActivity(abrir(ctx, p.clave)); Log.i(TAG, "Revelación abierta al apagar"); return }
                catch (e: Exception) { Log.w(TAG, "No se pudo abrir la revelación: ${e.message}") }
            }
            Log.i(TAG, "Revelación esperando (apagada desde $origen${if (bloqueado) ", bloqueado" else ""})")
            avisar(ctx, p)
        } catch (e: Throwable) {
            Log.w(TAG, "Revelación al apagar: ${e.message}")
        }
    }

    private fun buscarSinVer(ctx: Context, id: Int) = todas(ctx).filter { it.alarma == id && it.vista == 0L && System.currentTimeMillis() - it.creada < 60_000 }.maxByOrNull { it.creada }

    // ---------- Celular apagado a la hora ----------

    /** Anota cuándo tiene que sonar (sonar = la hora original, aunque esté pospuesta). */
    fun anotarEsperado(ctx: Context, id: Int, cuando: Long, sonar: Long) {
        prefs(ctx).edit().putString("esperado_a$id", JSONObject().put("cuando", cuando).put("sonar", sonar).toString()).commit()
    }

    fun olvidarEsperado(ctx: Context, id: Int) { prefs(ctx).edit().remove("esperado_a$id").commit() }

    /**
     * Al prender el celular, antes de volver a armar todo: ¿alguna alarma tenía que sonar mientras estaba apagado?
     * Avisa "te perdiste la alarma" y deja la revelación. Las de una sola vez quedan apagadas (como al apagarlas).
     */
    @Synchronized
    fun revisarPerdidas(ctx: Context) {
        val ahora = System.currentTimeMillis()
        val lista = Almacen.todas(ctx)
        var cambio = false
        for (a in lista) {
            val o = try { prefs(ctx).getString("esperado_a${a.id}", null)?.let { JSONObject(it) } } catch (_: Exception) { null } ?: continue
            val cuando = o.optLong("cuando"); val sonar = o.optLong("sonar", cuando)
            if (!a.activa || cuando > ahora - 30_000 || cuando < ahora - 12 * 3600_000L) continue
            Log.i(TAG, "Alarma ${a.id} (${a.textoHora()}) perdida: el celular estaba apagado a las ${java.text.SimpleDateFormat("HH:mm:ss").format(cuando)}")
            olvidarEsperado(ctx, a.id)
            prefs(ctx).edit().remove("ronda_a${a.id}").commit()
            if (a.dias == 0) { a.activa = false; a.pospuestaHasta = 0; cambio = true }
            anotar(ctx, a, sonar, perdida = true, reserva = false)?.let { avisar(ctx, it) }
        }
        if (cambio) Almacen.guardarTodas(ctx, lista)
    }
}
