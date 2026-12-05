# ESTADO — Alarma2 (nombre provisorio) · Proyecto claude.ai: Alarma2 (a confirmar) · v5 · 2026-12-05

Último retorno procesado: R2

## 1. Perfil

App de alarma gratis, pensada para impactar la primera vez y para probarse rápido. Por ahora Android. El usuario no programa: Claude construye en su compu (Windows) y él prueba con su celular (Redmi Note 10, PixelOS 17, Android 17) y amigos. Sin fecha límite (S3). Rigor informal, salvo que la alarma suene siempre. Repo `ch1-ch3/Alarma2`. Reglas del juego: `ENTREVISTA.md`. Servicio: Supabase Free + FCM (`entregables/F2_servicio.md`). Estilo: `diseno/ESTILO.md`.

## 2. Objetivo y criterio de éxito

Primera versión instalada en el celular del usuario y en los de tres amigos, con la historia de ejemplo de `ENTREVISTA.md` (punto 8) cumplida en una prueba real:
- La alarma suena a horario 5 mañanas seguidas en el celular del usuario.
- Una alarma se juega de punta a punta con los tres amigos.
- El usuario no se entera antes ni del sonido ni de quién fue.

Destino después de eso: bajarla desde las tiendas (D12). La segunda vuelta (comunidad, reacciones, compartir, denunciar, publicación) se planifica después de F5.

## 3. Fase actual

- **F#**: F3
- **Tarea**: construir el complot: proponer sonidos, votar y cerrar la votación 15 min antes.
- **Incluye**: `ENTREVISTA.md` punto 3 pasos 10–15 y 26, y las reglas del punto 6 que tocan propuestas y votos. Proponer un sonido por alarma (grabar, subir uno propio o elegir de un banco de ~10), sin poder cambiarlo ni borrarlo; rechazar audios mudos o de más de 30 s; ver propuestas, escucharlas, quién propuso y votos; un voto por persona, que se puede cambiar; cierre automático 15 min antes en el servicio, con ganador (más votos; empate, el primero; una sola propuesta sin votos, esa) y orden para posponer; alarmas que se repiten: votación nueva cada día. Reglas del servicio: el dueño no puede ver propuestas, votos ni audios de sus alarmas, ni por fuera de la app. Arreglos de R2: si la alarma se cambió sin internet, sube la hora nueva apenas haya conexión; sin conexión, decir "no se pudo cargar" en vez de "no tenés cómplices".
- **No incluye**: bajar el ganador al celular, que suene, posponer con el segundo, revelación, avisos (todo F4); link de invitación; puntos o rachas; nombre e ícono definitivos; versión para iPhone o web.
- **Entradas**: `app-android/`, `servicio/esquema.sql`, `diseno/ESTILO.md`, `entregables/F2_servicio.md`, `ENTREVISTA.md` puntos 3, 6 y 7.
- **Supuestos**: S4, S9.
- **Criterio de salida**:
  - Avanzar: con dos cuentas (@chiche y @agu, vueltas a agregar como amigos), una propone grabando y otra eligiendo del banco (o con una tercera cuenta); votan y cambian un voto; un audio mudo es rechazado; el dueño no ve nada ni pidiéndolo por fuera de la app; a la hora de cierre la votación se cierra sola y queda el ganador correcto, comprobado en el servicio; la alarma sigue sonando en modo avión.
  - Corregir: algo falla con arreglo dentro de Supabase.
  - Pivotar: el cierre a hora fija no funciona en el plan gratis. Decide el usuario.
- **Ejecuta**: Claude, chat de ejecución sobre la carpeta. El usuario entra con sus cuentas y prueba en los celulares.
- **Destino**: la app en el celular del usuario y en el segundo aparato; accede a la carpeta.
- **Audiencia**: el usuario, sin palabras técnicas.
- **Formato del entregable**: app actualizada en `app-android/`; `servicio/esquema.sql` actualizado; `entregables/F3_pruebas.md` (tabla de pruebas).
- **Indicaciones de ejecución**:
  - Nada pago ni con tarjeta (D2). Claude no escribe contraseñas.
  - No romper F1 ni F2: repetir pantalla bloqueada, modo avión y ver alarmas del amigo (D4).
  - Verificar con el registro del celular y con los datos del servicio, no solo con lo que cuenta el usuario (D9).
  - Pantallas con el estilo de `diseno/ESTILO.md` (D10).
  - Subir a GitHub al terminar (D6).
- **Detenerse cuando**: algo pida tarjeta o pago; haga falta una cuenta o dato que solo el usuario puede dar; o cambiar algo de `ENTREVISTA.md`.

## 4. Plan

| F | Objetivo | Entregable | Criterio de salida | Estado |
|---|---|---|---|---|
| F1 | Que la alarma suene siempre | Alarma simple | 5 pruebas y una mañana real | Hecha; falta la mañana real (S6) |
| F2 | Servicio, cuentas y amigos | Entrar, ID, amigos | Dos aparatos se ven | Hecha (R2) |
| F3 | El complot | Proponer, votar, cierre | Punto 3 | Actual |
| F4 | Sonar y revelar | Baja del ganador, posponer, reserva, revelación, avisos | Historia de ejemplo entre dos aparatos. Resolver I4 | Pendiente |
| F5 | Prueba real | App en 4 celulares una semana y lista de arreglos | Criterio de éxito. Resolver I5, I6 e I8 | Pendiente |

## 5. Supuestos

