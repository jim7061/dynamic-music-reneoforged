package com.jrh.dynmus.compat;

import com.jrh.dynmus.DynamicMusicReneoforged;
import net.neoforged.fml.ModList;

/**
 * Delay mods (Constant Music, Music Delay Reducer) clamp MusicManager.nextSongDelay via
 * their own mixins. We deliberately never touch that field and hand vanilla standard-delay
 * Music records, so whichever mod is installed owns inter-track timing unchallenged.
 * This class only logs what was detected so the arrangement is visible in the log.
 */
public final class DelayModCompat {
    private DelayModCompat() {
    }

    public static void logDetection() {
        if (ModList.get().isLoaded("constantmusic")) {
            DynamicMusicReneoforged.LOGGER.info("Constant Music detected - it owns the music delay; we only answer track selection");
        }
        if (ModList.get().isLoaded("music_delay_reducer")) {
            DynamicMusicReneoforged.LOGGER.info("Music Delay Reducer detected - it owns the music delay; we only answer track selection");
        }
    }
}
