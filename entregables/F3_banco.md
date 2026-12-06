# F3: de dónde sale cada sonido del banco

Los 10 sonidos los generó Claude con `app-android/tools/generar_banco.py`, a partir de ondas, ruido y envolventes calculadas con números. No tienen grabaciones ni pedazos de música de nadie, así que están libres de derechos (como CC0). Para volver a generarlos: `python app-android/tools/generar_banco.py`. Salen en `app-android/app/src/main/assets/banco/`, en WAV mono de 22050 Hz.

| Archivo | Nombre en la app | Cómo se hizo |
|---|---|---|
| sirena.wav | Sirena | Tono que sube y baja (sierra más seno), 6 s |
| bocina_barco.wav | Bocina de barco | Tres toques graves (largo, corto, largo) con ondas de sierra |
| diana.wav | Diana | Toque de trompeta inventado: arpegio sol-do-mi-sol. No es la diana militar |
| campana.wav | Campana | Tres golpes de campana: tonos mezclados que se apagan de a poco |
| despertador.wav | Despertador | Campanilla rápida y aguda, con un corte cortito cada segundo |
| marcha_atras.wav | Marcha atrás | Pitido intermitente de camión |
| laser.wav | Láser | Disparos: tono cuadrado que baja rápido |
| tambores.wav | Tambores | Redoble que va creciendo y un platillo al final (ruido y tono grave) |
| payaso.wav | Bocina de payaso | Bocina saturada que alterna dos notas y remata con otras dos |
| submarino.wav | Submarino | Tres tonos graves saturados que suben, con pausas |
