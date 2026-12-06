package com.alarma2.app

import android.app.Activity
import android.content.Context
import android.os.CancellationSignal
import android.os.Handler
import android.os.HandlerThread
import android.os.UserManager
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialManagerCallback
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Todo lo que va por internet: cuenta, amigos y alarmas compartidas (Supabase).
 * Nada de esto participa en hacer sonar la alarma: si falla o no hay internet, la alarma suena igual.
 * Las funciones de red bloquean: llamarlas fuera del hilo principal (ver [enSegundoPlano]).
 */
object Nube {
    // Datos públicos por diseño (van dentro de la app). Las reglas del servicio protegen los datos.
    private const val SERVIDOR = "https://rfyrrgfofqauygvgjumq.supabase.co"
    private const val CLAVE = "sb_publishable_RCLH_S_erX8S_HCRqOrXfQ_2pdVYgjb"
    private const val CLIENTE_WEB_GOOGLE = "803783634555-2gq3suaii75l33lqucg59o2mrdci9o5o.apps.googleusercontent.com"
    private const val TAG = "Alarma2"

    class Falla(val codigo: Int, val detalle: String) : Exception("$codigo $detalle")

    data class Perfil(val id: String, val usuario: String, val nombre: String)
    data class Amistad(val otro: Perfil, val aceptada: Boolean, val pedidaPorMi: Boolean)
    /** Votación del día de una alarma ajena. abierta = todavía se puede proponer y votar. */
    data class Votacion(val id: Long, val sonar: Long, val abierta: Boolean, val propuestas: Int) {
        fun cierre() = sonar - 15 * 60_000L
        fun sePuede(ahora: Long = System.currentTimeMillis()) = abierta && cierre() > ahora
    }
    data class Propuesta(val id: String, val autor: Perfil, val tipo: String, val banco: String?, val audio: String?, val nombre: String, val duracionMs: Int, val votos: Int)
    data class Detalle(val votacion: Votacion?, val propuestas: List<Propuesta>, val miVoto: String?, val ganadora: String?)

    data class AlarmaAmigo(val dueno: Perfil, val localId: Int, val hora: Int, val minuto: Int, val dias: Int, val activa: Boolean, val proximo: Long?, val votacion: Votacion? = null) {
        /** Próximo disparo: el que informó el dueño, o calculado si ese ya pasó. */
        fun proximoDisparo(ahora: Long = System.currentTimeMillis()): Long =
            proximo?.takeIf { it > ahora } ?: Alarma(0, hora, minuto, dias, 0).proximoDisparo(ahora)
    }

    private val hilos = Executors.newSingleThreadExecutor()
    fun enSegundoPlano(trabajo: () -> Unit) = hilos.execute {
        try { trabajo() } catch (e: Throwable) { Log.w(TAG, "Nube: ${e.message}") }
    }

    // ---------- Sesión ----------

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("cuenta", Context.MODE_PRIVATE)
    private fun desbloqueado(ctx: Context) = ctx.getSystemService(UserManager::class.java)?.isUserUnlocked ?: false

    fun conCuenta(ctx: Context) = desbloqueado(ctx) && prefs(ctx).getString("refresh", null) != null
    fun yo(ctx: Context): String = prefs(ctx).getString("uid", null) ?: throw Falla(401, "sin cuenta")
    fun nombreGoogle(ctx: Context) = prefs(ctx).getString("nombreGoogle", "") ?: ""

    /** Perfil propio guardado en el celular (para no esperar a internet al dibujar). */
    fun perfilGuardado(ctx: Context): Perfil? {
        val p = prefs(ctx)
        val u = p.getString("usuario", null) ?: return null
        return Perfil(p.getString("uid", "") ?: "", u, p.getString("nombre", "") ?: "")
    }

