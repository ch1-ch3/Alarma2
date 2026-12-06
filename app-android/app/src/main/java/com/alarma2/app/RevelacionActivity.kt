package com.alarma2.app

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * La revelación: quién propuso el sonido que te despertó, cómo se llama, quiénes lo votaron
 * (los cómplices) y los que perdieron, para escucharlos. Solo después de apagar del todo.
 * Si nadie propuso, lo dice con gracia, sin inventar ganador.
 */
class RevelacionActivity : Activity() {

    private val TAG = "Alarma2"
    private lateinit var contenido: LinearLayout
    private var p: Revelar.Pendiente? = null
    private val reloj = Handler(Looper.getMainLooper())
    /** Botones de escuchar, para cambiarles el ícono (play/stop) cuando arranca o para un sonido. */
    private val botones = HashMap<String, ImageView>()

    data class Persona(val usuario: String, val nombre: String)
    data class Sonido(val id: String, val posicion: Int, val nombre: String, val banco: String?, val audio: String?, val autor: Persona, val votantes: List<Persona>)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        contenido = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pd = Estilo.dp(this@RevelacionActivity, 20)
            setPadding(pd, pd, pd, pd)
        }
        val scroll = ScrollView(this).apply { setBackgroundColor(Estilo.FONDO); addView(contenido) }
        setContentView(scroll)
        Bordes.aplicar(scroll, arriba = contenido, abajo = contenido)
        abrir(intent?.getStringExtra(Revelar.EXTRA_CLAVE))
    }

    override fun onNewIntent(intent: android.content.Intent?) {
        super.onNewIntent(intent)
        abrir(intent?.getStringExtra(Revelar.EXTRA_CLAVE))
    }

    private fun abrir(clave: String?) {
        val r = Revelar.buscar(this, clave) ?: Revelar.pendiente(this)
        if (r == null) { finish(); return }
        p = r
        Revelar.sacarAviso(this, r)
        Parlante.alCambiar = { runOnUiThread { pintarBotones() } }
        if (r.datos != null) mostrar(r) else cargar(r)
    }

    override fun onResume() {
        super.onResume()
        // Si quedó abierta una revelación vieja y llegó otra nueva, se pasa a la nueva.
        val nueva = Revelar.pendiente(this)
        if (nueva != null && nueva.clave != p?.clave && p?.vista != 0L) {
            Log.i(TAG, "Revelación: había una vieja abierta, se pasa a ${nueva.clave}")
            abrir(nueva.clave)
        }
    }

    override fun onPause() {
        super.onPause()
        if (isFinishing) { Parlante.parar(); Parlante.alCambiar = null }
    }

    // ---------- Pedir al servicio ----------

    private fun cargar(r: Revelar.Pendiente) {
        contenido.removeAllViews()
        contenido.addView(Estilo.espacio(this, 120))
        contenido.addView(Estilo.icono(this, R.drawable.ic_complot, Estilo.MOSTAZA, 96).apply {
            layoutParams = LinearLayout.LayoutParams(Estilo.dp(this@RevelacionActivity, 96), Estilo.dp(this@RevelacionActivity, 96)).apply { gravity = Gravity.CENTER_HORIZONTAL }
            animate().rotationBy(-12f).setDuration(300).withEndAction { animate().rotationBy(24f).setDuration(300).withEndAction { animate().rotationBy(-12f).setDuration(300) } }
        })
        contenido.addView(Estilo.espacio(this, 18))
        contenido.addView(centrado(Estilo.tituloTexto(this, "Destapando el complot…", 26f, Estilo.LINO)))
        Nube.enSegundoPlano {
            val desbloqueado = getSystemService(android.os.UserManager::class.java)?.isUserUnlocked ?: true
            if (desbloqueado && !Nube.conCuenta(this)) {
                // Sin cuenta no hubo complot: no hay nada que revelar.
                r.vista = System.currentTimeMillis(); r.datos = "null"; Revelar.guardar(this, r)
                runOnUiThread { finish() }
                return@enSegundoPlano
            }
            val datos = try { Nube.revelacion(this, r.alarma, r.sonar).trim() } catch (e: Exception) {
                Log.w(TAG, "Revelación ${r.clave}: no se pudo pedir (${e.message})"); null
            }
            if (datos == null) { runOnUiThread { sinInternet(r) }; return@enSegundoPlano }
            // Los audios quedan guardados en el celular: así se pueden escuchar aunque el servicio ya los haya borrado.
            val todos = guardarAudios(r, datos)
            r.datos = datos; r.vista = System.currentTimeMillis()
            Revelar.guardar(this, r)
            Log.i(TAG, "Revelación ${r.clave} mostrada (${sonidos(datos).size} sonidos)")
            if (todos) votacionDe(datos)?.let { v -> try { Nube.marcarRevelada(this, v) } catch (e: Exception) { Log.w(TAG, "Marcar revelada: ${e.message}") } }
            runOnUiThread { if (!isFinishing) mostrar(r) }
        }
    }

    private fun sinInternet(r: Revelar.Pendiente) {
        contenido.removeAllViews()
        contenido.addView(Estilo.espacio(this, 100))
        contenido.addView(Estilo.icono(this, R.drawable.ic_lock, Estilo.MOSTAZA, 80).apply {
            layoutParams = LinearLayout.LayoutParams(Estilo.dp(this@RevelacionActivity, 80), Estilo.dp(this@RevelacionActivity, 80)).apply { gravity = Gravity.CENTER_HORIZONTAL }
        })
        contenido.addView(Estilo.espacio(this, 14))
        contenido.addView(centrado(Estilo.tituloTexto(this, "El secreto sigue a salvo", 26f, Estilo.LINO)))
        contenido.addView(Estilo.espacio(this, 8))
        contenido.addView(centrado(Estilo.etiqueta(this, "Sin internet no se puede destapar el complot de las ${r.hora}. Te espera hasta que vuelva la conexión.", 16f, Estilo.TEXTO_SUAVE)))
        contenido.addView(Estilo.espacio(this, 28))
        contenido.addView(Estilo.boton(this, "Probar de nuevo") { cargar(r) })
        contenido.addView(Estilo.espacio(this, 12))
        contenido.addView(Estilo.boton(this, "Después", Estilo.TipoBoton.SUAVE, 16f) { finish() })
    }

    private fun carpeta() = File(filesDir, "revelar").apply { mkdirs() }
    private fun archivo(votacion: Long, s: Sonido) = File(carpeta(), "${votacion}_${s.posicion}.wav")

    /** Copia o baja los audios de la revelación al celular. Devuelve true si están todos. */
    private fun guardarAudios(r: Revelar.Pendiente, datos: String): Boolean {
        val v = votacionDe(datos) ?: return true
        val ahora = System.currentTimeMillis()
        carpeta().listFiles()?.filter { ahora - it.lastModified() > 4 * 24 * 3600_000L }?.forEach { it.delete() }
        var todos = true
        for (s in sonidos(datos)) {
            val ruta = s.audio ?: continue
            val f = archivo(v, s)
            if (f.exists() && f.length() > 44) continue
            try {
                val local = Ganador.archivoLocal(this, r.alarma, v, s.posicion)
                // Lo bajado para sonar sirve si está sano; si no (roto o mudo), se baja de nuevo.
                if (local != null && Ganador.seEscucha(local)) local.copyTo(f, overwrite = true) else Nube.bajarAudioA(this, ruta, f)
            } catch (e: Exception) {
                Log.w(TAG, "Revelación: no se pudo guardar el audio ${s.posicion} (${e.message})"); todos = false
            }
        }
        return todos
    }

    private fun votacionDe(datos: String): Long? = try { JSONObject(datos).getLong("votacion") } catch (_: Exception) { null }

    private fun sonidos(datos: String): List<Sonido> = try {
        val arr = JSONObject(datos).optJSONArray("propuestas") ?: JSONArray()
        List(arr.length()) {
            val o = arr.getJSONObject(it)
            val a = o.getJSONObject("autor")
            val vs = o.optJSONArray("votantes") ?: JSONArray()
            Sonido(o.getString("id"), o.getInt("posicion"), o.getString("nombre"),
                if (o.isNull("banco")) null else o.getString("banco"), if (o.isNull("audio")) null else o.getString("audio"),
                Persona(a.getString("usuario"), a.getString("nombre")),
                List(vs.length()) { k -> vs.getJSONObject(k).let { x -> Persona(x.getString("usuario"), x.getString("nombre")) } })
        }.sortedBy { it.posicion }
    } catch (_: Exception) { emptyList() }

    // ---------- Pantalla ----------

    private fun mostrar(r: Revelar.Pendiente) {
        contenido.removeAllViews()
        botones.clear()
        val datos = r.datos ?: "null"
        val lista = sonidos(datos)
        val v = votacionDe(datos)

        if (r.perdida) contenido.addView(cartel("Te perdiste la alarma de las ${r.hora}: el celular estaba apagado.", R.drawable.ic_warning))

        if (lista.isEmpty() || v == null) { nadie(r); return }
        val gan = lista.first()
        val sonoReserva = r.reserva && !r.perdida
        if (sonoReserva) contenido.addView(cartel("Sonó la reserva: el sonido del complot no llegó a bajar.", R.drawable.ic_warning))

        // Arriba: el redoble.
        contenido.addView(Estilo.espacio(this, 8))
        contenido.addView(centrado(Estilo.etiqueta(this, "EL COMPLOT DE LAS ${r.hora}", 14f, Estilo.MOSTAZA, fuerte = true).apply { letterSpacing = 0.18f }))
        contenido.addView(Estilo.espacio(this, 6))
        val redoble = centrado(Estilo.tituloTexto(this, if (r.perdida || sonoReserva) "Te iba a despertar…" else "Te despertó…", 30f, Estilo.LINO, extra = true))
        contenido.addView(redoble)
        contenido.addView(Estilo.espacio(this, 18))

        // La tarjeta del culpable.
        val t = Estilo.tarjeta(this).apply { gravity = Gravity.CENTER_HORIZONTAL }
        t.addView(avatar(gan.autor))
        t.addView(Estilo.espacio(this, 12))
        t.addView(centrado(Estilo.tituloTexto(this, gan.autor.nombre, 32f, Estilo.TINTA, extra = true)))
        t.addView(centrado(Estilo.etiqueta(this, "@${gan.autor.usuario}", 16f, Estilo.TINTA_SUAVE, fuerte = true)))
        t.addView(Estilo.espacio(this, 14))
        t.addView(centrado(Estilo.conIcono(Estilo.etiqueta(this, "“${gan.nombre}”", 20f, Estilo.TINTA, fuerte = true), R.drawable.ic_campaign, 22)).apply {
            background = Estilo.redondo(Estilo.CAJA_LINO, Estilo.dpf(this@RevelacionActivity, 18f))
            val pd = Estilo.dp(this@RevelacionActivity, 12)
            setPadding(pd, pd, pd, pd)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        t.addView(Estilo.espacio(this, 16))
        val escuchar = Estilo.boton(this, if (r.perdida || sonoReserva) "Escuchar" else "Volver a escuchar", icono = R.drawable.ic_play) { tocar(v, gan) }
        t.addView(escuchar)
        contenido.addView(t)
        // Aparece de golpe, como cuando se destapa algo.
        t.alpha = 0f; t.scaleX = 0.6f; t.scaleY = 0.6f
        t.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(700).setDuration(450).setInterpolator(OvershootInterpolator(2.2f)).start()

        // Los cómplices.
        contenido.addView(Estilo.espacio(this, 8))
        contenido.addView(titulo("Cómplices", R.drawable.ic_group))
        if (gan.votantes.isEmpty()) {
            contenido.addView(Estilo.etiqueta(this, if (lista.size == 1) "Nadie lo votó: era el único y ganó igual." else "Nadie lo votó: ganó por llegar primero.", 16f, Estilo.TEXTO_SUAVE))
        } else {
            val caja = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            var fila = Estilo.fila(this)
            gan.votantes.forEachIndexed { i, c ->
                if (i > 0 && i % 2 == 0) { caja.addView(fila); fila = Estilo.fila(this).apply { setPadding(0, Estilo.dp(this@RevelacionActivity, 8), 0, 0) } }
                fila.addView(Estilo.chip(this, c.nombre, Estilo.LINO, Estilo.TINTA, icono = R.drawable.ic_thumb_up).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, Estilo.dp(this@RevelacionActivity, 8), 0) }
                })
            }
            caja.addView(fila)
            contenido.addView(caja)
        }

        // Los que perdieron.
        val perdedores = lista.drop(1)
        if (perdedores.isNotEmpty()) {
            contenido.addView(Estilo.espacio(this, 10))
            contenido.addView(titulo("Los que perdieron", R.drawable.ic_library_music))
            for (s in perdedores) contenido.addView(tarjetaPerdedor(v, s))
        }

        contenido.addView(Estilo.espacio(this, 14))
        contenido.addView(Estilo.boton(this, "Listo", Estilo.TipoBoton.SUAVE, 16f) { finish() })
        pintarBotones()
    }

    /** Nadie propuso: lo dice con gracia, sin inventar ganador. */
    private fun nadie(r: Revelar.Pendiente) {
        contenido.addView(Estilo.espacio(this, 60))
        contenido.addView(Estilo.icono(this, R.drawable.ic_complot, Estilo.LINO_APAGADO, 110).apply {
            layoutParams = LinearLayout.LayoutParams(Estilo.dp(this@RevelacionActivity, 110), Estilo.dp(this@RevelacionActivity, 110)).apply { gravity = Gravity.CENTER_HORIZONTAL }
            alpha = 0f; rotation = -20f
            animate().alpha(1f).rotation(0f).setStartDelay(300).setDuration(600).setInterpolator(OvershootInterpolator(1.5f)).start()
        })
        contenido.addView(Estilo.espacio(this, 16))
        contenido.addView(centrado(Estilo.tituloTexto(this, "Nadie se complotó hoy", 30f, Estilo.LINO, extra = true)))
        contenido.addView(Estilo.espacio(this, 10))
        contenido.addView(centrado(Estilo.etiqueta(this,
            if (r.perdida) "Ni tus amigos ni tu alarma: hoy nadie hizo nada."
            else "Sonó la de reserva. Tus cómplices siguen durmiendo.", 17f, Estilo.TEXTO_SUAVE)))
        contenido.addView(Estilo.espacio(this, 32))
        contenido.addView(Estilo.boton(this, "Qué amigos…") { finish() })
    }

    private fun tarjetaPerdedor(v: Long, s: Sonido): View {
        val t = Estilo.tarjetaOscura(this)
        val f = Estilo.fila(this)
        val b = botonTocar(s) { tocar(v, s) }
        f.addView(b)
        val textos = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Estilo.dp(this@RevelacionActivity, 14), 0, 0, 0)
            layoutParams = Estilo.ancho()
        }
        textos.addView(Estilo.etiqueta(this, s.nombre, 18f, Estilo.LINO, fuerte = true))
        val votos = s.votantes.size
        textos.addView(Estilo.etiqueta(this, "de ${s.autor.nombre} · ${if (votos == 1) "1 voto" else "$votos votos"}", 14f, Estilo.TEXTO_SUAVE))
        f.addView(textos)
        t.addView(f)
        return t
    }

    private fun botonTocar(s: Sonido, accion: () -> Unit): ImageView =
        Estilo.icono(this, R.drawable.ic_play, Estilo.TINTA, 28).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val tam = Estilo.dp(this@RevelacionActivity, 52)
            background = Estilo.conRelieve(this@RevelacionActivity, Estilo.MOSTAZA, Estilo.MOSTAZA_SOMBRA, Estilo.dpf(this@RevelacionActivity, 999f), Estilo.dp(this@RevelacionActivity, 4))
            val pd = Estilo.dp(this@RevelacionActivity, 12)
            setPadding(pd, pd, pd, pd + Estilo.dp(this@RevelacionActivity, 4))
            layoutParams = LinearLayout.LayoutParams(tam, tam + Estilo.dp(this@RevelacionActivity, 4))
            contentDescription = "Escuchar"
            setOnClickListener { if (Parlante.sonando == s.id) Parlante.parar() else accion() }
            botones[s.id] = this
        }

    private fun pintarBotones() {
        for ((id, b) in botones) {
            val suena = Parlante.sonando == id
            b.setImageResource(if (suena) R.drawable.ic_stop else R.drawable.ic_play)
            b.contentDescription = if (suena) "Parar" else "Escuchar"
        }
    }

    private fun tocar(v: Long, s: Sonido) {
        if (Parlante.sonando == s.id) { Parlante.parar(); return }
        if (s.banco != null) { Parlante.tocar(this, s.id, asset = "banco/${s.banco}.wav"); return }
        val f = archivo(v, s)
        if (f.exists() && f.length() > 44) { Parlante.tocar(this, s.id, archivo = f); return }
        val ruta = s.audio ?: return
        Nube.enSegundoPlano {
            val ok = try { Nube.bajarAudioA(this, ruta, f); true } catch (e: Exception) { false }
            runOnUiThread {
                if (ok) Parlante.tocar(this, s.id, archivo = f)
                else android.widget.Toast.makeText(this, "Ese audio ya no está.", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ---------- Piezas ----------

    /** Círculo mostaza con la inicial del culpable. */
    private fun avatar(p: Persona): View = TextView(this).apply {
        text = (p.nombre.trim().firstOrNull() ?: p.usuario.firstOrNull() ?: '?').uppercase()
        textSize = 44f
        typeface = Estilo.tituloExtra(this@RevelacionActivity)
        setTextColor(Estilo.TINTA)
        gravity = Gravity.CENTER
        val tam = Estilo.dp(this@RevelacionActivity, 96)
        background = Estilo.conRelieve(this@RevelacionActivity, Estilo.MOSTAZA, Estilo.MOSTAZA_SOMBRA, Estilo.dpf(this@RevelacionActivity, 999f), Estilo.dp(this@RevelacionActivity, 5))
        setPadding(0, 0, 0, Estilo.dp(this@RevelacionActivity, 5))
        layoutParams = LinearLayout.LayoutParams(tam, tam + Estilo.dp(this@RevelacionActivity, 5)).apply { gravity = Gravity.CENTER_HORIZONTAL }
    }

    private fun titulo(txt: String, icono: Int) = Estilo.conIcono(Estilo.tituloTexto(this, txt, 20f, Estilo.MOSTAZA), icono, 22).apply {
        setPadding(0, Estilo.dp(this@RevelacionActivity, 12), 0, Estilo.dp(this@RevelacionActivity, 10))
    }

    private fun cartel(txt: String, icono: Int) = Estilo.conIcono(Estilo.etiqueta(this, txt, 15f, Estilo.LINO, fuerte = true), icono, 22).apply {
        background = Estilo.redondo(Estilo.PICANTE, Estilo.dpf(this@RevelacionActivity, 18f))
        val pd = Estilo.dp(this@RevelacionActivity, 14)
        setPadding(pd, pd, pd, pd)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { setMargins(0, 0, 0, Estilo.dp(this@RevelacionActivity, 14)) }
    }

    private fun <T : TextView> centrado(v: T): T = v.apply {
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }
}
