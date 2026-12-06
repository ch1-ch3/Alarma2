# F4: pruebas de "que suene el ganador"

Aparatos: celular del usuario (Redmi Note 10, Android 17, perfil **@xiaomi**, app 0.4-F4). El aparato de **@samsung** no se ve desde la compu: lo suyo se comprueba en el servicio.
Cuenta de prueba en el servicio: **@prueba_f4** (sin Google, solo para proponer y votar; se borra al cerrar la fase). Las pruebas "en el servicio" se hicieron en el editor SQL de Supabase, actuando con la identidad de cada cuenta cuando hacía falta (las mismas reglas que valen para la app o para cualquiera por fuera).
"App cerrada" = proceso de la app terminado desde la compu antes de cada prueba (`am kill`, que deja armadas las alarmas, como pasa cuando Android cierra la app). "Bloqueado" = pantalla apagada y bloqueada.
Todas las alarmas de prueba sonaron al 9–11% de volumen.

Desvío (pedido del usuario, 21:58): se hizo **un solo camino** para bajar el ganador, el despertador propio de la app (A). El aviso del servicio por Firebase (B) no se armó, porque exigía crear una cuenta y una clave a mano. Por eso la verificación 7 del prompt ("si el aviso no llega, el despertador igual baja") se cumple de otra forma: todas las bajadas de esta tabla las hizo el despertador propio, sin ningún aviso.

## Cómo funciona (resumen)

- Cuando cierra la votación (15 min antes), el servicio guarda el ganador y el orden (eso ya existía de F3).
- 1 min después del cierre (14 min antes de sonar) la app se despierta sola, aunque esté cerrada y bloqueada, y le pregunta al servicio. Si la votación todavía no cerró, reintenta al minuto. Si no hay internet, reintenta cada 3 min y, además, apenas vuelve la conexión.
- Baja los audios (los del banco ya vienen en la app), revisa que se puedan leer y que suenen, y los guarda en una parte del celular que ninguna pantalla muestra.
- A la hora: toca el ganador en loop con 1 s de silencio, al volumen de la alarma. Si uno no anda, el siguiente; si no hay nada, la reserva.
- Posponer: toca el siguiente de la lista y, al terminar, vuelve al primero.
- Antes del cierre el dueño no puede pedir nada al servicio: le devuelve 0 sonidos y 0 audios.

## Pruebas

