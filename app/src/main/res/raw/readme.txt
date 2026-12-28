UI feedback sounds
==================

tap.wav, start.wav, stop.wav, success.wav: played by SoundFeedback. Synthesised,
not sourced (22 kHz mono WAV); regenerate them with
  python .claude/scripts/gen_ui_sounds.py --style madera

The user chose "madera" (wood) on 2026-12-28 and also liked "cristal" (glass),
kept for some other moment that needs its own sound. Nothing uses glass yet, so
its files are not in the app; get them with
  python .claude/scripts/gen_ui_sounds.py --all --out FOLDER

Focus chains
------------
  focus_chains_lock.wav     Focus: chains lock in (block mode + running), 1.7 s
  focus_chains_release.wav  Focus: chains release, 0.6 s

Synthesised, not sourced: regenerate both with
  python .claude/scripts/gen_focus_chain_sounds.py
(stereo 44.1 kHz WAV; the timing matches FocusChainsMotion).

Focus background sounds
-----------------------
focus_sound_*.ogg: short clips that SoundSplicer chains endlessly. Built with
  python .claude/scripts/gen_focus_sounds.py FOLDER
from recordings published on Freesound under CC0 1.0 (public domain, no credit
needed). Licence read on each page on 2026-12-28; the clips come from the page's
high-quality preview.

  ambient  bassimat          https://freesound.org/people/bassimat/sounds/883279/
  choir    PhonZz            https://freesound.org/people/PhonZz/sounds/242773/
  glimmer  bassimat          https://freesound.org/people/bassimat/sounds/876631/
  drift    Andrewkn          https://freesound.org/people/Andrewkn/sounds/455855/
  air      +frame+           https://freesound.org/people/+frame+/sounds/841874/
  bells    bassimat          https://freesound.org/people/bassimat/sounds/855554/
  rain     speakwithanimals  https://freesound.org/people/speakwithanimals/sounds/525046/
  stream   s-light           https://freesound.org/people/s-light/sounds/514683/
  alpha    synthesised by the script, no recording
