# Changelog

## 1.21.1-1.0.0

First public release.

Dynamic Music Reneoforged is a NeoForge 1.21.1 continuation of LudoCrypt's
**Dynamic Music**, by way of celeri's **Dynamic Music Updated** (1.20.x). It was
rebuilt from the ground up on NeoForge's `SelectMusicEvent` so that it re-pools
Minecraft's own music by what you're actually doing, while composing with other
mods instead of fighting them. It ships no audio of its own.

### Context-aware music

- **Cave depth tiers** — shallow, mid, and deep caves each draw from their own
  pool (tag-driven cave detection plus Y-level tiers; deep caves get the heaviest
  tracks).
- **Hot / cold biomes** — desert and frozen biomes select climate-appropriate
  music.
- **Weather** — rain and thunderstorms get their own moodier pools.
- **Underwater** — staying genuinely submerged (default ~10 s) switches to the
  aquatic pool; a quick dip doesn't.
- **Day / night, creative, The Nether, The End** — each has its own pool. The
  Nether pool uses all seven vanilla Nether tracks, freed from being locked to one
  biome each.
- **Dynamic pitch** — the original's signature effect: the further the time of day
  is from a configurable anchor, the more a starting track may drift downward in
  pitch.

### Works with modded dimensions out of the box

- A dimension that ships **no music of its own** automatically borrows a pool:
  nether-like dimensions (by dimension type) borrow the Nether pool, end-like
  dimensions the End pool, and everything else the Overworld pool — with cave
  depth, time, and weather still applied, so borrowed pools stay context-aware.
- A dimension that **supplies its own music** — another mod's tracks, or vanilla's
  biome-specific music that a modded dimension reuses — is left completely alone
  unless you opt in.
- **Per-dimension config**: blacklist a dimension entirely, pin which pool it
  borrows, allow your songs to override music the dimension supplies itself, or
  give a dimension its own custom track lineup — all in the hand-editable
  `config/dynmus/music.json`.

### Custom songs and config

- Drop `.ogg` files into `config/dynmus/songs/` and they're auto-registered; scope
  each by editing its context block in `music.json`.
- Plain-JSON config, hand-editable, resilient to bad edits (invalid JSON runs on
  defaults and is left on disk untouched rather than crashing).

### Compatibility

- Built additively — no `MusicManager` mixins for selection; everything happens
  through NeoForge's `SelectMusicEvent`.
- Yields to **Battle Music** while a combat track is playing.
- Never touches the music delay timer, so **Constant Music** / **Music Delay
  Reducer** own timing unchallenged.
- Music supplied by other dimension/biome/music mods is never overridden without
  an explicit opt-in.

LGPL-3.0-only, preserving the license of the upstream mods this one continues.
