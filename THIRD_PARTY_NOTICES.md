# Third-party materials

Chief Navigator's original source code, dialogue, documentation, gameplay
additions and original assets are licensed under the [MIT License](LICENSE).
This grant covers only rights held by the project's author and contributors.
It does not relicense third-party recordings, artwork, game assets or other
third-party material, including modified copies of those materials.

## Enemy-only Shroud Expansion Pack adaptation

The legacy Avici Dweller definitions adapt hulls, ship creators, combat AI
and systems from **Shroud Expansion Pack** by
**TIDAL and RoaringWriter**. TIDAL gave the project author permission to include
his custom Dwellers in Chief Navigator's endgame area on October 9, 2026.

Upstream: <https://github.com/TIDAL88/sep>, source revision
`e2bafc5a0bfceb86be46ab48a40463d284ca6f55` (version 0.9.6).
Adapted source is under `src/chiefnavigator/dwellers/`; associated hulls,
variants and systems use the `chief_navigator_avici_` prefix. These legacy
hulls now reference Starsector's Tendril, Eye and Maelstrom sprites.
Attribution and this permission notice must be retained. These upstream
materials are used with permission and are excluded from this project's MIT
grant; no repository-wide upstream license is asserted.

The port excludes SEP's questline, Entity, officers, Second in Command content,
weapons, rewards and recordings. It references existing Starsector assets and
uses vanilla weapons rather than copying those resources. Chief Navigator's
Avici population controller does not replace or suppress a separately installed
SEP's rules, classes, data or spawning.

## Sinni's nebula painting

`graphics/illustrations/chief_navigator_sinni_nebula_painting.jpg` is the
unaltered 1280 × 1280 JPEG rendition of **Spitzer and Hubble Create Colorful
Masterpiece**, used in the nebula vignette.

Image: NASA/JPL-Caltech; NASA/ESA, T. Megeath (University of Toledo),
M. Robberto (STScI).

Source: <https://science.nasa.gov/asset/hubble/spitzer-and-hubble-create-colorful-masterpiece/>

NASA's asset-page credit: NASA, ESA, T. Megeath (University of Toledo) and
M. Robberto (STScI). The full composite credit above is also displayed directly
below the artwork in the dialogue UI. This third-party image is excluded from
the project's MIT grant; retain its attribution and source when distributing.

## Sinni's stellar navigation illustrations

These astronomical illustrations are used in Sinni's black hole, neutron star,
white dwarf and main-sequence encounters. The first three originals and their
conversion notes are in
`graphics/source/sinni_stellar_vignettes_20261123`. They are excluded from the
project's MIT grant; retain their attribution, sources and licences when
distributing.

