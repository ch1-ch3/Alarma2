# ESTADO — Alarma2 (nombre provisorio) · Proyecto claude.ai: Alarma2 (a confirmar) · v9 · 2026-12-06

Último retorno procesado: R4

## 1. Perfil

App de alarma gratis, pensada para impactar la primera vez y para probarse rápido. Por ahora Android. El usuario no programa: Claude construye en su compu (Windows) y él prueba con su celular (Redmi Note 10, PixelOS 17, Android 17) y amigos. Sin fecha límite (S3). Rigor informal, salvo que la alarma suene siempre. Repo `ch1-ch3/Alarma2`. Reglas del juego: `ENTREVISTA.md`. Servicio: Supabase Free (`entregables/F2_servicio.md`); FCM de Firebase (gratis, sin tarjeta) para los avisos, se arma en F6 (D21). Segundo aparato: Samsung (@samsung). Estilo: `diseno/ESTILO.md`.

## 2. Objetivo y criterio de éxito

Primera versión instalada en el celular del usuario y en los de tres amigos, con la historia de ejemplo de `ENTREVISTA.md` (punto 8) cumplida en una prueba real:
- La alarma suena a horario 5 mañanas seguidas en el celular del usuario.
- Una alarma se juega de punta a punta con los tres amigos.
- El usuario no se entera antes ni del sonido ni de quién fue.

Destino después de eso: bajarla desde las tiendas (D12). La segunda vuelta (comunidad, reacciones, compartir, denunciar, publicación) se planifica después de F6.

## 3. Fase actual

- **F#**: F5
- **Tarea**: mostrar la revelación al apagar la alarma y resolver los casos del dueño (apagar desde el aviso, celular apagado, cambiar la hora, borrar la alarma), más la limpieza de audios viejos. Sin avisos a los amigos (van en F6, D20).
- **Incluye**: `ENTREVISTA.md` punto 3 pasos 18–22 (revelación: quién propuso y nombre del sonido, cómplices, perdedores para escuchar, repetir el ganador; al posponer no se revela) y estos casos del punto 7: el dueño cambia la hora (propuestas y votos siguen, se corre el cierre), apaga o borra la alarma (se cancela el complot y se pierden las propuestas), celular apagado o sin batería ("te perdiste la alarma" al prenderlo, y la revelación), apaga desde el aviso o la pantalla bloqueada (la revelación espera y aparece al abrir la app). Borrar del depósito los audios de complots terminados o cancelados (hallazgo R3).
- **No incluye**: avisos a los amigos o al dueño (F6); reacciones, respuestas y compartir (pasos 23–24, segunda vuelta); denunciar; nombre e ícono definitivos; iPhone o web.
- **Entradas**: `app-android/` (0.4-F4), `servicio/esquema.sql`, `entregables/F4_pruebas.md`, `diseno/ESTILO.md`, `ENTREVISTA.md` puntos 3, 6 y 7.
- **Supuestos**: S4, S10.
- **Criterio de salida**:
  - Avanzar: entre @xiaomi y @samsung, al apagar aparece la revelación con quién propuso, nombre, cómplices y perdedores que se pueden escuchar, y repetir el ganador anda; al posponer no se revela nada; apagada desde el aviso o bloqueada, la revelación aparece al abrir la app; con el celular apagado durante la hora, al prenderlo dice "te perdiste la alarma" y muestra la revelación; al cambiar la hora el cierre se corre y propuestas y votos siguen; al borrar la alarma el complot queda cancelado y sus propuestas borradas; los audios de complots terminados o cancelados ya no están en el depósito. Todo comprobado con el registro del celular y el servicio. F1, F3 y F4 siguen andando.
  - Corregir: la revelación aparece a veces y otras no, o queda basura en el depósito, con arreglo dentro de Android o Supabase gratis.
  - Pivotar: Supabase gratis no deja borrar audios solo; decide el usuario (por ejemplo, que los borre la app al revelar).
