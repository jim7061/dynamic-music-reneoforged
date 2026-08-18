package com.jrh.dynmus.context;

import net.minecraft.resources.ResourceLocation;

/**
 * Immutable view of the player's musical situation, rebuilt once per second by
 * {@link ContextEngine} (plus the cheap per-tick submersion counter).
 */
public record ContextSnapshot(
    ResourceLocation dimension,
    boolean inCave,
    CaveTier caveTier,
    boolean inPseudoMineshaft,
    double averageDarkness,
    TimeOfDay time,
    Weather weather,
    Temperature temperature,
    boolean submerged
) {
    public enum CaveTier {NONE, SHALLOW, MID, DEEP}

    public enum TimeOfDay {DAY, NIGHT}

    public enum Weather {CLEAR, RAIN, THUNDER}

    public enum Temperature {COLD, TEMPERATE, HOT}

    /** Stable string used to detect context changes for debug logging. */
    public String signature() {
        return dimension + "|" + caveTier + "|" + time + "|" + weather + "|" + temperature + "|" + (submerged ? "sub" : "dry");
    }
}
