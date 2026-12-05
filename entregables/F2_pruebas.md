# F2: pruebas entre dos aparatos

Aparatos: celular del usuario (Redmi Note 10, Android 17, cuenta Google del usuario, perfil **@chiche**) y celular de un amigo (APK de prueba enviada por el usuario, su propia cuenta Google, perfil **@agu**). Servicio: Supabase `alarma2`.

| # | Prueba | Resultado | Cómo se comprobó |
|---|---|---|---|
| 2 | Dos cuentas entran, eligen @ID y nombre; una pide y la otra acepta | Cumple | Registro del celular: "Entró con Google: 25b3…", "Perfil creado: @chiche" (19:06). Servicio (consulta 2026-11-24): perfiles `chiche` (19:06) y `agu` (19:12); amistad `agu -> chiche` en estado `aceptada`. |
| 3 | Cada uno ve las alarmas del otro en Complots con hora, días y "Cierra en" | Cumple (informado por el usuario) | El usuario contó que vio la alarma del amigo y el amigo la suya. Servicio: alarma de `agu` 19:20 subida. |
| 4 | Un cambio de hora aparece en el otro aparato en menos de un minuto | Cumple | Pantalla de @chiche leída desde la compu cada 4 s (2026-12-05), en Complots: 13:41:39 muestra @agu 13:20 ("Cierra en 23 h 24 min"); 13:42:10 aparece 14:20 ("Cierra en 23 min"); 13:43:32 aparece 15:20. El usuario confirmó que cambió la hora en el otro aparato y lo vio enseguida. La app pide los datos cada 20 s. |
| 5 | El amigo no puede cambiar ni borrar una alarma ajena, ni por fuera de la app | Cumple | En el editor SQL del servicio, actuando como `authenticated` con la identidad de @chiche (todo deshecho al final): ve 1 alarma de @agu; `update` de alarma ajena → 0 filas; `delete` → 0 filas; `insert` a nombre de @agu → rechazado (42501); cambiar el nombre de @agu → 0 filas. |
| 6 | Al sacar al amigo deja de ver sus alarmas enseguida | Cumple | Pantalla de @chiche leída desde la compu (2026-12-05): 13:44:28 Amigos muestra "Tus cómplices (1) @agu"; 13:45:02, tras eliminarlo, Complots muestra "Sin cómplices todavía". Del lado de @agu: informado por el usuario (también desapareció). |
| 7 | Un @ID repetido se rechaza | Cumple | Misma prueba: @chiche intenta ponerse `agu` → rechazado (23505, único). La app muestra "Ese @ID ya lo tiene otra persona". |
| 8 | F1 sigue: suena con pantalla bloqueada y en modo avión | Cumple | Registro del celular (2026-12-05): modo avión prendido 13:24:10, pantalla apagada y bloqueada 13:24:16; "Suena la alarma 1 (13:27)" a las 13:27:00.044 con vueltas de sonido; "pospuesta 5 minutos" 13:27:11; vuelve a sonar 13:32:11; "apagada" 13:32:14. Los intentos de subir al servicio fallaron sin internet y no frenaron nada. |

Notas
- La pantalla de permiso de Google quedó en "modo prueba" y aun así el amigo entró sin problemas (Entrar con Google solo pide nombre y mail).
- Las reglas están en `servicio/esquema.sql`.
- Hallazgo (prueba 8): si se cambia una alarma sin internet, la copia en el servicio queda vieja hasta que se vuelve a abrir la app con internet. Para F2 alcanza; para F3/F4 conviene que se suba sola al volver la conexión, porque los amigos proponen según esa hora.
