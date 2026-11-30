# Notices

## Ambient sounds

Since 1.7.1, four of the seven ambient sounds are short recorded loops shipped in
`app/src/main/res/raw/`. They were trimmed, resampled to 48 kHz, loudness-matched, made seamless
(the end is crossfaded into the start) and re-encoded as Ogg Vorbis for Flowstate.

| Sound | File in the app | Source | Author | Original file | Licence |
|---|---|---|---|---|---|
| Waves | `ambient_waves.ogg` | Pixabay | stereogenicstudio | "Beach 02" (`stereogenicstudio-beach-02-404144.mp3`) | Pixabay Content License |
| Café | `ambient_cafe.ogg` | Pixabay | mfcc | "Jazz restaurant cafe" (`mfcc-jazz-restaurant-cafe-616067.mp3`) | Pixabay Content License |
| Crickets | `ambient_crickets.ogg` | Pixabay | freesound_community | "Ambience night field cricket 01" (`freesound_community-ambience-night-field-cricket-01-7015.mp3`) | Pixabay Content License |
| Rain | `ambient_rain.ogg` | Mixkit | Mixkit | "Light rain loop" #2393 (`mixkit-light-rain-loop-2393.wav`) | Mixkit Sound Effects Free License |

- Pixabay Content License: https://pixabay.com/service/license-summary/
- Mixkit Sound Effects Free License: https://mixkit.co/license/#sfxFree

Both licences allow these sounds to be used inside an app, free and without attribution (credited
here anyway). They do **not** allow the audio to be redistributed on its own: the files in
`res/raw/` are part of Flowstate and must not be extracted and shared, sold or uploaded as
standalone sound files or sound packs.

The other three sounds (Library, Brown noise, Fireplace) are generated on the device at run time by
`app/src/main/java/com/flowstate/focus/service/ambient/AmbientSynth.kt` (original code in this
repository: noise generators, filters and randomly timed synthetic events) and use no third-party
audio.

## Fluent Emoji (group chat emoji)

Since 1.9.3, group chat draws emoji with Microsoft's **Fluent Emoji** 3D images
(https://github.com/microsoft/fluentui-emoji). The 3D PNGs were resized to 96 px (the eight emoji pings
also to 256 px) and re-encoded as WebP for Flowstate by `tools/fluent_emoji/build_assets.py`. They are
shipped in `app/src/main/assets/fluent3d/` and `app/src/main/assets/fluent3d_large/`; this licence is also
shipped inside the app as `assets/licenses/fluent-emoji-LICENSE.txt`.

```
MIT License

Copyright (c) Microsoft Corporation.

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE
```

## Code

Third-party code libraries are listed in `app/build.gradle.kts` and `gradle/libs.versions.toml` and keep
their own licences (mostly Apache 2.0).