**Black hole** (`graphics/illustrations/chief_navigator_sinni_black_hole.png`)
"Black Hole with Accretion Disk Visualization" (2024)
Credit: NASA/JPL-Caltech/R. Hurt (IPAC)
Source: [svs.gsfc.nasa.gov/14619](https://svs.gsfc.nasa.gov/14619)
Usage: [NASA Image and Media Usage Guidelines](https://www.nasa.gov/nasa-brand-center/images-and-media/)

**Neutron star** (`graphics/illustrations/chief_navigator_sinni_neutron_star.png`)
"Artist's impression of merging neutron stars" (2017)
Credit: ESO/L. Calçada/M. Kornmesser
Source: [eso.org/public/images/eso1733a](https://www.eso.org/public/images/eso1733a/)
License: [Creative Commons Attribution 4.0 International (CC BY 4.0)](https://creativecommons.org/licenses/by/4.0/).
Changes: converted from WebP to PNG and resized to 777 × 512.

**White dwarf** (`graphics/illustrations/chief_navigator_sinni_white_dwarf.png`)
"Polluted White Dwarf (Artist's Concept)", PIA22084
Credit: NASA/JPL-Caltech
Source: [photojournal.jpl.nasa.gov/catalog/PIA22084](https://photojournal.jpl.nasa.gov/catalog/PIA22084)
Usage: [NASA Image and Media Usage Guidelines](https://www.nasa.gov/nasa-brand-center/images-and-media/)

**Main-sequence star** (`graphics/illustrations/chief_navigator_sinni_main_sequence.jpg`)
"Artist's impression of a Sun-like star" (a planet orbiting a solar-type star in Messier 67, ESO eso1402a)
Credit: ESO/L. Calçada
License: [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)
Source: [ESO eso1402a](http://www.eso.org/public/images/eso1402a/)
Changes: cropped to 8:5 and resized to 1600 x 1000. The original is `graphics/source/main_sequence_star_20261126/eso1402a_artist_impression_original.jpg`. The previous NASA SDO image is kept at `graphics/source/main_sequence_star_20261126/nasa_sdo_aia_previous_illustration_source.jpg`.

**Giant or massive star** (`graphics/illustrations/chief_navigator_sinni_red_supergiant.png` and `chief_navigator_sinni_blue_supergiant.png`)
"Artist's impression of the red supergiant star Antares" (ESO eso1726b)
Credit: ESO/M. Kornmesser
License: [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)
Source: [ESO eso1726b](https://www.eso.org/public/images/eso1726b/)
Changes: cropped to 8:5 and resized to 819 x 512. The blue copy, shown for blue giants and blue supergiants, is recolored to a single blue hue with reduced saturation. Built by `tools/build_sinni_giant_trinary_illustrations.py` from the supplied copy at `graphics/source/sinni_giant_trinary_20261130/red_sun_supplied.png`.

**Trinary star system** (`graphics/illustrations/chief_navigator_sinni_trinary.png`)
Artist's impression of the triple-star system TIC 470710327
Credit: Nora Eisner
Source: NASA / Planet Hunters TESS, [science.nasa.gov](https://science.nasa.gov/science-research/astrophysics/puzzling-triple-star-system-found-by-citizen-scientists-working-on-planet-hunters-tess/)
Changes: cropped to 8:5 (778 x 486). Built by `tools/build_sinni_giant_trinary_illustrations.py` from the supplied copy at `graphics/source/sinni_giant_trinary_20261130/trinary_supplied.png`.

## Muratani Avi portrait

`graphics/portraits/chief_navigator_muratani_avi_v2.png` (used since December 8, 2026) was supplied by the user as a 1024x1024 image; its original source is not recorded. The supplied file is kept at `graphics/source/muratani_avi_20261212/muratani_avi_supplied_1024_r2.webp` (the user's December 12 revision; the first version is in `graphics/source/muratani_avi_20261208`), and `tools/build_muratani_avi_portrait.py` flattens it onto black and downscales it to 512x512.

The earlier `graphics/portraits/chief_navigator_muratani_avi_v1.png`, no longer used, is derived from a portrait in **Interesting Portraits Pack** by Interestio:
[fractalsoftworks.com/forum/index.php?topic=17066.0](https://fractalsoftworks.com/forum/index.php?topic=17066.0).
The original 128x128 portrait is kept at `graphics/source/muratani_avi_20261204/original_mod_portrait.png`; the user edited it with GIMP into the 1024x1024 version beside it, which was downscaled to 512x512 for the game.
Permission (from the author's forum post): "I give permission for anybody to use these for their own mods. My only request is credit and a link back to this thread so people know where they came from."

## Superior chart sound effect

The Orion Knot Superior terminal uses [Loading Data and Bits / HQ Tech Sound FX](https://www.youtube.com/watch?v=DWwCeXYjPqM)
by [The Audio Horizon SFX](https://www.youtube.com/@TheAudioHorizonSFX).
The creator describes this recording as royalty-free with unrestricted use.
The recording is excluded from this project's MIT grant.

## Left Hand Sword firing sounds

The two Left Hand Sword shots come from qubodup's supplied recording
`162260__qubodup__railgun-extremely-loud-cannon.flac`. The mod splits the
recording into two mono WAV files and adjusts their levels. The recording
remains outside the project's MIT grant.

## Music

All music in `sounds/music/`, including runtime Ogg files, retained MP3s,
source variants and the PeriTune source archive, is third-party material and
is excluded from the project's MIT grant. Credits and recording links appear
in the [README](README.md#music-credits); additional source records are in
[Audio sources](sounds/chief_navigator/AUDIO_SOURCES.md).

| Recording | Credit | Terms recorded for this project |
| --- | --- | --- |
| Rising Up | Prod. Ryini Beats | Artist's stated noncommercial-use terms with production credit; retain the [recording link](https://www.youtube.com/watch?v=ZqttIDUBYlg). |
| Heart of Corruption | Music by Lappy | Artist retains copyright; the project does not grant a separate license to the recording. [Recording](https://www.youtube.com/watch?v=gBaNsd3Ycc8). |
| Watcher of the Cycle -Scene02- (NoVox) | Music by zippy | Supplied through the artist's official members-only download. Membership/download access is not a grant of MIT or unrestricted redistribution rights. [Recording](https://www.youtube.com/watch?v=R-4y_0oisEo). |
| KARMA intro and loop recordings | Music by zippy | Retained inactive source/runtime assets; artist identification comes from the supplied metadata. No MIT grant or additional redistribution permission is asserted. |
| My Gospel is Gunpowder, vocal and instrumental | Lappy and Autodidactic Studios; The Epoch House Choir; Christina R on the vocal recording | The [vocal release](https://www.newgrounds.com/audio/listen/1497762) lists [CC BY-NC-ND 3.0](https://creativecommons.org/licenses/by-nc-nd/3.0/). Keep attribution, noncommercial use and no-derivatives conditions. The [instrumental source](https://www.youtube.com/watch?v=skkZwYFoa-0) is separately identified; do not infer a broader license for other recordings. |
| Abyssal Rhapsody | Music by Lappy | Artist retains copyright; no blanket recording license is asserted. [Recording](https://www.youtube.com/watch?v=gW2_9Vz_aFI). |
| World Eclipse | Music by Lappy | Artist retains copyright; no blanket recording license is asserted. [Recording](https://www.youtube.com/watch?v=Ut41wj7buXo). |
| Lord of Ashes | Music by Lappy | Artist retains copyright. The artist's [Newgrounds release](https://www.newgrounds.com/audio/listen/1322109) lists CC BY-NC-ND terms; the mod's selected recording remains separately identified in the [README](README.md#music-credits). |
| The Savor of Tomorrow | Music by Lappy | Artist retains copyright; no blanket recording license is asserted. [Recording](https://www.youtube.com/watch?v=vLWEkvpPBDY). |
| Glistening Ripples | Music by PeriTune (Sei Mutsuki) | Released March 21, 2026, under [PeriTune's custom terms](https://peritune.com/about/), not CC BY 4.0. Those terms allow free, noncommercial game bundling when the system requires unencrypted audio; prohibit standalone redistribution/resale and Content ID registration. [Track page](https://peritune.com/blog/2026/03/21/glistening-ripples/). |

Music is streamed in Ogg Vorbis. Format conversion does not transfer ownership
or relicense a recording. Preserve the artists' credits and applicable terms
when redistributing the mod; obtain any additional permission needed for a
different use. A source link or credit alone is not a license grant.

## Starsector and other third-party assets

Starsector and its original code, music, hulls, weapons, portraits, sprites and
other assets belong to [Fractal Softworks](https://fractalsoftworks.com/) and
their respective creators. Chief Navigator references game-provided assets
and includes adaptations of game artwork/data; those underlying materials
remain outside the MIT grant. Avici's vanilla Shrouded Dweller music is
referenced from the installed game and is not copied into this repository.

Ithaca's seven upgrade item icons derive from Fractal Softworks' 32x32 Codex artwork in `starsector-core/graphics/icons/codex/`. Built-in ImageGen extracted their foregrounds onto transparent backgrounds; `tools/build_ithaca_codex_icons.ps1` prepares the saved cutouts as 96x96 item textures. Source selections and prompt constraints are recorded in `graphics/source/ithaca_codex_cutouts/README.md`. These game-derived icons remain outside the MIT grant.

Ithaca's teal mount covers adapt the vanilla low-tech turret and hardpoint
cover sprites, plus small low-tech, midline and high-tech turret covers.
See `docs/FOB_ITHACA_MOUNT_CAPS.md` for source paths and the
ImageGen enlargement/recolor prompts; the underlying artwork remains
Fractal Softworks material outside the MIT grant.

Ungaikyo's obsidian Overseer sprite is an ImageGen adaptation of the vanilla
`graphics/ships/threat/overseer.png`, with vanilla Fabricator artwork as a style
reference. Its underlying Starsector artwork
remains outside the MIT grant. See `docs/UNGAIKYO_OBSIDIAN_OVERSEER.md` for the
generated masters, final prompt and preparation workflow.

Ish's gold hull adapts Fractal Softworks' Facet sprite, `graphics/ships/omega/omega_destroyer1.png`.
The original artwork remains outside the MIT grant. The supplied sprite and crop
are documented in `graphics/source/ish/README.md`.

The game's license and applicable modding permissions continue to apply.
GraphicsLib, Combat Chatter, Console Commands and any other external libraries
retain their own licenses; importing their APIs does not relicense them.

Lightning and Poseidon fighter sprites use masked palette transfers of the
vanilla Thunder and Trident artwork, respectively. Their source hashes and
recolor provenance are recorded under `graphics/source/domaindessy_air_group_20261117`.
These game-derived sprites remain Fractal Softworks material outside the MIT grant.

The Rapid Dragon transport sprite (`graphics/ships/chief_navigator_rapid_dragon.png`)
is copied unchanged from the author's Knights Hospitallar mod, where it is
derived from the vanilla Buffalo; the underlying artwork remains Fractal
Softworks material outside the MIT grant.

The Country Home battlecarrier sprite (`graphics/ships/chief_navigator_country_home.png`)
is the author's original artwork and is covered by the project's MIT grant.

Country Home's swarm pieces (`graphics/fx/chief_navigator_country_home_fragments.png`)
are the vanilla Threat fragment sheet, mirrored and recolored by
`tools/build_threat_fragment_recolor.py`; sources and the other recolored
fragment art are under `graphics/source/threat_fragments_steel_20261210`.
These game-derived sprites remain Fractal Softworks material outside the MIT grant.

Country Home's built-in Command Swarm launcher sprite (`graphics/weapons/chief_navigator_country_home_driver.png`)
is a teal-shifted view of the vanilla `station_armour3b.png` station module, and the weapon reuses
the vanilla Seeker Fragment's missile definition and the vanilla Swarm Launcher's sound. These remain
Fractal Softworks material outside the MIT grant.

The original procedural effects generated by
`tools/generate_time_freeze_audio.ps1` and `tools/generate_budai_screech.ps1`
are covered by the project's MIT grant. Supplied recordings and assets whose
provenance or licensing is not recorded are not represented as MIT-licensed
original work. The supplied Budai screech MP3, its converted runtime WAV and
naval gun sound recordings are excluded from the MIT grant; this document
does not grant rights held by their original creators.
