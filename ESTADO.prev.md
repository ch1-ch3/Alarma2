# ESTADO — Alarma2 (nombre provisorio) · Proyecto claude.ai: Alarma2 (a confirmar) · v7 · 2026-12-05

Último retorno procesado: R3

## 1. Perfil

App de alarma gratis, pensada para impactar la primera vez y para probarse rápido. Por ahora Android. El usuario no programa: Claude construye en su compu (Windows) y él prueba con su celular (Redmi Note 10, PixelOS 17, Android 17) y amigos. Sin fecha límite (S3). Rigor informal, salvo que la alarma suene siempre. Repo `ch1-ch3/Alarma2`. Reglas del juego: `ENTREVISTA.md`. Servicio: Supabase Free + FCM (`entregables/F2_servicio.md`). Estilo: `diseno/ESTILO.md`.

## 2. Objetivo y criterio de éxito

Primera versión instalada en el celular del usuario y en los de tres amigos, con la historia de ejemplo de `ENTREVISTA.md` (punto 8) cumplida en una prueba real:
- La alarma suena a horario 5 mañanas seguidas en el celular del usuario.
- Una alarma se juega de punta a punta con los tres amigos.
- El usuario no se entera antes ni del sonido ni de quién fue.

Destino después de eso: bajarla desde las tiendas (D12). La segunda vuelta (comunidad, reacciones, compartir, denunciar, publicación) se planifica después de F6.

## 3. Fase actual

- **F#**: F4
- **Tarea**: hacer que suene el sonido ganador: bajarlo al celular del dueño antes de la hora y que suene en lugar del sonido propio, con posponer y reserva. Antes, dos arreglos chicos: renombrar las cuentas de prueba y poder retirar el voto.
- **Incluye**: `ENTREVISTA.md` punto 3 pasos 16–17 y estos casos del punto 7: nadie propuso, sin internet para bajar el ganador, audio ganador roto, ganador inaudible al sonar, pospone más veces que sonidos hay, no la apaga nadie (10 min y se pospone sola), alarma puesta con menos de 15 min. Bajar el ganador y los que siguen en el orden apenas cierra la votación, con la app cerrada (I4). Guardarlos en el celular para que suenen sin internet. Loop con 1 s de silencio, al volumen del dueño. El dueño sigue sin poder ver ni escuchar el sonido antes de que suene. Arreglos previos: renombrar a mano, una sola vez, @chiche → @xiaomi y @chichito → @samsung (D16); retirar el voto mientras la votación está abierta (D17).
- **No incluye**: que la gente cambie su @ID (D16); revelación, avisos, limpieza de audios viejos (F5); reacciones y compartir (segunda vuelta); nombre e ícono definitivos; iPhone o web.
- **Entradas**: `app-android/`, `servicio/esquema.sql`, `entregables/F3_pruebas.md`, `entregables/F2_servicio.md`, `diseno/ESTILO.md`, `ENTREVISTA.md` puntos 3, 6 y 7.
- **Supuestos**: S4, S10.
- **Criterio de salida**:
  - Avanzar: las cuentas se llaman @xiaomi y @samsung en las dos apps y sus alarmas, amistad y propuestas siguen; se puede retirar el voto y el contador baja, comprobado en el servicio; entre @xiaomi y @samsung, con la app del dueño cerrada y la pantalla bloqueada, a la hora suena el ganador correcto (comprobado con el registro del celular y el servicio); al posponer suena el segundo y después vuelve a dar la vuelta; con el celular en modo avión desde antes del cierre suena la reserva; sin propuestas suena la reserva; F1 y F3 siguen andando.
  - Corregir: el ganador baja a veces y otras no, con arreglo dentro de Android o Supabase gratis.
  - Pivotar: con la app cerrada no hay forma de bajar el ganador antes de la hora en este celular. Decide el usuario (por ejemplo: bajar las propuestas a medida que llegan, aunque el dueño no las pueda ver).
