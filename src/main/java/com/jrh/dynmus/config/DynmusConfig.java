package com.jrh.dynmus.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.jrh.dynmus.DynamicMusicReneoforged;
import com.jrh.dynmus.music.SongEntry;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Hand-editable Gson config at config/dynmus/music.json plus the drop-in song folder
 * config/dynmus/songs/. No config screen by design.
 */
public class DynmusConfig {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public Settings settings = new Settings();
    public List<SongEntry> songs = new ArrayList<>();
    /**
     * Per-dimension rules keyed by dimension id ("modid:dim"). Layered on top of the
     * automatic behavior: blacklist a dimension entirely, pin its fallback pool, or
     * let dynmus override music the dimension supplies itself.
     */
    public Map<String, DimensionRules> dimensions = new LinkedHashMap<>();

    public static class DimensionRules {
        /** false = dynmus is fully inert in this dimension (vanilla/mod music untouched). */
        public boolean enabled = true;
        /**
         * Pool to reuse when no song entry explicitly names this dimension: a dimension id
         * whose entries should also play here ("minecraft:overworld", "minecraft:the_nether",
         * ...), "" for the automatic choice (nether-like dimensions get the nether pool,
         * end-like the end pool, everything else settings.defaultDimensionFallback), or
         * "none" to never borrow a pool.
         */
        public String fallback = "";
        /**
         * true = dynmus selection applies here even over music the dimension registers
         * itself (another mod's tracks or vanilla biome-specific music). Opt-in stomp.
         */
        public boolean overrideDimensionMusic = false;
    }

    public static class Settings {
        public boolean enabled = true;
        public boolean debugLog = false;
        /** When false, built-in vanilla-track pools are ignored and only user songs play. */
        public boolean builtinSongs = true;
        /**
         * Pool borrowed by dimensions that have no music of their own, no explicit song
         * entries, and no auto-detected nether/end character: a dimension id, or
         * "none" to leave such dimensions to vanilla's generic music.
         */
        public String defaultDimensionFallback = "minecraft:overworld";
        public DynamicPitch dynamicPitch = new DynamicPitch();
        public CaveDetection caveDetection = new CaveDetection();
        public MineshaftDetection mineshaftDetection = new MineshaftDetection();
        public CaveTiers caveTiers = new CaveTiers();
        public Submersion submersion = new Submersion();
        public TrackDelay trackDelay = new TrackDelay();
    }

    /**
     * Delay range baked into the Music records we hand vanilla (vanilla game-music defaults).
     * Delay mods (Constant Music, Music Delay Reducer) clamp on top of this and keep working.
     * replaceOnContextChange=true restarts music immediately when the context pool changes
     * (snappier, but interrupts tracks mid-play).
     */
    public static class TrackDelay {
        public int minTicks = 12000;
        public int maxTicks = 24000;
        public boolean replaceOnContextChange = false;
    }

    public static class DynamicPitch {
        public boolean activated = true;
        public int anchor = 18000;
        public boolean faster = false;
        /**
         * Dimension that always plays music at {@link #fixedPitch} regardless of time of day -
         * a fixed slowed/pitched atmosphere (Luminal's The Beginning). Empty to disable.
         */
        public String fixedPitchDimension = "deeperdarker:otherside";
        /** Pitch=speed multiplier applied in {@link #fixedPitchDimension}. &lt;1 = slower &amp; lower/eerie. */
        public double fixedPitch = 0.75;

        public int getAnchor() {
            return anchor % 24000;
        }
    }

    public static class CaveDetection {
        public int searchRange = 6;
        public double stonePercent = 0.6;
    }

    public static class MineshaftDetection {
        public int searchRange = 2;
        public double percent = 0.05;
    }

    public static class CaveTiers {
        public int shallowAboveY = 16;
        public int deepBelowY = -16;
    }

    public static class Submersion {
        public int ticksToSubmerge = 200;
        public int ticksToSurface = 100;
    }

    private static DynmusConfig instance = new DynmusConfig();