    private fun guardarSesion(ctx: Context, j: JSONObject) {
        prefs(ctx).edit()
            .putString("acceso", j.getString("access_token"))
            .putString("refresh", j.getString("refresh_token"))
            .putLong("vence", System.currentTimeMillis() + j.optLong("expires_in", 3600) * 1000)
            .putString("uid", j.getJSONObject("user").getString("id"))
            .apply()
    }

    @Synchronized
    private fun token(ctx: Context): String {
        val p = prefs(ctx)
        if (System.currentTimeMillis() > p.getLong("vence", 0) - 60_000) refrescar(ctx)
        return p.getString("acceso", null) ?: throw Falla(401, "sin cuenta")
    }

    @Synchronized
    private fun refrescar(ctx: Context) {
        val r = prefs(ctx).getString("refresh", null) ?: throw Falla(401, "sin cuenta")
        val (c, t) = http("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", r).toString(), null)
        if (c in 400..499) { olvidarSesion(ctx); throw Falla(401, "la sesión venció") }
        if (c >= 300) throw Falla(c, t)
        guardarSesion(ctx, JSONObject(t))
    }

    private fun olvidarSesion(ctx: Context) = prefs(ctx).edit().clear().apply()

    /** Abre "Entrar con Google" y, si sale bien, abre la sesión en el servicio. Avisa en el hilo principal. */
    fun entrarConGoogle(act: Activity, alTerminar: (String?) -> Unit) {
        val crudo = UUID.randomUUID().toString()
        val cifrado = MessageDigest.getInstance("SHA-256").digest(crudo.toByteArray()).joinToString("") { "%02x".format(it) }
        val opcion = GetSignInWithGoogleOption.Builder(CLIENTE_WEB_GOOGLE).setNonce(cifrado).build()
        val pedido = GetCredentialRequest.Builder().addCredentialOption(opcion).build()
        CredentialManager.create(act).getCredentialAsync(act, pedido, CancellationSignal(), act.mainExecutor,
            object : CredentialManagerCallback<GetCredentialResponse, GetCredentialException> {
                override fun onResult(result: GetCredentialResponse) {
                    val cred = result.credential
                    if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                        alTerminar("Google devolvió algo inesperado."); return
                    }
                    val google = GoogleIdTokenCredential.createFrom(cred.data)
                    enSegundoPlano {
                        val error = try {
                            val cuerpo = JSONObject().put("provider", "google").put("id_token", google.idToken).put("nonce", crudo)
                            val (c, t) = http("POST", "/auth/v1/token?grant_type=id_token", cuerpo.toString(), null)
                            if (c >= 300) throw Falla(c, t)
                            guardarSesion(act, JSONObject(t))
                            prefs(act).edit().putString("nombreGoogle", google.displayName ?: "").apply()
                            miPerfil(act)
                            Log.i(TAG, "Entró con Google: ${yo(act)}")
                            null
                        } catch (e: Exception) {
                            Log.w(TAG, "No pudo entrar", e); "No se pudo entrar. ¿Hay internet?"
                        }
                        act.runOnUiThread { alTerminar(error) }
                    }
                }

                override fun onError(e: GetCredentialException) {
                    Log.w(TAG, "Entrar con Google: ${e.type} ${e.message}")
                    alTerminar(if (e is GetCredentialCancellationException) null else "Google no dejó entrar: ${e.message}")
                }
            })
    }

    fun salir(ctx: Context) {
        try { http("POST", "/auth/v1/logout", "{}", token(ctx)) } catch (_: Exception) {}
        olvidarSesion(ctx)
        Log.i(TAG, "Salió de la cuenta")
    }

    // ---------- Pedidos ----------

    private fun http(metodo: String, ruta: String, cuerpo: String?, token: String?, extra: Map<String, String> = emptyMap()): Pair<Int, String> {
        val (c, b) = httpBytes(metodo, ruta, cuerpo?.toByteArray(), token, extra)
        return c to String(b)
    }

    private fun httpBytes(metodo: String, ruta: String, cuerpo: ByteArray?, token: String?, extra: Map<String, String> = emptyMap()): Pair<Int, ByteArray> {
        val c = URL(SERVIDOR + ruta).openConnection() as HttpURLConnection
        try {
            c.requestMethod = metodo
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("apikey", CLAVE)
            c.setRequestProperty("Content-Type", "application/json")
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            extra.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (cuerpo != null) { c.doOutput = true; c.outputStream.use { it.write(cuerpo) } }
            val codigo = c.responseCode
            val datos = (if (codigo < 400) c.inputStream else c.errorStream)?.use { it.readBytes() } ?: ByteArray(0)
            return codigo to datos
        } finally { c.disconnect() }
    }

    private fun rest(ctx: Context, metodo: String, ruta: String, cuerpo: String? = null, extra: Map<String, String> = emptyMap()): String {
        var (c, t) = http(metodo, "/rest/v1/$ruta", cuerpo, token(ctx), extra)
        if (c == 401) { refrescar(ctx); val r = http(metodo, "/rest/v1/$ruta", cuerpo, token(ctx), extra); c = r.first; t = r.second }
        if (c >= 300) throw Falla(c, t)
        return t
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun perfil(o: JSONObject) = Perfil(o.getString("id"), o.getString("usuario"), o.getString("nombre"))

    // ---------- Perfil ----------

    /** Trae el perfil propio (null si todavía no eligió su @ID) y lo guarda en el celular. */
    fun miPerfil(ctx: Context): Perfil? {
        val arr = JSONArray(rest(ctx, "GET", "perfiles?id=eq.${yo(ctx)}&select=id,usuario,nombre"))
        val p = if (arr.length() > 0) perfil(arr.getJSONObject(0)) else null
        prefs(ctx).edit().putString("usuario", p?.usuario).putString("nombre", p?.nombre).apply()
        return p
    }

    /** Crea el perfil. Devuelve un texto de error o null si salió bien. */
    fun crearPerfil(ctx: Context, usuario: String, nombre: String): String? {
        return try {
            rest(ctx, "POST", "perfiles", JSONObject().put("id", yo(ctx)).put("usuario", usuario).put("nombre", nombre).toString())
            miPerfil(ctx)
            Log.i(TAG, "Perfil creado: @$usuario")
            null
        } catch (e: Falla) {
            if (e.detalle.contains("23505")) "Ese @ID ya lo tiene otra persona. Probá con otro." else "No se pudo guardar (${e.codigo})."
        }
    }

    fun buscar(ctx: Context, usuario: String): Perfil? {
        val arr = JSONArray(rest(ctx, "GET", "perfiles?usuario=eq.${enc(usuario)}&select=id,usuario,nombre"))
        return if (arr.length() > 0) perfil(arr.getJSONObject(0)) else null
    }

    // ---------- Amigos ----------

    fun amistades(ctx: Context): List<Amistad> {
        val me = yo(ctx)
        val arr = JSONArray(rest(ctx, "GET",
            "amistades?select=de,para,estado,pd:perfiles!amistades_de_fkey(id,usuario,nombre),pp:perfiles!amistades_para_fkey(id,usuario,nombre)&order=creado"))
        return List(arr.length()) {
            val o = arr.getJSONObject(it)
            val mia = o.getString("de") == me
            Amistad(perfil(o.getJSONObject(if (mia) "pp" else "pd")), o.getString("estado") == "aceptada", mia)
        }
    }

    fun pedirAmistad(ctx: Context, otro: String) {
        rest(ctx, "POST", "amistades", JSONObject().put("de", yo(ctx)).put("para", otro).toString())
        Log.i(TAG, "Solicitud enviada a $otro")
    }

    fun aceptar(ctx: Context, otro: String) {
        rest(ctx, "POST", "rpc/aceptar_amistad", JSONObject().put("otro", otro).toString())
        Log.i(TAG, "Solicitud de $otro aceptada")
    }

    /** Rechazar, cancelar o sacar a un amigo: borra la fila del par. */
    fun borrarAmistad(ctx: Context, otro: String) {
        val me = yo(ctx)
        rest(ctx, "DELETE", "amistades?or=(and(de.eq.$me,para.eq.$otro),and(de.eq.$otro,para.eq.$me))")
        Log.i(TAG, "Amistad con $otro borrada")
    }

    // ---------- Alarmas ----------

    /** Sube la copia de mis alarmas y borra las que ya no están. */
    fun subirAlarmas(ctx: Context, lista: List<Alarma>) {
        val me = yo(ctx)
        val ahora = System.currentTimeMillis()
        if (lista.isNotEmpty()) {
            val arr = JSONArray()
            for (a in lista) arr.put(JSONObject()
                .put("dueno", me).put("local_id", a.id).put("hora", a.hora).put("minuto", a.minuto)
                .put("dias", a.dias).put("activa", a.activa).put("zona", java.util.TimeZone.getDefault().id)
                .put("proximo", if (a.activa) Instant.ofEpochMilli(a.proximoDisparo(ahora)).toString() else JSONObject.NULL)
                .put("actualizado", Instant.ofEpochMilli(ahora).toString()))
            rest(ctx, "POST", "alarmas?on_conflict=dueno,local_id", arr.toString(),
                mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"))
        }
        val quedan = if (lista.isEmpty()) "" else "&local_id=not.in.(${lista.joinToString(",") { it.id.toString() }})"
        rest(ctx, "DELETE", "alarmas?dueno=eq.$me$quedan")
        Log.i(TAG, "Subí ${lista.size} alarmas")
    }

    private fun fecha(o: JSONObject, campo: String) =
        if (o.isNull(campo)) null else OffsetDateTime.parse(o.getString(campo)).toInstant().toEpochMilli()

    private fun votacion(o: JSONObject): Votacion {
        val c = o.optJSONArray("propuestas")
        return Votacion(o.getLong("id"), fecha(o, "sonar")!!, o.getString("estado") == "abierta",
            if (c != null && c.length() > 0) c.getJSONObject(0).optInt("count", 0) else 0)
    }

    /**
     * Alarmas de mis amigos, cada una con su votación pendiente (la próxima que no sonó).
     * Las reglas del servicio ya filtran: solo llegan las de amigos aceptados.
     */
    fun alarmasDeAmigos(ctx: Context): List<AlarmaAmigo> {
        val ahora = enc(Instant.now().toString())
        val arr = JSONArray(rest(ctx, "GET", "alarmas?dueno=neq.${yo(ctx)}" +
            "&select=local_id,hora,minuto,dias,activa,proximo,perfiles(id,usuario,nombre),votaciones(id,sonar,estado,propuestas(count))" +
            "&votaciones.sonar=gt.$ahora&votaciones.order=sonar"))
        return List(arr.length()) {
            val o = arr.getJSONObject(it)
            val vs = o.optJSONArray("votaciones")
            AlarmaAmigo(perfil(o.getJSONObject("perfiles")), o.getInt("local_id"), o.getInt("hora"), o.getInt("minuto"), o.getInt("dias"),
                o.getBoolean("activa"), fecha(o, "proximo"), if (vs != null && vs.length() > 0) votacion(vs.getJSONObject(0)) else null)
        }
    }

    // ---------- Complot: propuestas y votos ----------

    /** Votación de una alarma ajena con sus propuestas (de la primera a la última) y los votos. */
    fun detalle(ctx: Context, dueno: String, localId: Int): Detalle {
        val ahora = enc(Instant.now().toString())
        val vs = JSONArray(rest(ctx, "GET", "votaciones?dueno=eq.$dueno&local_id=eq.$localId&sonar=gt.$ahora&order=sonar&limit=1&select=id,sonar,estado,ganadora"))
        if (vs.length() == 0) return Detalle(null, emptyList(), null, null)
        val vo = vs.getJSONObject(0)
        val v = votacion(vo)
        val votos = JSONArray(rest(ctx, "GET", "votos?votacion=eq.${v.id}&select=votante,propuesta"))
        val cuenta = HashMap<String, Int>()
        var mio: String? = null
        val me = yo(ctx)
        for (i in 0 until votos.length()) {
            val o = votos.getJSONObject(i)
            cuenta.merge(o.getString("propuesta"), 1, Int::plus)
            if (o.getString("votante") == me) mio = o.getString("propuesta")
        }
        val ps = JSONArray(rest(ctx, "GET", "propuestas?votacion=eq.${v.id}&order=creado" +
            "&select=id,tipo,banco,audio,nombre,duracion_ms,autor:perfiles(id,usuario,nombre)"))
        val lista = List(ps.length()) {
            val o = ps.getJSONObject(it)
            Propuesta(o.getString("id"), perfil(o.getJSONObject("autor")), o.getString("tipo"), o.optString("banco").takeIf { b -> b.isNotEmpty() && !o.isNull("banco") },
                o.optString("audio").takeIf { a -> a.isNotEmpty() && !o.isNull("audio") }, o.getString("nombre"), o.getInt("duracion_ms"), cuenta[o.getString("id")] ?: 0)
        }
        return Detalle(v.copy(propuestas = lista.size), lista, mio, if (vo.isNull("ganadora")) null else vo.getString("ganadora"))
    }

    /**
     * Manda una propuesta. Si es grabada o subida, primero sube el audio. Devuelve null si salió bien
     * o el texto para mostrar si no.
     */
    fun proponer(ctx: Context, votacion: Long, tipo: String, nombre: String, duracionMs: Int, banco: String? = null, wav: java.io.File? = null): String? {
        return try {
            val me = yo(ctx)
            val cuerpo = JSONObject().put("votacion", votacion).put("autor", me).put("tipo", tipo)
                .put("nombre", nombre.take(40)).put("duracion_ms", duracionMs)
            if (banco != null) cuerpo.put("banco", banco)
            if (wav != null) {
                val ruta = "$votacion/$me.wav"
                var (c, t) = httpBytes("POST", "/storage/v1/object/audios/$ruta", wav.readBytes(), token(ctx),
                    mapOf("Content-Type" to "audio/wav", "x-upsert" to "true"))
                if (c == 401) { refrescar(ctx); val r = httpBytes("POST", "/storage/v1/object/audios/$ruta", wav.readBytes(), token(ctx), mapOf("Content-Type" to "audio/wav", "x-upsert" to "true")); c = r.first; t = r.second }
                if (c >= 300) { Log.w(TAG, "Subir audio: $c ${String(t)}"); return if (c == 403 || c == 400) "El complot ya cerró o no podés proponer acá." else "No se pudo subir el audio. ¿Hay internet?" }
                cuerpo.put("audio", ruta)
            }
            rest(ctx, "POST", "propuestas", cuerpo.toString())
            Log.i(TAG, "Propuesta mandada: $tipo ${banco ?: ""} en votación $votacion")
            null
        } catch (e: Falla) {
            Log.w(TAG, "Proponer: ${e.detalle}")
            when {
                e.detalle.contains("propuestas_banco_unico") -> "Ese sonido ya lo propusieron. Podés votarlo."
                e.detalle.contains("23505") -> "Ya propusiste un sonido para esta alarma."
                e.codigo == 403 || e.detalle.contains("42501") -> "El complot ya cerró: no se puede proponer."
                else -> "No se pudo mandar (${e.codigo})."
            }
        } catch (e: Exception) {
            "No se pudo mandar. ¿Hay internet?"
        }
    }

    /** Vota (o cambia el voto). Devuelve null si salió bien. */
    fun votar(ctx: Context, votacion: Long, propuesta: String): String? = try {
        rest(ctx, "POST", "votos?on_conflict=votacion,votante",
            JSONObject().put("votacion", votacion).put("votante", yo(ctx)).put("propuesta", propuesta).toString(),
            mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"))
        Log.i(TAG, "Voto en votación $votacion: $propuesta")
        null
    } catch (e: Falla) {
        Log.w(TAG, "Votar: ${e.detalle}")
        if (e.codigo == 403 || e.detalle.contains("42501")) "El complot ya cerró: no se puede votar." else "No se pudo votar (${e.codigo})."
    } catch (e: Exception) { "No se pudo votar. ¿Hay internet?" }

    /** Retira mi voto (solo con la votación abierta). Devuelve null si salió bien. */
    fun retirarVoto(ctx: Context, votacion: Long): String? = try {
        val r = rest(ctx, "DELETE", "votos?votacion=eq.$votacion&votante=eq.${yo(ctx)}", null,
            mapOf("Prefer" to "return=representation"))
        if (JSONArray(r).length() == 0) "El complot ya cerró: el voto queda." else {
            Log.i(TAG, "Voto retirado en votación $votacion"); null
        }
    } catch (e: Falla) {
        Log.w(TAG, "Retirar voto: ${e.detalle}")
        "No se pudo retirar (${e.codigo})."
    } catch (e: Exception) { "No se pudo retirar. ¿Hay internet?" }

    /** Un sonido para mi alarma, en el orden del cierre (ganador primero). */
    data class Sonido(val posicion: Int, val propuesta: String, val banco: String?, val audio: String?)
    /** Votación cerrada de mi alarma. sonidos vacío = nadie propuso. */
    data class MisSonidos(val votacion: Long, val sonar: Long, val sonidos: List<Sonido>)

    /**
     * Lo que va a sonar en mi alarma, solo si la votación ya cerró (antes, null: no se puede espiar).
     * Nunca se muestra en pantalla: solo lo usa la alarma.
     */
    fun misSonidos(ctx: Context, localId: Int): MisSonidos? {
        val arr = JSONArray(rest(ctx, "POST", "rpc/mis_sonidos", JSONObject().put("p_local", localId).toString()))
        if (arr.length() == 0) return null
        val o0 = arr.getJSONObject(0)
        val lista = ArrayList<Sonido>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.isNull("posicion") || o.isNull("propuesta")) continue
            lista.add(Sonido(o.getInt("posicion"), o.getString("propuesta"),
                if (o.isNull("banco")) null else o.getString("banco"), if (o.isNull("audio")) null else o.getString("audio")))
        }
        return MisSonidos(o0.getLong("votacion"), fecha(o0, "sonar")!!, lista.sortedBy { it.posicion })
    }

    /**
     * La revelación de una alarma propia que ya sonó (o tenía que sonar) a la hora "sonar".
     * Devuelve el texto tal cual lo manda el servicio ("null" si no hubo complot), para guardarlo en el celular.
     */
    fun revelacion(ctx: Context, localId: Int, sonar: Long): String =
        rest(ctx, "POST", "rpc/revelacion", JSONObject().put("p_local", localId).put("p_sonar", Instant.ofEpochMilli(sonar).toString()).toString())

    /** Avisa al servicio que el dueño ya vio la revelación: desde ahí sus audios se pueden borrar del depósito. */
    fun marcarRevelada(ctx: Context, votacion: Long) {
        rest(ctx, "POST", "rpc/marcar_revelada", JSONObject().put("p_votacion", votacion).toString())
        Log.i(TAG, "Revelación vista: votación $votacion")
    }

    /** Baja un audio del depósito a un archivo (sin guardarlo en otro lado). */
    fun bajarAudioA(ctx: Context, ruta: String, destino: java.io.File) {
        var (c, b) = httpBytes("GET", "/storage/v1/object/authenticated/audios/$ruta", null, token(ctx))
        if (c == 401) { refrescar(ctx); val r = httpBytes("GET", "/storage/v1/object/authenticated/audios/$ruta", null, token(ctx)); c = r.first; b = r.second }
        if (c >= 300) throw Falla(c, String(b))
        destino.parentFile?.mkdirs()
        destino.writeBytes(b)
    }

    /** Baja el audio de una propuesta (queda guardado en el celular para no bajarlo de nuevo). */
    fun bajarAudio(ctx: Context, ruta: String): java.io.File {
        val f = java.io.File(ctx.cacheDir, "audios/" + ruta.replace('/', '_'))
        if (f.exists() && f.length() > 44) return f
        var (c, b) = httpBytes("GET", "/storage/v1/object/authenticated/audios/$ruta", null, token(ctx))
        if (c == 401) { refrescar(ctx); val r = httpBytes("GET", "/storage/v1/object/authenticated/audios/$ruta", null, token(ctx)); c = r.first; b = r.second }
        if (c >= 300) throw Falla(c, String(b))
        f.parentFile?.mkdirs()
        f.writeBytes(b)
        return f
    }
}

