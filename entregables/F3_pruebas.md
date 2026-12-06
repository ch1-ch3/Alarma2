# F3: pruebas del complot

Aparatos: celular del usuario (Redmi Note 10, Android 17, perfil **@chiche**, app 0.3-F3) y una tercera cuenta nueva del usuario, **@chichito** (creada 2026-12-05 20:50, en vez de @agu). Servicio: Supabase `alarma2` (plan gratis).
Cuenta de prueba en el servicio: **@prueba_f3** (sin Google, solo para armar datos; se borra al cerrar la fase). Las pruebas "en el servicio" se hicieron en el editor SQL de Supabase actuando con la identidad de cada cuenta (las mismas reglas que se aplican cuando pide la app o cualquiera por fuera).

## Servicio (pasos 1 y 2)

| # | Prueba | Qué se hizo | Esperado | Real | Cómo se comprobó |
|---|---|---|---|---|---|
| S1 | Proponer una vez | @chiche propone en una alarma de @prueba_f3 y vuelve a proponer | La segunda se rechaza | Rechazada (23505) | Servicio, 2026-12-05 14:02 |
| S2 | Propuesta definitiva | @chiche intenta cambiar y borrar su propuesta | Rechazado | Rechazado (42501) los dos | Servicio, 14:02 |
| S3 | Mismo sonido del banco | @agu propone el "gallo" que ya propuso @chiche | "Ya lo propusieron" | Rechazada (23505, índice del banco) | Servicio, 14:02 |
| S4 | Audio a nombre ajeno | @agu propone con la ruta de audio de otro | Rechazado | Rechazada (42501) | Servicio, 14:02 |
| S5 | Un voto por persona | @chiche vota la sirena y cambia al grito | Un solo voto suyo | 1 voto | Servicio, 14:02 |
| S6 | El dueño no ve nada | Con la identidad de @prueba_f3 (dueño): leer votaciones, propuestas, votos y audios de sus alarmas; proponer y crear votaciones | 0 y rechazos | Ve 0 propuestas, 0 votos, 0 audios, 0 votaciones suyas (solo 1 ajena, de @agu); proponer y crear votación rechazados (42501) | Servicio, 14:02 y 14:53 |
| S7 | Cierre automático y ganador | 4 alarmas de @prueba_f3 a 17 min; votos armados | Cierran solas 15 min antes con el ganador correcto | Cerraron a las **14:04:00.03**: más votado ("Grito", 2 votos, aunque la sirena se propuso antes); empate 1–1 → el primero ("Gallo"); una sola sin votos → esa ("Campana"); sin propuestas → nadie. Orden completo guardado | Servicio, 14:04 |
| S8 | Votar con la votación cerrada | @agu intenta cambiar su voto tras el cierre | Rechazado | Rechazado (42501) | Servicio, 14:05 |
| S9 | El dueño corre la hora más tarde con la votación cerrada | Alarma 1 de @prueba_f3 +30 min | Se reabre con propuestas y votos | Abierta otra vez, 2 propuestas y 2 votos, cierra 14:34 | Servicio, 14:05 |
| S10 | Sacar a un amigo | @prueba_f3 saca a @chiche | Se borra su propuesta de la votación pendiente | Antes: Campana (@agu) y Sirena (@chiche); después: solo Campana | Servicio, 14:05 |
| S11 | Alarma que se repite | Alarma "todos los días" de @prueba_f3 que suena 14:06 | Apenas suena, votación de mañana | 14:06:00.04 se creó la del 06-12 14:06; la de hoy quedó cerrada | Servicio, 14:10 |
| S12 | El esquema se puede correr de nuevo | Se corrió `servicio/esquema.sql` entero sobre lo de F2 | Sin errores ni pérdida | Corrió sin errores; las 2 alarmas existentes quedaron con su votación | Servicio, 14:00 |

## App en el celular del usuario (pasos 3 y 4)

