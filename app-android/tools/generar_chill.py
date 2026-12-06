"""Genera dos sonidos tranquilos para el banco de Alarma2 (arpa y guitarrita). Sintetizados acá: libres de derechos.

Uso: python generar_chill.py <carpeta de salida>
Salida: WAV mono 16 bits, 22050 Hz, como el resto del banco.
"""
import sys
import wave
from pathlib import Path

import numpy as np

SR = 22050


def cuerda(freq, dur, brillo=0.996, semilla=0):
    """Cuerda pulsada (Karplus-Strong): suena a arpa o guitarra según el brillo."""
    rng = np.random.default_rng(semilla)
    n = int(dur * SR)
    p = int(SR / freq)
    buf = rng.uniform(-1, 1, p)
    out = np.zeros(n)
    for i in range(n):
        out[i] = buf[i % p]
        buf[i % p] = brillo * 0.5 * (buf[i % p] + buf[(i + 1) % p])
    return out


def mezclar(notas, total):
    x = np.zeros(int(total * SR))
    for k, (ini, f, dur, vol, brillo) in enumerate(notas):
        s = cuerda(f, dur, brillo, k) * vol
        a = int(ini * SR)
        x[a:a + len(s)] += s[: len(x) - a]
    x /= np.max(np.abs(x)) + 1e-9
    return x * 0.8


def nota(m):
    return 440 * 2 ** ((m - 69) / 12)


def arpa():
    # Arpegio subiendo y bajando en Do mayor 7, sin apuro.
    escala = [60, 64, 67, 71, 72, 76, 79, 83, 84, 79, 76, 72]
    notas = [(i * 0.28, nota(m), 2.4, 0.6, 0.997) for i, m in enumerate(escala)]
    return mezclar(notas, 5.6)


def guitarrita():
    # Rasgueo suave: Do - La menor - Fa - Sol, cada acorde con las cuerdas apenas desfasadas.
    acordes = [[48, 55, 60, 64, 67], [45, 52, 57, 60, 64], [41, 48, 53, 57, 60], [43, 50, 55, 59, 62]]
    notas = []
    for j, ac in enumerate(acordes):
        for k, m in enumerate(ac):
            notas.append((j * 1.3 + k * 0.035, nota(m), 1.8, 0.5, 0.994))
    return mezclar(notas, 5.6)


def guardar(x, ruta):
    with wave.open(str(ruta), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((np.clip(x, -1, 1) * 32767).astype("<i2").tobytes())


if __name__ == "__main__":
    salida = Path(sys.argv[1])
    salida.mkdir(parents=True, exist_ok=True)
    guardar(arpa(), salida / "arpa.wav")
    guardar(guitarrita(), salida / "guitarrita.wav")
    print("listo")