| # | Prueba | Qué se hizo | Esperado | Real | Cómo se comprobó |
|---|---|---|---|---|---|
| 1 | Renombrar cuentas | En el servicio: @chiche → @xiaomi, @chichito → @samsung (y su nombre visible "chichito" → "samsung") | Mismo usuario, todo lo suyo sigue | @xiaomi: 1 alarma, 1 amigo, 1 propuesta; @samsung: 1 alarma, 1 amigo, 1 propuesta, 1 voto (igual que antes). En el celular: "@xiaomi" en Amigos y "samsung @samsung" como cómplice | Servicio 21:50; pantalla del celular 21:53 |
| 2 | Retirar el voto | En el complot de @prueba_f4: Votar y después "Retirar" | El contador baja, no queda voto, vuelve "Votar" | "1 voto" + "Tu voto · Retirar" → "0 votos" + VOTAR | Registro 21:54:56 "Voto retirado en votación 13"; servicio: 0 votos en la votación 13; pantalla |
| 2b | Retirar con la votación cerrada | Con la identidad de @samsung, borrar su voto de la votación 11 ya cerrada | Rechazado | 0 borrados | Servicio 22:43. En la app, "Retirar" solo se dibuja con la votación abierta |
| 3 | El dueño no puede espiar | Con la identidad de @xiaomi, antes del cierre: pedir sus sonidos y los audios de su votación | Nada | 0 sonidos, 0 audios | Servicio 21:56 |
| 4 | Alarma puesta con menos de 15 min | Alarma 22:02 puesta 21:56; app cerrada y bloqueado | Reserva | Votación cerrada 21:57:00 sin propuestas; 21:57:27 bajó "0 de 0"; 22:02:00 "Nadie propuso: suena la reserva" | Registro + servicio |
| 5 | Sin propuestas | Alarma 22:20, nadie propuso; app cerrada, bloqueado (y en modo avión desde 22:14) | Reserva | 22:06:00 bajó "0 de 0" (con internet todavía); 22:20:00 suena la reserva | Registro + servicio (votación 15 cerrada 22:05:00 sin orden) |
| 6 | Modo avión desde antes del cierre | Alarma 22:35 con propuesta "Trompeta" de @prueba_f4; modo avión 22:14; app cerrada y bloqueado | Reserva | El servicio cerró 22:20:00 con ganador "diana". En el celular: 22:21, 22:24, 22:27, 22:30, 22:33 "sin internet", reintenta; 22:35:00 "Sin ganador bajado: suena la reserva" | Registro + servicio |
| 7 | Vuelve internet | Se sacó el modo avión 22:35 | El trabajo pendiente corre solo | 22:35:39 "Volvió internet: bajar ganador 4" (ya era tarde: no hace nada) y "alarmas subidas" | Registro |
| 8 | Baja el ganador con la app cerrada | Alarma 22:56 con la grabación de @samsung (2 votos) y "Sirena" de @prueba_f4 (0 votos); app cerrada y bloqueado | A las 22:42 baja los 2 | 22:42:00 se despertó sola; 22:42:03 "bajado: 2 de 2 sonidos, 96 KB" | Registro; servicio: votación 11 cerrada 22:41:00, orden grabación > sirena, audio de 99 KB |
| 9 | Suena el ganador | La misma, a las 22:56, app cerrada y bloqueado | La grabación de @samsung, en loop | 22:56:00 "Suena el sonido del complot n° 1 (audio bajado)", vueltas con 1 s de silencio | Registro + servicio (ganador = grabación) |
| 10 | Posponer → el segundo | Posponer a las 22:57 | 23:02 suena la sirena | 23:02:57 "complot n° 2 (banco sirena)" | Registro |
| 11 | Nadie la apaga | Alarma 23:24 con "Guitarrita" (1 voto) y "Arpa tranqui" (0), sonidos tranquilos nuevos del banco; app cerrada y bloqueado; nadie la tocó | Suena 10 min y se pospone sola | 23:10:00 bajó "2 de 2"; 23:24:00 "complot n° 1 (banco guitarrita)"; 23:34:00 "10 minutos sin apagar: se pospone sola" | Registro + servicio (votación 20: guitarrita > arpa) |
| 12 | Al terminar la lista vuelve al ganador | La misma: 23:39 suena; se pospone a mano; 23:44 | 23:39 arpa (n° 2), 23:44 guitarrita (n° 1) | 23:39:00 "n° 2 (banco arpa)"; 23:44:16 "n° 1 (banco guitarrita)"; apagada 23:44:47 | Registro |
| 13 | F3 sigue andando | Proponer "Arpa tranqui" del banco en el complot de @prueba_f4; votar ya probado en 2 | Queda la propuesta | 23:46:06 "Propuesta mandada: banco arpa en votación 13" | Registro |
| 14 | F1 sigue andando | Las pruebas 4, 5, 6, 9 y 11 sonaron con la app cerrada y el celular bloqueado; 5 y 6, además, en modo avión | Suena a horario | Todas a la hora exacta (:00 a :00.4 s) | Registro |
| 15 | Lo bajado no se ve | Dónde quedan los audios | En una parte privada de la app, sin pantalla que los muestre | Carpeta privada de la app (`files/sonar`), solo 1 archivo (el de la alarma 22:56). Ninguna pantalla lo lista | Celular, leído desde la compu |

Pesos (S10): el único audio grabado bajado pesó 99 KB (2,25 s). Los del banco no se bajan: vienen en la app.

Las 8 verificaciones del prompt: 1 → 1 · 2 → 2, 2b · 3 → 8, 9 · 4 → 10, 12 · 5 → 6 · 6 → 5 (y 4) · 7 → no aplica tal cual (desvío: un solo camino); el despertador propio bajó solo en 4, 5, 8 y 11, y reintentó solo sin internet en 6 · 8 → 13, 14, 2.

Casos del punto 7: nadie propuso → 5; sin internet para bajar → 6; audio roto o mudo → se revisa al bajar (si no se lee o no suena, se saltea) y, si falla al sonar, pasa al siguiente o a la reserva: está hecho pero no se pudo provocar en una prueba real (pendiente, se puede forzar en F5/F6); pospone más veces que sonidos hay → 12; nadie la apaga → 11; puesta con menos de 15 min → 4.

Hallazgo: a las 23:03:33 la alarma pospuesta (sirena) quedó apagada en vez de pospuesta. En ese momento se tocó la pantalla desde la compu justo después del botón de encendido, y el usuario dice que la pospuso él: el toque pudo caer sobre "Apagar". Las otras 6 veces Posponer y Apagar anduvieron bien. Para mirar en F6 si se repite.

Desvío 2 (pedido del usuario, 23:04): en las pruebas que suenen, nada de sirenas: algo tranquilo. Se sumaron dos sonidos tranquilos al banco, "Arpa tranqui" y "Guitarrita" (`tools/generar_chill.py`), y se usaron en las pruebas 11–13.

Limpieza al cerrar: se borró @prueba_f4 con su alarma, propuestas, votos y amistad (todo en 0, comprobado en el servicio a las 23:46). Se borraron del celular las alarmas de prueba 22:02, 22:20, 22:35 y 23:24 (queda la 22:56 de antes, apagada, con volumen 11%). No se subió ningún audio nuevo al depósito.