| S# | Supuesto | Estado | Evidencia |
|---|---|---|---|
| S3 | Sin fecha límite | Abierto | — |
| S4 | Audio de 30 s, posponer 5 min, se vale votarse, sin tope de amigos | Abierto (posponer validado) | R1 |
| S5 | A los amigos se les pasa la app como archivo | Reemplazado por D12: solo para pruebas internas | — |
| S6 | La alarma suena en una mañana real | Abierto: el usuario todavía no la usó para despertarse (las de prueba suenan a horario). Se comprueba en F5 a más tardar; si falla, se vuelve a F1 | 12-05 |
| S9 | El cierre a hora fija de Supabase alcanza en el plan gratis | Abierto | F3 |

## 6. Incertidumbres abiertas

| I# | Qué no se sabe | Impacto | Cómo se verifica |
|---|---|---|---|
| I4 | Si baja el ganador 15 min antes con la app cerrada | Alto | F4 |
| I5 | Si es gracioso de verdad | Alto | F5 |
| I6 | Si suena en Xiaomi con MIUI/HyperOS original | Alto | Barato: pasarle la app a un amigo ya. Si no, F5 |
| I7 | Android 17 podría silenciar sonido de apps en segundo plano | Medio | Revisar antes de publicar |
| I8 | Qué pide Google Play para publicar (prueba cerrada con testers, permisos de alarma, política de privacidad, borrar cuenta) | Alto | Investigar antes de F5 (barato: leer reglas actuales) |

## 7. Decisiones

| D# | Decisión | Motivo | Fecha |
|---|---|---|---|
| D1 | Solo Android al principio; iPhone queda anotado para después (ver Temas abiertos) | iPhone cuesta más y traba alarmas | 11-10, nota 12-05 |
| D2 | Gratis total; lo único pago, los 25 US$ de Google Play | Decisión del usuario | 11-10 |
| D3 | Entrar con Google | Rápido, gratis | 11-10 |
| D4 | Herramientas propias de Android para sonar | Lo más confiable | 11-11 |
| D5 | Alarma primero, social después | Mayor riesgo, más barato de probar | 11-11 |
| D6 | Guardar en GitHub `ch1-ch3/Alarma2` | Pedido del usuario | 11-11 |
| D7 | Sonido de reserva grave, sintetizado | Desvío R1 | 11-24 |
| D8 | Amigos solo por ID; link de invitación después | Achica F2 | 11-24 |
| D9 | Pruebas comprobadas con el registro del celular | En F1 hubo respuestas antes de terminar | 11-24 |
| D10 | Interfaz vistosa y divertida; colores de Stitch; estilo aprobado en `diseno/ESTILO.md` | Pedido del usuario; aprobado en R2 | 11-24, 12-05 |
| D11 | Stitch es base provisoria, no a copiar | Al usuario no lo convence del todo | 11-24 |
| D12 | La app se distribuye por tiendas, no pasando el archivo: la gente desconocida no instala un archivo suelto y quiere probarla rápido | Pedido del usuario | 12-05 |

## 8. Próxima acción

`/generar-prompt` en este chat para la F3. Opcional y barato: que un amigo con Xiaomi original pruebe la app (I6), y avisar si ya sonó una mañana real (S6).

## 9. Temas abiertos

- **iPhone** (pedido del usuario, revisar en F5 junto con I8): exige reescribir la app, una Mac o servicio para armarla, y 99 US$ por año de Apple, que choca con D2. Desde iOS 26 Apple deja a otras apps poner alarmas que suenan en silencio (a verificar). Idea de Claude, más barata: que los amigos con iPhone participen como cómplices desde una página web (proponer y votar no necesita sonar), y la alarma siga solo en Android.
- **Cómo hacer F5** (antes de F5, decide el usuario): con la prueba cerrada de Google Play (pagar los 25 US$ en ese momento; los amigos la bajan de la tienda) o con el archivo a los amigos y Play después. Depende de I8.
- Al pasar a Play: registrar en Google la huella de la firma de Play (R2). Supabase gratis se pausa tras una semana sin uso: la alarma suena igual, pero lo social se cae.
- Interfaz definitiva, nombre (candidato "Complot") e ícono: antes de F5.
- Puntos y rachas: fuera de v1 salvo pedido. Link de invitación (D8). Pantalla de usuario sin amigos.
- Edad mínima, denuncias, banco de 30–50 sonidos: segunda vuelta.
- Espiar con una segunda cuenta: no se frena en v1.
- Sin volver a probar en F1: alarma en los 20 s después de prender; reinicio con PIN.

## 10. Historial

- 11-10 a 11-24: entrevista, plan v1–v4; R1, F1 cumple (5 pruebas sonaron); estilo y referencia de Stitch sumados a F2.
- 2026-12-05: R2, F2 cumple. Supabase Free sin tarjeta (S2 y S7 validados), estilo aprobado, dos cuentas se agregan, se ven en ~30 s, eliminar corta el acceso, el amigo no puede tocar la alarma ajena, suena en modo avión. Avanzar a F3.
- 2026-12-05: v5, el usuario pide tiendas en vez de archivo (D12) y anotar iPhone.

## 11. Fuentes

- `ENTREVISTA.md`: la app, reglas, casos, historia de ejemplo.
- `app-android/`: código de la app (F1, F2). `servicio/esquema.sql`: datos y reglas en Supabase.
- `entregables/`: pruebas de F1 y F2; servicios comparados (`F2_servicio.md`).
- `diseno/`: `ESTILO.md` (estilo aprobado), referencia de Stitch, opciones de ícono.
- `RETORNOS.md`: R1, R2. `progreso/`: avance de F1 y F2.
