# Dynamic Music Reneoforged

A NeoForge **1.21.1** fork of [LudoCrypt](https://github.com/LudoCrypt)'s [Dynamic Music](https://github.com/LudoCrypt/Dynamic-Music), continuing [celeri](https://github.com/c-leri)'s [Dynamic Music Updated](https://github.com/c-leri/Dynamic-Music) (1.20.x). Licensed **LGPL-3.0-only**, like the originals.

Background music that follows what you're actually doing — rebuilt on NeoForge's `SelectMusicEvent`, so it composes with other mods instead of fighting them.

## Features

- **Cave depth tiers** — shallow, mid and deep caves each have their own pool (tag-driven cave detection from the original, plus Y-level tiers; deep caves get the heavy tracks).
- **Hot / cold biomes** — desert and frozen biomes select climate-appropriate tracks (the original only pitch-hinted at this).
- **Weather layer** — rain and thunderstorms get distinct, moodier pools than clear weather.
- **Underwater submersion** — being genuinely underwater for a while (default 10 s) switches to the aquatic pool; a quick dip doesn't.
- **Day/night, creative, The Nether, The End** — day/night, creative and End pools carried over from the original, plus a Nether pool (all seven vanilla Nether tracks, no longer locked to one biome each).
- **Modded dimensions out of the box** — a dimension with no music of its own automatically borrows a pool: nether-like dimensions get the Nether pool, end-like the End pool, everything else the Overworld pool — with cave depth, time and weather still applying there. Dimensions that ship their own music are left alone. Per-dimension config can blacklist a dimension, pin its borrowed pool, or hand it a custom track lineup.
- **Dynamic pitch** — the original's signature effect: the further the time of day is from the configured anchor (default 18000, deep night), the more a starting track may drift down in pitch (up to −12 semitones). `faster: true` inverts it.
- **Vanilla music only** — this build ships zero audio; it re-pools Minecraft's own 60 tracks by context. LudoCrypt's custom End compositions from the original mod are **not** included.

## Custom songs

Drop `.ogg` (Ogg Vorbis) files into `config/dynmus/songs/` and restart — each file is auto-registered in `config/dynmus/music.json` as general overworld music. Then scope it by editing its entry:

```json
{
  "sound": "songs/my_deep_cave_theme.ogg",
  "contexts": {
    "dimension": "minecraft:overworld",
    "cave": "deep",
    "time": "night"
  },
  "weight": 3
}
```

Context fields (omit or `"any"` = doesn't matter): `dimension` (any dimension id), `cave` (`none`/`cave`/`shallow`/`mid`/`deep`), `time` (`day`/`night`), `weather` (`clear`/`rain`/`thunder`), `temperature` (`cold`/`temperate`/`hot`), `submerged` (true/false), `gamemode` (`survival`/`creative`). More-specific entries beat broader ones; `weight` breaks ties. `sound` can also be any registered sound event id (e.g. `"minecraft:music_disc.pigstep"`).

Custom and built-in tracks go through the exact same selection engine, and everything plays through Minecraft's normal music system — the Music volume slider, jukebox suppression and delay mods all apply. (Power users can alternatively ship songs as a normal resource pack — e.g. via Paxi's `config/paxi/resourcepacks/` — and reference the sound event ids from `music.json`.)

## Compatibility

Built additively — no `MusicManager` mixins, selection happens purely through NeoForge's `SelectMusicEvent`:

- **Dimension & biome mods (Aether, Twilight Forest, …):** music a dimension supplies itself is **never overridden** — another mod's tracks, or vanilla biome-specific music a modded dimension reuses, make this mod stand down there. The exceptions are explicit opt-ins: a config entry naming that dimension's id, or `"overrideDimensionMusic": true` in its `dimensions` block.
- **Battle Music** (nekotune): while a combat track is playing or queued, ambient selection yields (music stops); it resumes automatically when the fight ends. Detected via a soft dependency; nothing breaks if Battle Music is absent or changes internally.
- **Constant Music / Music Delay Reducer:** this mod never touches the music delay timer, so whichever delay mod you use owns timing unchallenged.
- **Everything else:** one narrowly-scoped mixin for the pitch effect (`SimpleSoundInstance.forMusic`, only ever called for background music) and one optional cosmetic mixin (cave-mood buildup). Both self-disable rather than crash if they can't apply.

## Config

`config/dynmus/music.json` — plain JSON, hand-editable, no in-game screen. `settings` covers master toggle, debug logging, built-in pool toggle, the default borrowed pool for unconfigured dimensions (`defaultDimensionFallback`), dynamic pitch (on/anchor/faster), cave & mineshaft detection ranges/thresholds, cave tier Y-boundaries, and submersion timing. Set `"debugLog": true` to see every context change and track pick in the log.

Per-dimension rules live in a `dimensions` map:

```json
"dimensions": {
  "somemod:some_dimension": {
    "enabled": true,
    "fallback": "",
    "overrideDimensionMusic": false
  }
}
```

`enabled: false` makes the mod fully inert in that dimension. `fallback` picks which dimension's pool it borrows when no entry names it (`""` = automatic, `"none"` = never borrow). `overrideDimensionMusic: true` lets your songs replace even music the dimension supplies itself. To give a dimension its own lineup, just add `songs` entries naming its id — that replaces any borrowed pool.

## Credits & license

- **LudoCrypt** — the original [Dynamic Music](https://github.com/LudoCrypt/Dynamic-Music): concept, detection approach and the dynamic-pitch system.
- **celeri (c-leri)** — [Dynamic Music Updated](https://github.com/c-leri/Dynamic-Music), the 1.20.x continuation this port is based on (tag-driven cave detection, Mojmap codebase).
- This fork: NeoForge 1.21.1 rewrite on `SelectMusicEvent`, cave tiers, weather/submersion contexts, data-driven song config, mod-compat layer.

LGPL-3.0-only. Full license text in `LICENSE`. This mod ships no audio assets; it references Mojang's own music files by resource path.
