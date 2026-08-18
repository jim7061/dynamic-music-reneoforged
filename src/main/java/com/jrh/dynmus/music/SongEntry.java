package com.jrh.dynmus.music;

import com.jrh.dynmus.context.ContextSnapshot;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

/**
 * One selectable track: a sound plus the contexts it may play in. Built-in vanilla-track
 * definitions (assets/dynmus/builtin_songs.json) and user entries (config/dynmus/music.json)
 * share this exact schema and flow through the same selection engine.
 */
public class SongEntry {
    /**
     * Either a sound-event id ("dynmus:vanilla.deeper", or any registered sound event such as
     * "minecraft:music_disc.pigstep"), or a path relative to config/dynmus ending in .ogg
     * ("songs/my_song.ogg") for user files served by the runtime pack.
     */
    public String sound;
    public Contexts contexts = new Contexts();
    public int weight = 1;

    public static class Contexts {
        public String dimension = "any";
        public String cave = "any";
        public String time = "any";
        public String weather = "any";
        public String temperature = "any";
        public Boolean submerged = null;
        public String gamemode = "any";
    }

    public transient ResourceLocation resolvedSound;

    private static boolean isAny(String value) {
        return value == null || value.isEmpty() || value.equalsIgnoreCase("any");
    }

    /** Number of concrete (non-wildcard) conditions; more-specific entries beat broader ones. */
    public int specificity() {
        int n = 0;
        if (!isAny(contexts.dimension)) n++;
        if (!isAny(contexts.cave)) n++;
        if (!isAny(contexts.time)) n++;
        if (!isAny(contexts.weather)) n++;
        if (!isAny(contexts.temperature)) n++;
        if (contexts.submerged != null) n++;
        if (!isAny(contexts.gamemode)) n++;
        return n;
    }

    /** True when this entry names a concrete dimension id rather than a wildcard. */
    public boolean hasExplicitDimension() {
        return !isAny(contexts.dimension);
    }

    /**
     * @param aliasDimension a second dimension id whose entries should also match here
     *                       (borrowed-pool support for modded dimensions), or null
     */
    public boolean matches(ContextSnapshot snapshot, boolean creative, String aliasDimension) {
        Contexts c = contexts;

        if (!isAny(c.dimension)
                && !c.dimension.equals(snapshot.dimension().toString())
                && !c.dimension.equals(aliasDimension)) return false;

        if (!isAny(c.cave)) {
            boolean ok = switch (c.cave.toLowerCase(Locale.ROOT)) {
                case "none" -> !snapshot.inCave();
                case "cave" -> snapshot.inCave();
                case "shallow" -> snapshot.caveTier() == ContextSnapshot.CaveTier.SHALLOW;
                case "mid" -> snapshot.caveTier() == ContextSnapshot.CaveTier.MID;
                case "deep" -> snapshot.caveTier() == ContextSnapshot.CaveTier.DEEP;
                default -> true;
            };
            if (!ok) return false;
        }

        if (!isAny(c.time)) {
            boolean night = snapshot.time() == ContextSnapshot.TimeOfDay.NIGHT;
            if (c.time.equalsIgnoreCase("night") != night) return false;
        }

        if (!isAny(c.weather)) {
            boolean ok = switch (c.weather.toLowerCase(Locale.ROOT)) {
                case "clear" -> snapshot.weather() == ContextSnapshot.Weather.CLEAR;
                case "rain" -> snapshot.weather() == ContextSnapshot.Weather.RAIN;
                case "thunder" -> snapshot.weather() == ContextSnapshot.Weather.THUNDER;
                default -> true;
            };
            if (!ok) return false;
        }

        if (!isAny(c.temperature)) {
            boolean ok = switch (c.temperature.toLowerCase(Locale.ROOT)) {
                case "cold" -> snapshot.temperature() == ContextSnapshot.Temperature.COLD;
                case "hot" -> snapshot.temperature() == ContextSnapshot.Temperature.HOT;
                case "temperate" -> snapshot.temperature() == ContextSnapshot.Temperature.TEMPERATE;
                default -> true;
            };
            if (!ok) return false;
        }

        if (c.submerged != null && c.submerged != snapshot.submerged()) return false;

        if (!isAny(c.gamemode)) {
            if (c.gamemode.equalsIgnoreCase("creative") != creative) return false;
        }

        return true;
    }
}