/**
 * Sube las alarmas un ratito después de cada cambio, en otro hilo.
 * Si no hay internet, deja un trabajo anotado en Android que corre solo apenas vuelve la conexión
 * (aunque la app esté cerrada). Nada de esto toca la alarma del celular.
 */
object Sincro {
    private const val TRABAJO = 7701
    private val hilo = HandlerThread("sincro").apply { start() }
    private val manejador = Handler(hilo.looper)
    private var app: Context? = null
    private val tarea = Runnable {
        val ctx = app ?: return@Runnable
        if (!subirAhora(ctx)) reintentarConConexion(ctx)
    }

    fun avisar(ctx: Context) {
        try {
            app = ctx.applicationContext
            manejador.removeCallbacks(tarea)
            manejador.postDelayed(tarea, 1500)
        } catch (_: Throwable) {}
    }

    /** Sube ya. Devuelve false si hay que volver a probar más tarde (sin internet, celular bloqueado). */
    fun subirAhora(ctx: Context): Boolean {
        return try {
            if (!Nube.conCuenta(ctx)) {
                // Recién prendido y bloqueado: la cuenta no se puede leer todavía, se reintenta.
                val bloqueado = !(ctx.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true)
                return !bloqueado
            }
            if (Nube.perfilGuardado(ctx) == null) return true
            Nube.subirAlarmas(ctx, Almacen.todas(ctx))
            ctx.getSystemService(android.app.job.JobScheduler::class.java)?.cancel(TRABAJO)
            true
        } catch (e: Throwable) {
            Log.w("Alarma2", "No se pudieron subir las alarmas: ${e.message}")
            false
        }
    }