- **Ejecuta**: Claude, chat de ejecución sobre la carpeta. El usuario entra con sus cuentas y prueba en los celulares.
- **Destino**: la app en el celular del usuario y en el Samsung; accede a la carpeta.
- **Audiencia**: el usuario, sin palabras técnicas.
- **Formato del entregable**: app actualizada en `app-android/` (0.5-F5) instalada en los dos aparatos; `servicio/esquema.sql` si cambia; `entregables/F5_pruebas.md` (tabla de pruebas).
- **Indicaciones de ejecución**:
  - Nada pago ni con tarjeta (D2). Claude no escribe contraseñas. Firebase todavía no: llega en F6 (D21).
  - La alarma suena siempre: nada de la revelación ni de cambiar o borrar alarmas puede dejar una alarma sin sonar (D4, D7).
  - El dueño sigue sin ver ni escuchar nada antes de que suene; la revelación solo después de apagar del todo.
  - No romper F1, F3 ni F4: repetir pantalla bloqueada, modo avión, votar y que suene el ganador (D4).
  - Verificar con el registro del celular y con el servicio, no solo con lo que cuenta el usuario (D9). Dejar en el registro cada posponer y cada apagar, para ver si se repite lo de las 23:03 de R4 (pospuesta que quedó apagada).
  - Provocar una vez un audio ganador roto o mudo al sonar y comprobar que suena el siguiente o la reserva (quedó sin probar en R4).
  - Pantallas con el estilo de `diseno/ESTILO.md` (D10) y la regla D18: la revelación es el momento gracioso de la app, tiene que lucirse.
  - Para probar audio, volumen bajo y sonidos tranquilos (como en F4).
  - Instalar la versión nueva en los dos aparatos y subir a GitHub al terminar (D6).
- **Detenerse cuando**: algo pida tarjeta o pago; haga falta una cuenta o dato que solo el usuario puede dar; o cambiar algo de `ENTREVISTA.md`.

## 4. Plan

| F | Objetivo | Entregable | Criterio de salida | Estado |
|---|---|---|---|---|
| F1 | Que la alarma suene siempre | Alarma simple | 5 pruebas y una mañana real | Hecha; falta la mañana real (S6) |
| F2 | Servicio, cuentas y amigos | Entrar, ID, amigos | Dos aparatos se ven | Hecha (R2) |
| F3 | El complot | Proponer, votar, cierre | Punto 3 | Hecha (R3) |
| F4 | Que suene el ganador | Baja del ganador, posponer, reserva | I4 resuelta | Hecha (R4) |
| F5 | Revelar y casos del dueño | Revelación (18–22), apagar desde el aviso, celular apagado, cambiar hora, borrar alarma, limpieza de audios | Ver Fase actual | Actual |
| F6 | Avisos con Firebase | Proyecto de Firebase gratis (lo crea el usuario con guía) y avisos 7, 8, 25 (sin reacción), cambio de hora y "cancelaste, cobarde", que llegan con la app cerrada. Extra: el aviso del cierre como segundo camino para bajar el ganador | Historia de ejemplo entera entre dos aparatos | Pendiente |
| F7 | Prueba real | App en 4 celulares una semana y lista de arreglos | Criterio de éxito. Resolver I5, I6 e I8 | Pendiente |

## 5. Supuestos

| S# | Supuesto | Estado | Evidencia |
|---|---|---|---|
| S3 | Sin fecha límite | Abierto | — |
| S4 | Audio de 30 s, posponer 5 min, se vale votarse, sin tope de amigos | Abierto (posponer con orden y vuelta, 30 s y votarse validados; falta tope de amigos) | R1, R3, R4 |
| S6 | La alarma suena en una mañana real | Abierto: no se usó todavía para despertarse. Se comprueba solo en F7 (5 mañanas seguidas); no volver a preguntarle al usuario | 12-05 |
| S10 | Los audios (hasta ~1 MB c/u) entran en el depósito gratis de Supabase para la prueba real | Abierto: grabaciones de 99–219 KB; la limpieza de F5 lo asegura | R3, R4 |

## 6. Incertidumbres abiertas