- **Ejecuta**: Claude, chat de ejecución sobre la carpeta. El usuario entra con sus cuentas y prueba en los celulares.
- **Destino**: la app en el celular del usuario y en el segundo aparato; accede a la carpeta.
- **Audiencia**: el usuario, sin palabras técnicas.
- **Formato del entregable**: app actualizada en `app-android/`; `servicio/esquema.sql` si cambia; `entregables/F4_pruebas.md` (tabla de pruebas).
- **Indicaciones de ejecución**:
  - Nada pago ni con tarjeta (D2). Claude no escribe contraseñas.
  - La alarma suena siempre: si algo del ganador falla o no llegó, suena la reserva, nunca nada (D4, D7).
  - Dos caminos para bajar el ganador: el aviso del servicio al cerrar y, además, un despertador propio de la app un poco después del cierre que lo baja si no llegó (D14).
  - No romper F1 ni F3: repetir pantalla bloqueada, modo avión y votar (D4).
  - Verificar con el registro del celular y con el servicio, no solo con lo que cuenta el usuario (D9).
  - Pantallas con el estilo de `diseno/ESTILO.md` (D10). Todo lo nuevo, lindo y con la onda del complot, puesto donde uno lo buscaría, con poco texto y que se entienda sin explicación (D18).
  - Retirar voto: en la tarjeta que votaste, junto a "Tu voto", un botón chico "Retirar" (solo con la votación abierta). Al retirarlo, la tarjeta vuelve a mostrar "Votar". Vale sobre `ENTREVISTA.md` punto 12 (D17).
  - Subir a GitHub al terminar (D6).
- **Detenerse cuando**: algo pida tarjeta o pago; haga falta una cuenta o dato que solo el usuario puede dar; o cambiar algo de `ENTREVISTA.md`.

## 4. Plan

| F | Objetivo | Entregable | Criterio de salida | Estado |
|---|---|---|---|---|
| F1 | Que la alarma suene siempre | Alarma simple | 5 pruebas y una mañana real | Hecha; falta la mañana real (S6) |
| F2 | Servicio, cuentas y amigos | Entrar, ID, amigos | Dos aparatos se ven | Hecha (R2) |
| F3 | El complot | Proponer, votar, cierre | Punto 3 | Hecha (R3) |
| F4 | Que suene el ganador | Baja del ganador, posponer, reserva | Ver Fase actual. Resolver I4 | Actual |
| F5 | Revelar y avisar | Revelación (pasos 18–22), avisos (7, 8, 25 sin reacción), casos de apagar desde el aviso, celular apagado, cambiar hora o borrar alarma; limpieza de audios viejos | Historia de ejemplo entera entre dos aparatos | Pendiente |
| F6 | Prueba real | App en 4 celulares una semana y lista de arreglos | Criterio de éxito. Resolver I5, I6 e I8 | Pendiente |

## 5. Supuestos

| S# | Supuesto | Estado | Evidencia |
|---|---|---|---|
| S3 | Sin fecha límite | Abierto | — |
| S4 | Audio de 30 s, posponer 5 min, se vale votarse, sin tope de amigos | Abierto (posponer, 30 s y votarse validados) | R1, R3 |
| S6 | La alarma suena en una mañana real | Abierto: no se usó todavía para despertarse. Se comprueba solo en F6 (5 mañanas seguidas); no volver a preguntarle al usuario | 12-05 |
| S10 | Los audios (hasta ~1 MB c/u) entran en el depósito gratis de Supabase para la prueba real | Abierto: el ganador de F3 pesó 219 KB | R3 |

## 6. Incertidumbres abiertas

| I# | Qué no se sabe | Impacto | Cómo se verifica |
|---|---|---|---|
| I4 | Si baja el ganador 15 min antes con la app cerrada | Alto | F4 |
| I5 | Si es gracioso de verdad | Alto | F6 |
| I6 | Si suena en Xiaomi con MIUI/HyperOS original | Alto | Barato: pasarle la app a un amigo ya. Si no, F6 |
| I7 | Android 17 podría silenciar sonido de apps en segundo plano | Medio | Revisar antes de publicar |
| I8 | Qué pide Google Play para publicar (prueba cerrada con testers, permisos de alarma, privacidad, borrar cuenta) | Alto | Investigar antes de F6 (barato: leer reglas actuales) |

## 7. Decisiones