| # | Prueba | Qué se hizo | Esperado | Real | Cómo se comprobó |
|---|---|---|---|---|---|
| A1 | Ver complots | Complots con @prueba_f3 como amigo | Tarjeta con cierre, propuestas y botón | "Cierra en 1 h 57 min", "1 propuesta", COMPLOTAR | Pantalla del celular leída desde la compu, 14:50 |
| A2 | Audio mudo | Subir `prueba_mudo.wav` (8 s de casi nada) | Rechazado | "Este audio no se escucha, grabá otro." | Pantalla y registro 14:51:17 |
| A3 | Audio de más de 30 s | Subir `prueba_largo_40s.wav` | Rechazado | "Dura 40 segundos y el máximo es 30." | Pantalla y registro 14:51:35 |
| A4 | Subir uno propio | Subir `prueba_propio.wav` (6 s, estéreo 48 kHz, 1 s de silencio al inicio) | Se recorta el silencio, se escucha antes, se manda | Quedó de 5 s; "Propuesta mandada: subido" | Registro 14:52:09; servicio: propuesta `subido` y archivo `6/<chiche>.wav` de 219 KB en el depósito |
| A5 | Votar y cambiar el voto | Votar "Campana" y después la propia | Un solo voto, "Va ganando" se mueve | Así; en el servicio 1 voto de @chiche | Pantalla y registro 14:52:19 y 14:52:29; servicio 14:53 |
| A6 | Escuchar una propuesta | Tocar play en la propia | Baja el audio y suena | Bajó 219 KB y mostró "parar" | Registro y pantalla 14:52:45 |
| A7 | Audio: quién lo ve | Con la identidad del dueño y de un amigo | Dueño 0, amigo 1 | Dueño 0, @agu 1 | Servicio 14:53 |
| A8 | Sin conexión dice "no se pudo cargar" | Modo avión, app cerrada y abierta | "No se pudo cargar" | Alarmas: "No se pudo cargar lo de tus amigos (sin conexión)"; Complots: "No se pudo cargar" | Pantalla 14:54 |
| A9 | Suena en modo avión y bloqueado (F1) | Alarma en 2 min puesta sin internet, pantalla apagada y bloqueada | Suena a horario | "Suena la alarma 2 (14:56)" a las 14:56:00.04, bloqueado y en modo avión; apagada 14:56:13 | Registro del celular |
| A10 | Cambio sin internet se sube solo | Con la app en segundo plano, se sacó el modo avión | Sube sin abrir la app | 14:56:28 vuelve internet; 14:56:31 "Volvió internet: alarmas subidas" | Registro; servicio: alarmas de @chiche subidas 14:56:30 con la 14:56 apagada |

Hallazgo arreglado durante la prueba A10: faltaba el permiso de "estado de la red" para dejar la subida pendiente (la primera vez falló). Agregado, recompilado e instalado; segunda vez funcionó.

## Entre dos cuentas (paso 5)

El usuario usó una cuenta nueva, @chichito, en lugar de @agu. Se agregaron como amigos (amistad aceptada en el servicio). Desde la compu se ve el celular de @chiche; el aparato de @chichito no, así que lo que pasó ahí se comprueba con el servicio o lo informa el usuario.

| # | Prueba | Qué se hizo | Esperado | Real | Cómo se comprobó |
|---|---|---|---|---|---|
| D1 | El amigo ve las alarmas | @chichito ve la alarma de las 22:56 de @chiche, y @chiche ve la de las 21:20 de @chichito | Cada uno ve la del otro y puede proponer | Los dos propusieron en la alarma del otro | Servicio: propuestas en las votaciones 10 y 11 |
| D2 | Proponer desde el banco | @chiche elige "Bocina de payaso" en la alarma de @chichito (todos los días, 21:20) | Queda la propuesta | `banco` "Bocina de payaso", 20:56:33 | Servicio |
| D3 | Proponer grabando | @chichito graba en la alarma de @chiche (22:56, una vez) | Queda la propuesta con su audio | `grabado` "Grabación de @chichito", 2,25 s, archivo `11/<chichito>.wav` de 99 KB | Servicio |
| D4 | Cierre real con ganador | Votación de la alarma de las 21:20 | Cierra sola a las 21:05 y gana la única propuesta, aunque no tenga votos | Cerró a las **21:05:00.01**; ganó "Bocina de payaso"; orden guardado (1) | Servicio, 21:05 |
| D5 | Votación del día siguiente | La misma alarma, que se repite todos los días | Apenas suena a las 21:20, se abre la de mañana | Votación del 06-12 21:20 creada a las **21:20:00.02**, abierta | Servicio, 21:20 |
| D6 | La alarma de @chichito suena | 21:20 en el aparato de @chichito | Suena | La app de @chichito mandó esa alarma al servicio a las 21:20:04, así que estaba andando a esa hora. Que sonó no se vio de forma directa | Servicio; falta que lo confirme el usuario |

Las 8 verificaciones del prompt: 1 → D2, D3, A4 · 2 → A5, S5 · 3 → A2, A3 · 4 → S6, A7 · 5 → D4, S7 · 6 → D5, S11 · 7 → A10, A8 · 8 → A9, D1.
La votación de la alarma de las 22:56 de @chiche (cierra 22:41) no se esperó: el cierre ya está comprobado en D4 y S7.

Limpieza al cerrar: se borró la cuenta @prueba_f3 con sus alarmas, votaciones, propuestas, votos y amistades (todo en 0, comprobado), los audios de prueba `6/` y `8/` del depósito, y los audios de prueba de Descargas del celular.
