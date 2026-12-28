#!/usr/bin/env python3
"""Genera los sonidos de fondo de Focus (res/raw/focus_sound_*.ogg).

Cada archivo es un fragmento corto de una grabación CC0 de Freesound; la app lo encadena sin fin con
SoundSplicer. «alpha» no sale de una grabación: se sintetiza aquí (acorde en Sol + 191 Hz en el oído
izquierdo y 201 Hz en el derecho). Origen y licencias: app/src/main/res/raw/readme.txt.

Uso:  python .claude/scripts/gen_focus_sounds.py CARPETA [--only rain,bells]
CARPETA tiene un .ogg por sonido con el nombre de SOURCES (la preescucha -hq.ogg de su página, o el
original convertido). Requiere numpy, av y soundfile >= 0.13.
"""
import argparse
import os

import av
import numpy as np
import soundfile as sf

RAW = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../app/src/main/res/raw")
RMS = 10 ** (-22 / 20)   # mismo nivel medio para todos
PEAK = 0.9

# salida: (archivo, segundo inicial, duración, frecuencia, canales, compresión Vorbis 0..1)
SOURCES = {
    "ambient": ("ambiente", 60, 150, 24000, 2, 0.6),
    "choir": ("coro", 16, 150, 24000, 2, 0.6),
    "glimmer": ("destellos", 20, 150, 24000, 2, 0.6),
    "drift": ("deriva", 17, 150, 24000, 2, 0.6),
    "air": ("aire", 106, 150, 24000, 2, 0.6),
    "bells": ("campanas", 125, 150, 24000, 2, 0.6),
    "rain": ("lluvia", 80, 60, 44100, 2, 0.8),
    "stream": ("arroyo", 311, 60, 44100, 1, 0.7),
}
ALPHA = (120, 24000, 2, 0.6)


def load(path, start, seconds, rate, channels):
    resampler = av.AudioResampler(format="flt", layout="stereo" if channels == 2 else "mono", rate=rate)
    parts, need = [], (start + seconds) * rate
    have = 0
    try:
        for frame in av.open(path).decode(audio=0):
            for out in resampler.resample(frame):
                parts.append(out.to_ndarray().reshape(-1, channels))
                have += len(parts[-1])
            if have >= need:
                break
    except av.error.FFmpegError:
        pass   # una descarga parcial acaba a mitad de página
    audio = np.concatenate(parts)[start * rate:need]
    if len(audio) < seconds * rate:
        raise SystemExit(f"{path}: hacen falta {start + seconds} s y solo hay {have / rate:.0f}")
    return audio


def alpha(seconds, rate):
    rng = np.random.default_rng(7)
    t = np.arange(seconds * rate) / rate
    dry = np.zeros((len(t), 2))
    for freq, amp in ((98, .5), (146.83, .42), (196, .36), (246.94, .2), (293.66, .2), (440, .09), (587.33, .05)):
        for detune in (-.0018, .0011, .0023):
            swell = .5 + .5 * np.sin(2 * np.pi * t / rng.uniform(19, 47) + rng.uniform(0, 6.28))
            swell = .12 + .88 * swell ** 1.5
            phase, pan, w = rng.uniform(0, 6.28), rng.uniform(.25, .75), 2 * np.pi * freq * (1 + detune)
            voice = amp * swell * (np.sin(w * t + phase) + .16 * np.sin(2 * w * t + phase))
            dry += voice[:, None] * np.sqrt([1 - pan, pan])
    # reverberación: ruido con caída exponencial y sin agudos
    n = 5 * rate
    ir = rng.normal(size=(n, 2)) * np.exp(-np.arange(n) / rate / 1.3)[:, None]
    ir = np.fft.irfft(np.fft.rfft(ir, axis=0) / (1 + (np.fft.rfftfreq(n, 1 / rate) / 1400) ** 2)[:, None], n, axis=0)
    ir /= np.sqrt((ir ** 2).sum(0))
    size = 2 ** int(np.ceil(np.log2(len(t) + n)))
    wet = np.fft.irfft(np.fft.rfft(dry, size, axis=0) * np.fft.rfft(ir, size, axis=0), size, axis=0)[:len(t)]
    mix = .55 * dry + .6 * wet
    mix /= np.sqrt((mix ** 2).mean())
    return mix + .55 * np.stack([np.sin(2 * np.pi * 191 * t), np.sin(2 * np.pi * 201 * t)], 1)


def save(name, audio, rate, compression):
    audio = audio * RMS / np.sqrt((audio ** 2).mean())
    loud = np.abs(audio) > PEAK / 2   # sólo los picos sueltos: rodilla suave hasta PEAK
    audio[loud] = np.sign(audio[loud]) * PEAK / 2 * (1 + np.tanh(np.abs(audio[loud]) * 2 / PEAK - 1))
    path = os.path.join(RAW, f"focus_sound_{name}.ogg")
    with sf.SoundFile(path, "w", rate, audio.shape[1], format="OGG", subtype="VORBIS",
                      compression_level=compression) as out:
        for i in range(0, len(audio), rate):
            out.write(audio[i:i + rate])
    print(f"{name}: {len(audio) / rate:.0f} s, {os.path.getsize(path) / 1e6:.2f} MB, pico {np.abs(audio).max():.2f}, "
          f"picos recortados {100 * loud.mean():.3f}%")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("folder")
    parser.add_argument("--only", default="")
    args = parser.parse_args()
    only = set(filter(None, args.only.split(",")))
    for name, (file, start, seconds, rate, channels, compression) in SOURCES.items():
        if not only or name in only:
            save(name, load(os.path.join(args.folder, file + ".ogg"), start, seconds, rate, channels), rate, compression)
    if not only or "alpha" in only:
        seconds, rate, _, compression = ALPHA
        save("alpha", alpha(seconds, rate), rate, compression)


if __name__ == "__main__":
    main()