| D# | Decisión | Motivo | Fecha |
|---|---|---|---|
| D1 | Solo Android al principio; iPhone anotado (Temas abiertos) | iPhone cuesta más y traba alarmas | 11-10 |
| D2 | Gratis total; lo único pago, los 25 US$ de Google Play | Decisión del usuario | 11-10 |
| D3 | Entrar con Google | Rápido, gratis | 11-10 |
| D4 | Herramientas propias de Android para sonar | Lo más confiable | 11-11 |
| D5 | Alarma primero, social después | Mayor riesgo, más barato de probar | 11-11 |
| D6 | Guardar en GitHub `ch1-ch3/Alarma2` | Pedido del usuario | 11-11 |
| D7 | Sonido de reserva grave, sintetizado | Desvío R1 | 11-24 |
| D8 | Amigos solo por ID; link de invitación después | Achica F2 | 11-24 |
| D9 | Pruebas comprobadas con el registro del celular | En F1 hubo respuestas antes de terminar | 11-24 |
| D10 | Interfaz vistosa; estilo aprobado en `diseno/ESTILO.md` | Pedido del usuario; aprobado en R2 | 11-24, 12-05 |
| D11 | Stitch es base provisoria, no a copiar | Al usuario no lo convence del todo | 11-24 |
| D12 | Distribuir por tiendas, no pasando el archivo | Pedido del usuario | 12-05 |
| D13 | La vieja F4 (sonar y revelar) se parte en F4 (sonar) y F5 (revelar y avisar); la prueba real pasa a F6 | Cada fase tiene que entrar en una sesión; juntas eran ~10 pasos | 12-05 |
| D14 | Bajar el ganador por dos caminos (aviso del servicio + despertador propio de la app) | Propuesta de Claude: I4 es el riesgo más alto y en Xiaomi los avisos a veces no llegan con la app cerrada. El usuario puede rechazarla | 12-05 |
| D16 | Renombrar una sola vez las cuentas de prueba: @chiche → @xiaomi, @chichito → @samsung, a mano en el servicio. La gente no puede cambiar su @ID | Pedido del usuario: saber qué celular es cuál en las pruebas | 12-05 |
| D17 | Se puede retirar el voto mientras la votación está abierta (cambia `ENTREVISTA.md` punto 12) | Pedido del usuario | 12-05 |
| D18 | Regla de diseño para todo lo que se agregue: lindo, con la onda del complot, en el lugar donde uno lo buscaría, poco texto, que se entienda al toque | Pedido del usuario | 12-05 |
| D15 | Pedidos de pantalla de R3 aceptados (sin @ID repetido, tarjeta con más aire, ícono en carteles, Complots solo con complot en juego); tercera cuenta @chichito en vez de @agu | Desvíos R3, pedidos del usuario; no afectan el plan | 12-05 |

## 8. Próxima acción

`/generar-prompt` en este chat para la F4. Opcional y barato: que un amigo con Xiaomi original pruebe la app (I6).

## 9. Temas abiertos

- **iPhone** (revisar en F6 junto con I8): exige reescribir la app, una Mac o servicio para armarla y 99 US$ por año, que choca con D2. Idea de Claude, más barata: amigos con iPhone como cómplices desde una página web (proponer y votar no necesita sonar).
- **Cómo hacer F6** (decide el usuario antes de F6): prueba cerrada de Google Play (pagar los 25 US$ ahí) o archivo a los amigos y Play después. Depende de I8.
- Al pasar a Play: registrar la huella de la firma de Play (R2). Supabase gratis se pausa tras una semana sin uso: la alarma suena igual, lo social se cae.
- Interfaz definitiva, nombre (candidato "Complot") e ícono: antes de F6.
- Puntos y rachas fuera de v1 salvo pedido. Link de invitación (D8). Pantalla de usuario sin amigos.
- Edad mínima, denuncias, banco de 30–50 sonidos: segunda vuelta.
- Espiar con una segunda cuenta: no se frena en v1.
- Sin volver a probar de F1: alarma en los 20 s después de prender; reinicio con PIN.

## 10. Historial

- 11-10 a 11-24: entrevista, plan v1–v4; R1, F1 cumple (5 pruebas sonaron).
- 12-05: R2, F2 cumple (Supabase gratis sin tarjeta, cuentas, amigos, modo avión). v5: tiendas en vez de archivo (D12), nota de iPhone.
- 12-05: R3, F3 cumple. Proponer (grabar, subir, banco), votar, rechazar mudos y largos, el dueño no ve nada; cierre solo a la hora exacta en el plan gratis (S9 validado). El usuario confirmó que sonó la de @chichito. Hallazgo: quedan audios sin dueño en el depósito → F5. v6: F4 partida en dos (D13), dos caminos para bajar el ganador (D14). v7: renombrar cuentas de prueba (D16), retirar voto (D17), regla de diseño (D18).

## 11. Fuentes

- `ENTREVISTA.md`: la app, reglas, casos, historia de ejemplo.
- `app-android/`: código de la app (F1–F3). `servicio/esquema.sql`: datos, reglas y cierre automático en Supabase.
- `entregables/`: pruebas de F1, F2 y F3; servicios comparados (`F2_servicio.md`); banco de sonidos (`F3_banco.md`).
- `diseno/`: `ESTILO.md` (estilo aprobado), referencia de Stitch, opciones de ícono.
- `RETORNOS.md`: R1–R3. `progreso/`: avance de F1–F3.