    public static DynmusConfig get() {
        return instance;
    }

    public static Path configDir() {
        return FMLPaths.CONFIGDIR.get().resolve(DynamicMusicReneoforged.MOD_ID);
    }

    public static Path configFile() {
        return configDir().resolve("music.json");
    }

    public static Path songsDir() {
        return configDir().resolve("songs");
    }

    public static void load() {
        try {
            Files.createDirectories(songsDir());
            Path readme = songsDir().resolve("README.txt");
            if (!Files.exists(readme)) {
                Files.writeString(readme, SONGS_README);
            }
            if (Files.exists(configFile())) {
                try {
                    instance = GSON.fromJson(Files.readString(configFile()), DynmusConfig.class);
                    if (instance == null) instance = new DynmusConfig();
                    if (instance.settings == null) instance.settings = new Settings();
                    if (instance.songs == null) instance.songs = new ArrayList<>();
                    if (instance.dimensions == null) instance.dimensions = new LinkedHashMap<>();
                } catch (JsonParseException e) {
                    // Never crash on a hand-edited file; keep it on disk untouched and run on defaults.
                    DynamicMusicReneoforged.LOGGER.error(
                        "config/dynmus/music.json is not valid JSON ({}). Using defaults this session; the file was left unchanged.",
                        e.getMessage());
                    instance = new DynmusConfig();
                    return;
                }
                save();
            } else {
                instance = new DynmusConfig();
                save();
            }
        } catch (IOException e) {
            DynamicMusicReneoforged.LOGGER.error("Could not read or create config/dynmus", e);
            instance = new DynmusConfig();
        }
    }

    public static void save() {
        try {
            Files.createDirectories(configDir());
            Files.writeString(configFile(), GSON.toJson(instance));
        } catch (IOException e) {
            DynamicMusicReneoforged.LOGGER.error("Could not save config/dynmus/music.json", e);
        }
    }

    private static final String SONGS_README = """
        Dynamic Music Reneoforged - custom songs
        ========================================

        Drop .ogg files (Ogg Vorbis) into this folder and restart the game. Each new file
        is auto-registered in config/dynmus/music.json with a default entry that plays as
        general overworld music. Edit that entry to control WHEN your song plays:

          "contexts": {
            "dimension":   "minecraft:overworld"  | "minecraft:the_end" | any dimension id | "any"
            "cave":        "any" | "none" | "cave" | "shallow" | "mid" | "deep"
            "time":        "any" | "day" | "night"
            "weather":     "any" | "clear" | "rain" | "thunder"
            "temperature": "any" | "cold" | "temperate" | "hot"
            "submerged":   true | false   (omit for: does not matter)
            "gamemode":    "any" | "survival" | "creative"
          },
          "weight": 1   (higher = plays more often when several songs match)

        Entries that name MORE specific conditions win over broader ones when both match.
        Songs play through Minecraft's normal music system, so the Music volume slider,
        jukebox suppression and music-delay mods all apply.

        Note: music a dimension supplies itself - another mod's tracks OR vanilla's
        biome-specific music (Nether/End/lush caves etc.) - is never overridden, except
        when your entry explicitly names that dimension id (or you set that dimension's
        "overrideDimensionMusic": true, see below).

        Modded dimensions work automatically: a dimension with no music of its own
        borrows a pool - nether-like dimensions borrow the Nether pool, end-like the End
        pool, everything else the pool set by settings.defaultDimensionFallback
        (default: overworld). Cave depth, time, weather etc. still apply there, so
        borrowed pools stay context-aware. Adding any entry that names the dimension
        replaces the borrowed pool entirely.

        Per-dimension rules in music.json:

          "dimensions": {
            "somemod:some_dimension": {
              "enabled": true,                 false = dynmus never touches this dimension
              "fallback": "",                  pool to borrow: "" = automatic,
                                               "none" = never borrow, or a dimension id
              "overrideDimensionMusic": false  true = dynmus songs may replace even music
                                               this dimension supplies itself
            }
          }
        """;
}
