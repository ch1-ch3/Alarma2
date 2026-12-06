package com.alarma2.app

import android.Manifest
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * Pantalla de la alarma de un amigo: propuestas (escuchar, quién, votos), votar y proponer.
 * Solo la ven los amigos: el dueño nunca llega acá con sus propias alarmas.
 */
class ComplotActivity : Activity() {

    companion object {
        private const val PEDIR_MICROFONO = 5
        private const val ELEGIR_ARCHIVO = 9

        fun abrir(ctx: Context, a: Nube.AlarmaAmigo) {
            ctx.startActivity(Intent(ctx, ComplotActivity::class.java)
                .putExtra("dueno", a.dueno.id).putExtra("usuario", a.dueno.usuario).putExtra("nombre", a.dueno.nombre)
                .putExtra("local", a.localId).putExtra("hora", a.hora).putExtra("minuto", a.minuto).putExtra("dias", a.dias))
        }
    }

    private lateinit var dueno: Nube.Perfil
    private var localId = 0
    private var hora = 0
    private var minuto = 0
    private var dias = 0
    private lateinit var contenido: LinearLayout
    private var detalle: Nube.Detalle? = null
    private var fallo = false
    private var pidiendo = false
    private var mandando = false
    private val reloj = Handler(Looper.getMainLooper())
    private val refresco = object : Runnable {
        override fun run() { cargar(); reloj.postDelayed(this, 10_000) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dueno = Nube.Perfil(intent.getStringExtra("dueno") ?: "", intent.getStringExtra("usuario") ?: "", intent.getStringExtra("nombre") ?: "")
        localId = intent.getIntExtra("local", 0)
        hora = intent.getIntExtra("hora", 0)
        minuto = intent.getIntExtra("minuto", 0)
        dias = intent.getIntExtra("dias", 0)

        val raiz = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Estilo.FONDO) }
        val arriba = Estilo.fila(this).apply {
            val p = Estilo.dp(this@ComplotActivity, 14)
            setPadding(p, p, p, Estilo.dp(this@ComplotActivity, 6))
        }
        arriba.addView(Estilo.icono(this, R.drawable.ic_arrow_back, Estilo.LINO, 28).apply {
            val p = Estilo.dp(this@ComplotActivity, 10)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(Estilo.dp(this@ComplotActivity, 48), Estilo.dp(this@ComplotActivity, 48))
            contentDescription = "Volver"
            setOnClickListener { finish() }
        })
        arriba.addView(Estilo.tituloTexto(this, "Complot", 24f, Estilo.MOSTAZA, extra = true).apply {
            setPadding(Estilo.dp(this@ComplotActivity, 8), 0, 0, 0)
        })
        raiz.addView(arriba)
        contenido = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = Estilo.dp(this@ComplotActivity, 18)
            setPadding(p, Estilo.dp(this@ComplotActivity, 4), p, Estilo.dp(this@ComplotActivity, 28))
        }
        raiz.addView(ScrollView(this).apply {
            addView(contenido)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        })
        setContentView(raiz)
        Bordes.aplicar(raiz, arriba = arriba, abajo = contenido)
        mostrar()
    }

    override fun onResume() {
        super.onResume()
        Parlante.alCambiar = { runOnUiThread { mostrar() } }
        reloj.post(refresco)
    }

    override fun onPause() {
        super.onPause()
        reloj.removeCallbacks(refresco)
        Parlante.alCambiar = null
        Parlante.parar()
    }

    private fun cargar() {
        if (pidiendo || !Nube.conCuenta(this)) return
        pidiendo = true
        Nube.enSegundoPlano {
            val d = try { Nube.detalle(this, dueno.id, localId) } catch (e: Exception) { Log.w("Alarma2", "Complot: ${e.message}"); null }
            runOnUiThread {
                pidiendo = false
                val cambio = d != detalle || (d == null) != fallo
                if (d != null) detalle = d
                fallo = d == null
                if (cambio && !isFinishing) mostrar()
            }
        }
    }

    // ---------- Dibujo ----------

    private fun mostrar() {
        contenido.removeAllViews()
        val ahora = System.currentTimeMillis()
        val d = detalle
        val v = d?.votacion
        val yo = Nube.perfilGuardado(this)?.id

        val cabeza = Estilo.tarjetaOscura(this)
        cabeza.addView(Estilo.etiqueta(this, dueno.nombre, 17f, Estilo.MOSTAZA, fuerte = true))
        cabeza.addView(Estilo.espacio(this, 10))
        cabeza.addView(Estilo.tituloTexto(this, "%02d:%02d".format(hora, minuto), 48f, Estilo.LINO, extra = true))
        cabeza.addView(Estilo.etiqueta(this, Alarma(0, hora, minuto, dias, 0).textoDias(), 15f, Estilo.TEXTO_SUAVE, fuerte = true))
        if (v != null) {
            cabeza.addView(Estilo.espacio(this, 12))
            cabeza.addView(Estilo.fila(this).apply {
                addView(MainActivity.chipCierre(this@ComplotActivity, if (v.abierta) v.cierre() - ahora else 0))
            })
        }
        contenido.addView(cabeza)

        if (d == null) {
            contenido.addView(texto(if (fallo) "No se pudo cargar. Revisá la conexión y volvé a entrar." else "Cargando…"))
            return
        }
        if (v == null) {
            contenido.addView(texto("No hay complot abierto para esta alarma: está apagada o todavía no se abrió la votación."))
            return
        }
        if (fallo) contenido.addView(Estilo.conIcono(texto("Sin conexión: lo que ves puede estar viejo."), R.drawable.ic_warning, 20))

        val sePuede = v.sePuede(ahora)
        val mia = d.propuestas.firstOrNull { it.autor.id == yo }

        // Acción principal arriba de la lista: proponer (si todavía no propuso).
        if (sePuede && mia == null) {
            contenido.addView(Estilo.boton(this, "Proponer un sonido", icono = R.drawable.ic_campaign) { proponer() })
            contenido.addView(Estilo.espacio(this, 8))
        } else if (mia != null) {
            contenido.addView(Estilo.conIcono(texto("Ya mandaste \"${mia.nombre}\". Es definitiva: no se cambia ni se borra."), R.drawable.ic_lock, 20))
        }
        if (!sePuede) {
            contenido.addView(Estilo.conIcono(texto("El complot cerró. Ya no se puede proponer ni votar."), R.drawable.ic_lock, 20))
        }

        val titulo = when (d.propuestas.size) { 0 -> "Propuestas"; 1 -> "1 propuesta"; else -> "${d.propuestas.size} propuestas" }
        contenido.addView(Estilo.tituloTexto(this, titulo, 20f, Estilo.MOSTAZA).apply {
            setPadding(0, Estilo.dp(this@ComplotActivity, 14), 0, Estilo.dp(this@ComplotActivity, 10))
        })
        if (d.propuestas.isEmpty()) {
            contenido.addView(texto(if (sePuede) "Nadie propuso nada todavía. Arrancá vos." else "Nadie propuso nada: va a sonar su sonido de reserva."))
            return
        }
        // Va ganando: más votos; empate, la propuesta primero (como el cierre del servicio).
        val lider = if (!v.abierta) d.ganadora else d.propuestas.withIndex()
            .sortedWith(compareBy({ -it.value.votos }, { it.index })).first().value.id
        for (p in d.propuestas) contenido.addView(tarjetaPropuesta(p, v, sePuede, p.id == d.miVoto, p.id == lider, p.autor.id == yo))
        if (sePuede) contenido.addView(Estilo.etiqueta(this, "Un voto por persona. Lo podés cambiar o retirar hasta que cierre. Se vale votarte.", 14f, Estilo.TEXTO_SUAVE).apply {
            gravity = Gravity.CENTER
            setPadding(0, Estilo.dp(this@ComplotActivity, 6), 0, 0)
        })
    }

    private fun texto(t: String) = Estilo.etiqueta(this, t, 16f, Estilo.TEXTO_SUAVE).apply {
        setPadding(0, Estilo.dp(this@ComplotActivity, 12), 0, Estilo.dp(this@ComplotActivity, 4))
    }

    private fun botonTocar(clave: String, accion: () -> Unit): View {
        val suena = Parlante.sonando == clave
        return Estilo.icono(this, if (suena) R.drawable.ic_stop else R.drawable.ic_play, Estilo.TINTA, 30).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val tam = Estilo.dp(this@ComplotActivity, 56)
            background = Estilo.conRelieve(this@ComplotActivity, Estilo.MOSTAZA, Estilo.MOSTAZA_SOMBRA, Estilo.dpf(this@ComplotActivity, 999f), Estilo.dp(this@ComplotActivity, 4))
            val p = Estilo.dp(this@ComplotActivity, 12)
            setPadding(p, p, p, p + Estilo.dp(this@ComplotActivity, 4))
            layoutParams = LinearLayout.LayoutParams(tam, tam + Estilo.dp(this@ComplotActivity, 4))
            contentDescription = if (suena) "Parar" else "Escuchar"
            setOnClickListener { if (suena) Parlante.parar() else accion() }
        }
    }

    private fun tocarPropuesta(p: Nube.Propuesta) {
        if (p.banco != null) { Parlante.tocar(this, p.id, asset = "banco/${p.banco}.wav"); return }
        val ruta = p.audio ?: return
        Toast.makeText(this, "Cargando el audio…", Toast.LENGTH_SHORT).show()
        Nube.enSegundoPlano {
            val f = try { Nube.bajarAudio(this, ruta) } catch (e: Exception) { null }
            runOnUiThread {
                if (f == null) Toast.makeText(this, "No se pudo bajar el audio. ¿Hay internet?", Toast.LENGTH_SHORT).show()
                else Parlante.tocar(this, p.id, archivo = f)
            }
        }
    }

    private fun chipChico(txt: String, fondo: Int, color: Int, icono: Int) = Estilo.chip(this, txt, fondo, color, icono = icono).apply {
        textSize = 13f
        setPadding(Estilo.dp(this@ComplotActivity, 10), Estilo.dp(this@ComplotActivity, 4), Estilo.dp(this@ComplotActivity, 10), Estilo.dp(this@ComplotActivity, 4))
    }

    /**
     * Tarjeta de una propuesta. A la izquierda, el botón de escuchar con los votos debajo;
     * a la derecha, nombre, quién, origen y abajo "Va ganando" / "Tu voto" o el botón Votar.
     */
    private fun tarjetaPropuesta(p: Nube.Propuesta, v: Nube.Votacion, sePuede: Boolean, miVoto: Boolean, lider: Boolean, mia: Boolean): View {
        val t = Estilo.tarjetaOscura(this)
        val gana = lider && (p.votos > 0 || !v.abierta)
        if (gana) {
            t.background = Estilo.conRelieve(this, Estilo.FONDO_ALTO, Estilo.MOSTAZA_SOMBRA, Estilo.dpf(this, 28f), Estilo.dp(this, 4), Estilo.dp(this, 2), Estilo.MOSTAZA)
        }
        val fila = Estilo.fila(this).apply { gravity = Gravity.TOP }
        val izq = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(Estilo.dp(this@ComplotActivity, 86), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        izq.addView(botonTocar(p.id) { tocarPropuesta(p) })
        izq.addView(Estilo.espacio(this, 8))
        izq.addView(Estilo.conIcono(Estilo.etiqueta(this, if (p.votos == 1) "1 voto" else "${p.votos} votos", 14f, Estilo.LINO, fuerte = true), R.drawable.ic_thumb_up, 16).apply {
            compoundDrawablePadding = Estilo.dp(this@ComplotActivity, 5)
            gravity = Gravity.CENTER
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        fila.addView(izq)

        val der = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Estilo.dp(this@ComplotActivity, 8), 0, 0, 0)
            layoutParams = Estilo.ancho()
        }
        der.addView(Estilo.etiqueta(this, p.nombre, 18f, Estilo.LINO, fuerte = true))
        der.addView(Estilo.etiqueta(this, if (mia) "Tuya" else "de ${p.autor.nombre}", 15f, Estilo.MOSTAZA, fuerte = true))
        val origen = when (p.tipo) { "grabado" -> "Grabado"; "subido" -> "Subido"; else -> "Del banco" }
        der.addView(Estilo.etiqueta(this, "$origen · ${(p.duracionMs + 500) / 1000} s", 14f, Estilo.TEXTO_SUAVE))

        // "Va ganando" arriba; "Tu voto" con su "Retirar" en su propia línea, para que entren bien.
        if (gana) {
            der.addView(Estilo.espacio(this, 10))
            der.addView(Estilo.fila(this).apply { addView(chipChico(if (v.abierta) "Va ganando" else "Ganó", Estilo.MOSTAZA, Estilo.TINTA, R.drawable.ic_star)) })
        }
        if (miVoto) {
            der.addView(Estilo.espacio(this, if (gana) 6 else 10))
            val voto = Estilo.fila(this).apply { gravity = Gravity.CENTER_VERTICAL }
            voto.addView(chipChico("Tu voto", Estilo.VERDE_OK_FONDO, Estilo.VERDE_OK, R.drawable.ic_check))
            if (sePuede) {
                // Botón chico para arrepentirse: solo mientras el complot sigue abierto.
                voto.addView(Estilo.etiqueta(this, "Retirar", 14f, Estilo.TEXTO_SUAVE, fuerte = true).apply {
                    paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
                    val q = Estilo.dp(this@ComplotActivity, 10)
                    setPadding(q, 0, q, 0)
                    minHeight = Estilo.dp(this@ComplotActivity, 40)
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    contentDescription = "Retirar tu voto"
                    setOnClickListener { retirar(v, p) }
                })
            }
            der.addView(voto)
        }
        if (!miVoto && sePuede) {
            der.addView(Estilo.espacio(this, 10))
            der.addView(Estilo.boton(this, "Votar", Estilo.TipoBoton.SECUNDARIO, 14f, R.drawable.ic_thumb_up) { votar(v, p) }.apply {
                minHeight = Estilo.dp(this@ComplotActivity, 46)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            })
        }
        fila.addView(der)
        t.addView(fila)
        return t
    }

    // ---------- Votar ----------

    private fun votar(v: Nube.Votacion, p: Nube.Propuesta) {
        Nube.enSegundoPlano {
            val e = Nube.votar(this, v.id, p.id)
            runOnUiThread {
                Toast.makeText(this, e ?: "Votaste \"${p.nombre}\"", Toast.LENGTH_SHORT).show()
                cargar()
            }
        }
    }

    private fun retirar(v: Nube.Votacion, p: Nube.Propuesta) {
        Nube.enSegundoPlano {
            val e = Nube.retirarVoto(this, v.id)
            runOnUiThread {
                Toast.makeText(this, e ?: "Retiraste tu voto a \"${p.nombre}\"", Toast.LENGTH_SHORT).show()
                cargar()
            }
        }
    }

    // ---------- Proponer ----------

    private fun votacionAbierta(): Nube.Votacion? {
        val v = detalle?.votacion
        if (v == null || !v.sePuede()) { Toast.makeText(this, "El complot ya cerró.", Toast.LENGTH_SHORT).show(); return null }
        return v
    }

    private fun proponer() {
        votacionAbierta() ?: return
        Hoja.abrir(this, "Proponer un sonido") { caja, d ->
            caja.addView(Estilo.etiqueta(this, "Uno solo por alarma. Una vez mandado no se puede cambiar ni borrar.", 16f, Estilo.TEXTO_SUAVE))
            caja.addView(Estilo.espacio(this, 18))
            caja.addView(Estilo.boton(this, "Grabar", icono = R.drawable.ic_mic) { d.dismiss(); grabar() })
            caja.addView(Estilo.espacio(this, 12))
            caja.addView(Estilo.boton(this, "Subir uno mío", Estilo.TipoBoton.SECUNDARIO, 17f, R.drawable.ic_upload) { d.dismiss(); elegirArchivo() })
            caja.addView(Estilo.espacio(this, 12))
            caja.addView(Estilo.boton(this, "Elegir del banco", Estilo.TipoBoton.SECUNDARIO, 17f, R.drawable.ic_library_music) { d.dismiss(); elegirDelBanco() })
            caja.addView(Estilo.espacio(this, 12))
            caja.addView(Estilo.boton(this, "Cancelar", Estilo.TipoBoton.SUAVE, 16f) { d.dismiss() })
        }
    }

    private fun grabar() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), PEDIR_MICROFONO)
            return
        }
        val g = Grabadora(this)
        Hoja.abrir(this, "Grabar") { caja, d ->
            caja.addView(Estilo.etiqueta(this, "Hasta 30 segundos. Que se escuche fuerte.", 16f, Estilo.TEXTO_SUAVE))
            caja.addView(Estilo.espacio(this, 14))
            val cuenta = Estilo.tituloTexto(this, "0:00 / 0:30", 40f, Estilo.LINO, extra = true).apply { gravity = Gravity.CENTER }
            caja.addView(cuenta.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) })
            caja.addView(Estilo.espacio(this, 14))
            val tic = object : Runnable {
                override fun run() {
                    if (!g.grabando) return
                    val s = ((System.currentTimeMillis() - g.empezo) / 1000).coerceAtMost(30)
                    cuenta.text = "0:%02d / 0:30".format(s)
                    reloj.postDelayed(this, 250)
                }
            }
            lateinit var boton: TextView
            fun terminar() {
                reloj.removeCallbacks(tic)
                if (!g.parar()) { Toast.makeText(this, "No se grabó nada. Probá de nuevo.", Toast.LENGTH_SHORT).show(); return }
                d.dismiss()
                revisar(Uri.fromFile(g.archivo), "grabado", "Grabación de @${Nube.perfilGuardado(this)?.usuario ?: "vos"}")
            }
            boton = Estilo.boton(this, "Empezar a grabar", icono = R.drawable.ic_mic) {
                if (!g.grabando) {
                    try {
                        Parlante.parar()
                        g.empezar { runOnUiThread { terminar() } }
                        boton.text = "PARAR"
                        reloj.post(tic)
                    } catch (e: Exception) {
                        Log.w("Alarma2", "No se pudo grabar", e)
                        Toast.makeText(this, "No se pudo usar el micrófono.", Toast.LENGTH_SHORT).show()
                    }
                } else terminar()
            }
            caja.addView(boton)
            caja.addView(Estilo.espacio(this, 12))
            caja.addView(Estilo.boton(this, "Cancelar", Estilo.TipoBoton.SUAVE, 16f) { d.dismiss() })
            d.setOnDismissListener { reloj.removeCallbacks(tic); if (g.grabando) g.parar() }
        }
    }

    override fun onRequestPermissionsResult(codigo: Int, permisos: Array<out String>, resultados: IntArray) {
        super.onRequestPermissionsResult(codigo, permisos, resultados)
        if (codigo == PEDIR_MICROFONO) {
            if (resultados.firstOrNull() == PackageManager.PERMISSION_GRANTED) grabar()
            else Toast.makeText(this, "Sin permiso de micrófono no se puede grabar. Podés subir un audio o elegir del banco.", Toast.LENGTH_LONG).show()
        }
    }

    private fun elegirArchivo() {
        try {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), ELEGIR_ARCHIVO)
        } catch (e: Exception) {
            Toast.makeText(this, "No hay dónde elegir archivos en este celular.", Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Activity clásica")
    override fun onActivityResult(codigo: Int, resultado: Int, datos: Intent?) {
        super.onActivityResult(codigo, resultado, datos)
        if (codigo != ELEGIR_ARCHIVO || resultado != RESULT_OK) return
        val uri = datos?.data ?: return
        var nombre = "Audio sorpresa"
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) nombre = it.getString(0).substringBeforeLast('.').take(40).ifBlank { nombre }
            }
        } catch (_: Exception) {}
        revisar(uri, "subido", nombre)
    }

    /** Pasa el audio por el control (mudo, más de 30 s) y, si sirve, muestra cómo quedó antes de mandarlo. */
    private fun revisar(uri: Uri, tipo: String, nombre: String) {
        val v = votacionAbierta() ?: return
        Toast.makeText(this, "Revisando el audio…", Toast.LENGTH_SHORT).show()
        Nube.enSegundoPlano {
            val destino = File(cacheDir, "propuesta.wav")
            val r = try { Result.success(Audio.preparar(this, uri, destino)) } catch (e: Exception) { Result.failure(e) }
            runOnUiThread {
                val listo = r.getOrNull()
                if (listo == null) {
                    val motivo = (r.exceptionOrNull() as? Audio.Rechazo)?.motivo ?: "No pudimos leer ese audio."
                    Log.i("Alarma2", "Audio rechazado ($tipo): $motivo")
                    Hoja.abrir(this, "Ese audio no va") { caja, d ->
                        caja.addView(Estilo.conIcono(Estilo.etiqueta(this, motivo, 17f, Estilo.LINO, fuerte = true), R.drawable.ic_warning, 22))
                        caja.addView(Estilo.espacio(this, 18))
                        caja.addView(Estilo.boton(this, "Probar otro") { d.dismiss(); proponer() })
                        caja.addView(Estilo.espacio(this, 10))
                        caja.addView(Estilo.boton(this, "Cerrar", Estilo.TipoBoton.SUAVE, 16f) { d.dismiss() })
                    }
                } else confirmarAudio(v, tipo, nombre, listo)
            }
        }
    }

    private fun campo(pista: String, valor: String) = EditText(this).apply {
        hint = pista
        setText(valor)
        textSize = 18f
        typeface = Estilo.textoFuerte(this@ComplotActivity)
        setTextColor(Estilo.LINO)
        setHintTextColor(Estilo.TEXTO_SUAVE)
        isSingleLine = true
        filters = arrayOf(android.text.InputFilter.LengthFilter(40))
        background = Estilo.redondo(Estilo.FONDO, Estilo.dpf(this@ComplotActivity, 18f), Estilo.dp(this@ComplotActivity, 2), Estilo.BORDE_FONDO)
        val p = Estilo.dp(this@ComplotActivity, 14)
        setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun confirmarAudio(v: Nube.Votacion, tipo: String, nombre: String, listo: Audio.Listo) {
        Hoja.abrir(this, "¿Mandás este?") { caja, d ->
            val fila = Estilo.fila(this)
            lateinit var actualizar: () -> Unit
            val tocar = LinearLayout(this)
            actualizar = {
                tocar.removeAllViews()
                tocar.addView(botonTocar("previa") { Parlante.tocar(this, "previa", archivo = listo.archivo) })
            }
            actualizar()
            val antes = Parlante.alCambiar
            Parlante.alCambiar = { runOnUiThread { actualizar() } }
            fila.addView(tocar)
            fila.addView(Estilo.etiqueta(this, "Dura ${(listo.duracionMs + 500) / 1000} s. Escuchalo antes de mandarlo.", 16f, Estilo.TEXTO_SUAVE).apply {
                setPadding(Estilo.dp(this@ComplotActivity, 14), 0, 0, 0)
                layoutParams = Estilo.ancho()
            })
            caja.addView(fila)
            caja.addView(Estilo.espacio(this, 16))
            caja.addView(Estilo.etiqueta(this, "Ponele nombre (lo ve tu amigo cuando suena)", 15f, Estilo.TEXTO_SUAVE, fuerte = true))
            caja.addView(Estilo.espacio(this, 8))
            val n = campo("Nombre del sonido", nombre)
            caja.addView(n)
            caja.addView(Estilo.espacio(this, 14))
            caja.addView(Estilo.conIcono(Estilo.etiqueta(this, "Una vez mandado no se puede cambiar ni borrar.", 15f, Estilo.LINO, fuerte = true), R.drawable.ic_lock, 20))
            caja.addView(Estilo.espacio(this, 18))
            caja.addView(Estilo.boton(this, "Sí, mandarlo") {
                val nom = n.text.toString().trim().ifEmpty { nombre }
                d.dismiss()
                mandar(v, tipo, nom, listo.duracionMs, wav = listo.archivo)
            })
            caja.addView(Estilo.espacio(this, 10))
            caja.addView(Estilo.boton(this, "Mejor no", Estilo.TipoBoton.SUAVE, 16f) { d.dismiss() })
            d.setOnDismissListener { Parlante.parar(); Parlante.alCambiar = antes }
        }
    }

    private fun elegirDelBanco() {
        val v = votacionAbierta() ?: return
        val tomados = detalle?.propuestas?.filter { it.banco != null }?.associateBy { it.banco!! } ?: emptyMap()
        var hoja: Dialog? = null
        hoja = Hoja.abrir(this, "Banco de sonidos") { caja, d ->
            val lista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            fun dibujar() {
                lista.removeAllViews()
                for (s in Banco.sonidos) {
                    val f = Estilo.fila(this).apply {
                        background = Estilo.redondo(Estilo.FONDO, Estilo.dpf(this@ComplotActivity, 20f), Estilo.dp(this@ComplotActivity, 2), Estilo.BORDE_FONDO)
                        val q = Estilo.dp(this@ComplotActivity, 10)
                        setPadding(q, q, q, q)
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, Estilo.dp(this@ComplotActivity, 10)) }
                    }
                    f.addView(botonTocar("banco:${s.id}") { Parlante.tocar(this, "banco:${s.id}", asset = "banco/${s.id}.wav") })
                    val textos = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(Estilo.dp(this@ComplotActivity, 12), 0, Estilo.dp(this@ComplotActivity, 6), 0)
                        layoutParams = Estilo.ancho()
                    }
                    textos.addView(Estilo.etiqueta(this, s.nombre, 16f, Estilo.LINO, fuerte = true))
                    val ya = tomados[s.id]
                    textos.addView(Estilo.etiqueta(this, if (ya != null) "Ya lo propuso @${ya.autor.usuario}" else "${(s.duracionMs + 500) / 1000} s", 14f, if (ya != null) Estilo.MOSTAZA else Estilo.TEXTO_SUAVE))
                    f.addView(textos)
                    val accion = if (ya != null) {
                        Estilo.boton(this, "Votarlo", Estilo.TipoBoton.SECUNDARIO, 13f) { d.dismiss(); votar(v, ya) }
                    } else {
                        Estilo.boton(this, "Elegir", Estilo.TipoBoton.PRINCIPAL, 13f) {
                            Hoja.confirmar(this, "¿Proponer \"${s.nombre}\"?", "Una vez mandado no se puede cambiar ni borrar.", "Sí, mandarlo") {
                                d.dismiss()
                                mandar(v, "banco", s.nombre, s.duracionMs, banco = s.id)
                            }
                        }
                    }
                    f.addView(accion.apply {
                        minHeight = Estilo.dp(this@ComplotActivity, 44)
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    })
                    lista.addView(f)
                }
            }
            dibujar()
            caja.addView(lista)
            caja.addView(Estilo.boton(this, "Cerrar", Estilo.TipoBoton.SUAVE, 16f) { d.dismiss() })
            val antes = Parlante.alCambiar
            Parlante.alCambiar = { runOnUiThread { dibujar() } }
            d.setOnDismissListener { Parlante.parar(); Parlante.alCambiar = antes }
        }
    }

    private fun mandar(v: Nube.Votacion, tipo: String, nombre: String, duracionMs: Int, banco: String? = null, wav: File? = null) {
        if (mandando) return
        mandando = true
        Toast.makeText(this, "Mandando…", Toast.LENGTH_SHORT).show()
        Nube.enSegundoPlano {
            val e = Nube.proponer(this, v.id, tipo, nombre, duracionMs, banco, wav)
            runOnUiThread {
                mandando = false
                Toast.makeText(this, e ?: "Listo: \"$nombre\" está en el complot", Toast.LENGTH_LONG).show()
                cargar()
            }
        }
    }
}