    fun reintentarConConexion(ctx: Context) {
        try {
            val js = ctx.getSystemService(android.app.job.JobScheduler::class.java) ?: return
            val info = android.app.job.JobInfo.Builder(TRABAJO, android.content.ComponentName(ctx, SincroTrabajo::class.java))
                .setRequiredNetworkType(android.app.job.JobInfo.NETWORK_TYPE_ANY)
                .setBackoffCriteria(30_000, android.app.job.JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .setPersisted(true)
                .build()
            js.schedule(info)
            Log.i("Alarma2", "Subida pendiente: se hace sola cuando vuelva internet")
        } catch (e: Throwable) {
            Log.w("Alarma2", "No se pudo dejar la subida pendiente: ${e.message}")
        }
    }
}

/** Trabajo que Android corre cuando vuelve la conexión: sube la copia de las alarmas. */
class SincroTrabajo : android.app.job.JobService() {
    override fun onStartJob(p: android.app.job.JobParameters): Boolean {
        Thread {
            val ok = Sincro.subirAhora(applicationContext)
            Log.i("Alarma2", if (ok) "Volvió internet: alarmas subidas" else "Volvió internet pero no se pudo subir; se reintenta")
            jobFinished(p, !ok)
        }.start()
        return true
    }

    override fun onStopJob(p: android.app.job.JobParameters) = true
}
