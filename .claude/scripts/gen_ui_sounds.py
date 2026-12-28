#!/usr/bin/env python3
"""Genera los efectos cortos de la interfaz: tap, start, stop y success (SoundFeedback).

Tres estilos con las mismas notas (sol mayor): start sube una quinta, stop la baja y success es el
acorde completo hacia arriba. Asi las tres acciones se reconocen como una sola familia.

  madera   lamina de marimba: ataque blando, cola corta
  gota     onda redonda que resbala hacia arriba, como una gota
  cristal  campana suave, cola larga

Uso:  python .claude/scripts/gen_ui_sounds.py --style madera            -> app/src/main/res/raw/<nombre>.wav
      python .claude/scripts/gen_ui_sounds.py --all --out <carpeta>     -> <carpeta>/<estilo>_<nombre>.wav
Requiere numpy. Sin azar: el resultado es siempre el mismo. No es la musica de fondo de Focus.
"""
import argparse
import os
import wave

import numpy as np

SR = 22050
G4, B4, D5, G5 = 392.0, 493.88, 587.33, 783.99
# nombre: ([(segundo, nota, volumen)], duracion, pico)
SCORE = {
    "tap": ([(0, D5, 1)], 0.09, 0.22),
    "start": ([(0, G4, .8), (.11, D5, 1)], 0.55, 0.40),
    "stop": ([(0, D5, .8), (.11, G4, 1)], 0.40, 0.34),
    "success": ([(0, G4, .7), (.09, B4, .75), (.18, D5, .85), (.29, G5, 1)], 0.80, 0.42),
}


def note(style, f, t):
    env = lambda attack, decay: np.where(t < 0, 0, np.clip(t / attack, 0, 1) * np.exp(-np.maximum(t, 0) / decay))
    s = lambda k: np.sin(2 * np.pi * f * k * np.maximum(t, 0))
    if style == "madera":
        return s(1) * env(.003, .11) + .28 * s(3.93) * env(.002, .03) + .08 * s(9.2) * env(.001, .012)
    if style == "gota":
        x = np.maximum(t, 0)
        phase = 2 * np.pi * f * (x - .32 * .035 * (1 - np.exp(-x / .035)))
        return np.sin(phase) * env(.006, .09) + .12 * np.sin(2 * phase) * env(.006, .05)
    return s(1) * env(.004, .22) + .35 * s(2.0) * env(.004, .16) + .16 * s(3.01) * env(.003, .09) + .07 * s(5.4) * env(.002, .04)


def render(style, name):
    score, seconds, peak = SCORE[name]
    t = np.arange(int(seconds * SR)) / SR
    y = sum(v * note(style, f, t - at) for at, f, v in score)
    fade = min(len(y) // 3, int(.06 * SR))
    y[-fade:] *= .5 * (1 + np.cos(np.linspace(0, np.pi, fade)))   # sin chasquido al cortar
    return y / np.abs(y).max() * peak


def save(path, y):
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((y * 32767).astype("<i2").tobytes())


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--style", choices=["madera", "gota", "cristal"], default="madera")
    ap.add_argument("--all", action="store_true", help="los tres estilos, con el estilo en el nombre")
    ap.add_argument("--out", default="app/src/main/res/raw")
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    for style in ["madera", "gota", "cristal"] if a.all else [a.style]:
        for name in SCORE:
            save(os.path.join(a.out, f"{style}_{name}.wav" if a.all else f"{name}.wav"), render(style, name))


if __name__ == "__main__":
    main()
