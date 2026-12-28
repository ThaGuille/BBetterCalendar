UI feedback sounds
==================

Drop short .ogg files here to enable in-app audio feedback. Until then,
SoundFeedback is a no-op and only haptics fire.

Expected files
--------------
  tap.ogg       generic button taps           (< 100 ms)
  start.ogg     timer / session start         (< 600 ms)
  stop.ogg      timer pause / cancel          (< 400 ms)
  success.ogg   session / streak success      (< 800 ms)

Format: 22 kHz mono OGG Vorbis, normalized to -12 LUFS.

Where to source them (free, no attribution preferred)
-----------------------------------------------------
  - https://pixabay.com/sound-effects/search/ui/
  - https://mixkit.co/free-sound-effects/click/
  - https://m2.material.io/design/sound/sound-resources.html
  - https://freesound.org/  (check per-clip license)

After adding files, uncomment the matching pool.load(...) calls inside
SoundFeedback#SoundFeedback(Context).

Already in use
--------------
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
