"""Genera el banco de 10 sonidos de Alarma2. Todo sintetizado acá (sin grabaciones ajenas): libre de derechos.

Uso: python generar_banco.py <carpeta de salida>
Salida: WAV mono 16 bits, 22050 Hz, de 3 a 8 segundos, sin silencio al principio ni al final.
"""
import sys
import wave
from pathlib import Path

import numpy as np

SR = 22050
rng = np.random.default_rng(7)


def t(seg):
    return np.arange(int(seg * SR)) / SR


def env(n, ataque=0.01, caida=0.05):
    e = np.ones(n)
    a = max(1, int(ataque * SR))
    c = max(1, int(caida * SR))
    e[:a] = np.linspace(0, 1, a)
    e[-c:] = np.minimum(e[-c:], np.linspace(1, 0, c))
    return e


def osc_fase(freq):
    """Fase acumulada para una frecuencia que cambia en el tiempo."""
    return 2 * np.pi * np.cumsum(freq) / SR


def sierra(fase):
    return 2 * ((fase / (2 * np.pi)) % 1.0) - 1


def cuadrada(fase):
    return np.sign(np.sin(fase))


def normal(x, pico=0.89):
    return x / (np.max(np.abs(x)) + 1e-9) * pico


def sirena():
    tt = t(6)
    f = 750 + 450 * np.sin(2 * np.pi * 0.5 * tt - np.pi / 2)
    fase = osc_fase(f)
    x = 0.6 * sierra(fase) + 0.4 * np.sin(fase)
    return x * env(len(tt))


def bocina_barco():
    partes = []
    for dur in (1.6, 0.35, 2.2):
        tt = t(dur)
        x = sum(sierra(2 * np.pi * f * tt) * a for f, a in ((92, 1), (138, 0.7), (184, 0.4), (93.5, 0.6)))
        partes.append(x * env(len(tt), 0.08, 0.15))
        partes.append(np.zeros(int(0.25 * SR)))
    return np.concatenate(partes[:-1])


def trompeta(f, dur):
    tt = t(dur)
    vib = 1 + 0.006 * np.sin(2 * np.pi * 5.5 * tt) * np.clip(tt / 0.2, 0, 1)
    fase = osc_fase(f * vib)
    x = sum(np.sin(fase * k) / k ** 0.8 for k in range(1, 9))
    return x * env(len(tt), 0.03, 0.06)


def diana():
    # Toque de trompeta inventado (no es la diana militar): sol-do-mi-sol en arpegio, repetido y con remate.
    G4, C5, E5, G5, C6 = 392.0, 523.3, 659.3, 784.0, 1046.5
    notas = [(G4, .18), (C5, .18), (E5, .18), (G5, .45), (E5, .18), (G5, .7),
             (G4, .18), (C5, .18), (E5, .18), (G5, .45), (E5, .18), (C6, 1.1)]
    out = []
    for f, d in notas:
        out.append(trompeta(f, d))
        out.append(np.zeros(int(0.03 * SR)))
    return np.concatenate(out)


def campana():
    tt = t(6)
    x = np.zeros_like(tt)
    for golpe in (0.0, 1.5, 3.0):
        u = np.clip(tt - golpe, 0, None)
        activo = tt >= golpe
        for r, a, d in ((0.5, 0.5, 1.2), (1.0, 1.0, 0.9), (1.19, 0.6, 0.7), (1.56, 0.4, 0.5), (2.0, 0.5, 0.4), (2.74, 0.3, 0.3)):
            x += activo * a * np.sin(2 * np.pi * 330 * r * u) * np.exp(-u / d)
    return x


def despertador():
    tt = t(5)
    martillo = (np.sin(2 * np.pi * 22 * tt) > 0).astype(float)
    corte = ((tt % 1.0) < 0.75).astype(float)  # suena 0,75 s y para un poquito
    x = (np.sin(2 * np.pi * 2350 * tt) + 0.6 * np.sin(2 * np.pi * 3110 * tt) + 0.3 * np.sin(2 * np.pi * 4700 * tt))
    return x * martillo * corte * env(len(tt))


def marcha_atras():
    out = []
    for _ in range(8):
        tt = t(0.42)
        out.append(np.sin(2 * np.pi * 1050 * tt) * env(len(tt), 0.005, 0.01))
        out.append(np.zeros(int(0.38 * SR)))
    return np.concatenate(out[:-1])


def laser():
    out = []
    for i in range(9):
        dur = 0.22 if i % 3 != 2 else 0.5
        tt = t(dur)
        f = 2400 * np.exp(-tt * (9 if dur < 0.3 else 5)) + 180
        x = cuadrada(osc_fase(f)) * np.exp(-tt * 4)
        out.append(x * env(len(tt), 0.002, 0.02))
        out.append(np.zeros(int(0.08 * SR)))
    return np.concatenate(out[:-1])


def tambores():
    tt = t(4.2)
    x = np.zeros_like(tt)
    golpes = np.concatenate([np.linspace(0, 2.6, 34), [2.75, 2.95, 3.1]])
    for i, g in enumerate(golpes):
        u = tt - g
        m = u >= 0
        fuerza = 0.35 + 0.65 * (i / len(golpes))
        ruido = rng.standard_normal(len(tt))
        x += m * fuerza * (0.7 * ruido * np.exp(-np.clip(u, 0, None) / 0.05) + np.sin(2 * np.pi * 180 * np.clip(u, 0, None)) * np.exp(-np.clip(u, 0, None) / 0.08))
    # platillo final
    u = np.clip(tt - 3.1, 0, None)
    x += (tt >= 3.1) * 0.9 * rng.standard_normal(len(tt)) * np.exp(-u / 0.6)
    return x


def payaso():
    out = []
    for f, d in ((440, .3), (330, .3), (440, .3), (330, .3), (494, .5), (370, .8)):
        tt = t(d)
        fase = osc_fase(f * (1 + 0.02 * np.sin(2 * np.pi * 30 * tt)))
        x = np.tanh(3 * (sierra(fase) + 0.5 * np.sin(fase * 2)))
        out.append(x * env(len(tt), 0.01, 0.05))
        out.append(np.zeros(int(0.06 * SR)))
    return np.concatenate(out[:-1])


def submarino():
    out = []
    for _ in range(3):
        tt = t(1.2)
        f = 220 + 260 * np.clip(tt / 0.5, 0, 1) ** 0.6
        x = np.tanh(2.5 * sierra(osc_fase(f)))
        out.append(x * env(len(tt), 0.02, 0.1))
        out.append(np.zeros(int(0.35 * SR)))
    return np.concatenate(out[:-1])


BANCO = [
    ("sirena", sirena), ("bocina_barco", bocina_barco), ("diana", diana), ("campana", campana),
    ("despertador", despertador), ("marcha_atras", marcha_atras), ("laser", laser),
    ("tambores", tambores), ("payaso", payaso), ("submarino", submarino),
]


def guardar(ruta, x):
    datos = (normal(x) * 32767).astype("<i2")
    with wave.open(str(ruta), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(datos.tobytes())


if __name__ == "__main__":
    salida = Path(sys.argv[1])
    salida.mkdir(parents=True, exist_ok=True)
    for nombre, f in BANCO:
        x = f()
        guardar(salida / f"{nombre}.wav", x)
        print(f"{nombre}: {len(x) / SR:.1f} s")