| I# | Qué no se sabe | Impacto | Cómo se verifica |
|---|---|---|---|
| I5 | Si es gracioso de verdad | Alto | F6 |
| I6 | Si suena en Xiaomi con MIUI/HyperOS original | Alto | Barato: pasarle la app a un amigo ya. Si no, F7 |
| I7 | Android 17 podría silenciar sonido de apps en segundo plano | Medio | Revisar antes de publicar |
| I8 | Qué pide Google Play para publicar (prueba cerrada con testers, permisos de alarma, privacidad, borrar cuenta) | Alto | Investigar antes de F7 (barato: leer reglas actuales) |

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
| D16 | Renombrar una sola vez las cuentas de prueba: @chiche → @xiaomi, @chichito → @samsung, a mano en el servicio. La gente no puede cambiar su @ID | Pedido del usuario: saber qué celular es cuál en las pruebas | 12-05 |
| D17 | Se puede retirar el voto mientras la votación está abierta (cambia `ENTREVISTA.md` punto 12) | Pedido del usuario | 12-05 |
| D18 | Regla de diseño para todo lo que se agregue: lindo, con la onda del complot, en el lugar donde uno lo buscaría, poco texto, que se entienda al toque | Pedido del usuario | 12-05 |
| D19 | Bajar el ganador solo con el despertador propio de la app, sin Firebase; reemplaza D14 (dos caminos, 12-05). Firebase se revisa en F6 (avisos) | Desvío R4: Firebase pedía crear una cuenta y una clave a mano; el despertador propio solo alcanzó (R4) | 12-05, 12-06 |
| D20 | La vieja F5 (revelar y avisar) se parte en F5 (revelar y casos del dueño) y F6 (avisos); la prueba real pasa a F7 | Propuesta de Claude: juntas eran ~9 piezas, y los avisos a otros celulares con la app cerrada necesitan decidir antes el camino (Firebase o no). El usuario puede rechazarla | 12-06 |
| D21 | Los avisos van con Firebase (FCM, plan gratis Spark), en F6. Ya armado, se suma el aviso del cierre como segundo camino para bajar el ganador (revisa D19; el despertador propio sigue siendo el principal) | Decisión del usuario sobre la recomendación de Claude: así llegan al toque con la app cerrada; sin Firebase llegaban tarde o nunca en Xiaomi | 12-06 |
| D15 | Pedidos de pantalla de R3 aceptados (sin @ID repetido, tarjeta con más aire, ícono en carteles, Complots solo con complot en juego); tercera cuenta @chichito en vez de @agu | Desvíos R3, pedidos del usuario; no afectan el plan | 12-05 |

## 8. Próxima acción

`/generar-prompt` en este chat para la F5. Opcional y barato: que un amigo con Xiaomi original pruebe la app (I6).

## 9. Temas abiertos

- Para F6: el usuario crea la cuenta de Firebase y copia la clave guiado paso a paso (Claude no escribe contraseñas ni claves en webs). Si en algún paso Firebase pide tarjeta, se frena y se vuelve a planificar (D2).
- Hallazgo R4: una alarma pospuesta quedó apagada a las 23:03 al tocar la pantalla desde la compu. Se registra en F5; mirar en F7 si se repite.
- **iPhone** (revisar en F7 junto con I8): exige reescribir la app, una Mac o servicio para armarla y 99 US$ por año, que choca con D2. Idea de Claude, más barata: amigos con iPhone como cómplices desde una página web (proponer y votar no necesita sonar).
- **Cómo hacer F7** (decide el usuario antes de F7): prueba cerrada de Google Play (pagar los 25 US$ ahí) o archivo a los amigos y Play después. Depende de I8.
- Al pasar a Play: registrar la huella de la firma de Play (R2). Supabase gratis se pausa tras una semana sin uso: la alarma suena igual, lo social se cae.
- Interfaz definitiva, nombre (candidato "Complot") e ícono: antes de F7.
- Puntos y rachas fuera de v1 salvo pedido. Link de invitación (D8). Pantalla de usuario sin amigos.
- Edad mínima, denuncias, banco de 30–50 sonidos: segunda vuelta.
- Espiar con una segunda cuenta: no se frena en v1.
- Sin volver a probar de F1: alarma en los 20 s después de prender; reinicio con PIN.

## 10. Historial

- 11-10 a 12-05: entrevista, plan v1–v7. R1 F1 cumple (5 pruebas sonaron). R2 F2 cumple (Supabase gratis, cuentas, amigos). R3 F3 cumple (proponer, votar, cierre a la hora exacta; S9 validado; quedan audios sin dueño → F5). Cambios: tiendas (D12), F4 partida (D13), cuentas renombradas (D16), retirar voto (D17), regla de diseño (D18).
- 12-05/06: R4, F4 cumple. Con la app cerrada y bloqueada bajó el ganador 14 min antes y sonó el de @samsung; posponer en orden con vuelta; reserva en modo avión, sin propuestas y con menos de 15 min. I4 resuelta. 0.4 instalada en los dos aparatos. Desvío: sin Firebase (D19). v8: F5 partida en revelar (F5) y avisos (F6), prueba real a F7 (D20). v9: avisos con Firebase en F6 (D21).

## 11. Fuentes

- `ENTREVISTA.md`: la app, reglas, casos, historia de ejemplo.
- `app-android/`: código de la app (F1–F4, versión 0.4). `servicio/esquema.sql`: datos, reglas y cierre automático en Supabase.
- `entregables/`: pruebas de F1 a F4; servicios comparados (`F2_servicio.md`); banco de sonidos (`F3_banco.md`).
- `diseno/`: `ESTILO.md` (estilo aprobado), referencia de Stitch, opciones de ícono.
- `RETORNOS.md`: R1–R4. `progreso/`: avance de F1–F4.
- `instalar/`: archivos para instalar en los celulares (fuera de GitHub).
