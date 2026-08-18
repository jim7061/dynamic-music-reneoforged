package com.jrh.dynmus.music;

import com.jrh.dynmus.DynamicMusicReneoforged;
import com.jrh.dynmus.compat.BattleMusicCompat;
import com.jrh.dynmus.config.DynmusConfig;
import com.jrh.dynmus.context.ContextEngine;
import com.jrh.dynmus.context.ContextSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.Musics;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;

import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * The single music-selection hook: answers NeoForge's SelectMusicEvent (fired from
 * MusicManager.tick before a track starts). We never touch MusicManager's delay field,
 * so delay mods (Constant Music, Music Delay Reducer) keep full ownership of timing.
 */
public final class MusicSelector {
    private static final Random RANDOM = new Random();
    private static final Map<ResourceLocation, SoundEvent> SOUND_CACHE = new HashMap<>();

    private static String lastLoggedSignature = null;
    private static ResourceLocation lastLoggedPlaying = null;

    private MusicSelector() {
    }

    public static void onSelectMusic(SelectMusicEvent event) {
        if (!DynmusConfig.get().settings.enabled) return;

        Minecraft minecraft = Minecraft.getInstance();
        // In menus (level == null) vanilla/FancyMenu own the music entirely.
        if (minecraft.level == null || minecraft.player == null) return;

        // Battle Music arbitration: while a fight track is live (or queued), stop ambient
        // music and select nothing. Normal selection resumes the tick the fight ends.
        if (BattleMusicCompat.isBattleMusicActive()) {
            event.setMusic(null);
            return;
        }

        Music original = event.getMusic();
        if (original == null) return; // someone earlier cancelled music on purpose; respect it

        ResourceLocation originalSound = original.getEvent().value().getLocation();

        ContextSnapshot snapshot = ContextEngine.snapshot();
        if (snapshot == null) return;

        String dimensionId = snapshot.dimension().toString();
        DynmusConfig.DimensionRules rules = DynmusConfig.get().dimensions.get(dimensionId);
        if (rules != null && !rules.enabled) return; // dimension blacklisted: fully inert

        // Compatibility rule: music the dimension supplies itself always wins - another
        // mod's tracks (non-minecraft namespace) AND vanilla's biome/dimension-specific
        // tracks (music.nether.*, music.overworld.*, music.end, ...). Only entries that
        // explicitly name that dimension may override it - explicit config is the opt-in.
        // Vanilla's three situational catch-alls (music.game / music.creative /
        // music.under_water) carry no dimension identity, so they stay fully replaceable.
        TrackClass trackClass;
        if (rules != null && rules.overrideDimensionMusic) {
            trackClass = TrackClass.GENERIC;
        } else if (!originalSound.getNamespace().equals("minecraft")) {
            trackClass = TrackClass.MOD_SUPPLIED;
        } else if (GENERIC_VANILLA_TRACKS.contains(originalSound.getPath())) {
            trackClass = TrackClass.GENERIC;
        } else {
            trackClass = TrackClass.VANILLA_SPECIFIC;
        }

        // Vanilla situations we never replace: credits, End boss fight (its track IS the
        // fight cue), and brief dips below water before the submersion threshold.
        if (original == Musics.CREDITS || original == Musics.END_BOSS) return;
        if (original == Musics.UNDER_WATER && !snapshot.submerged()) return;

        boolean creative = original == Musics.CREATIVE
            || (minecraft.player.getAbilities().instabuild && minecraft.player.mayFly());

        // Out-of-the-box modded dimensions: when a dimension supplies no music of its
        // own and no entry curates it, borrow another dimension's pool. All other
        // context axes still come from the live snapshot, so borrowed pools stay
        // context-aware.
        String aliasDim = null;
        if (trackClass == TrackClass.GENERIC
                && !VANILLA_DIMENSIONS.contains(dimensionId)
                && !SongRegistry.explicitDimensions().contains(dimensionId)) {
            aliasDim = resolveFallback(rules, minecraft);
        }

        List<SongEntry> best = new ArrayList<>();
        int bestSpecificity = -1;

        for (SongEntry entry : SongRegistry.entries()) {
            if (trackClass != TrackClass.GENERIC && !dimensionId.equals(entry.contexts.dimension)) continue;
            if (!entry.matches(snapshot, creative, aliasDim)) continue;
            int specificity = entry.specificity();
            if (specificity > bestSpecificity) {
                bestSpecificity = specificity;
                best.clear();
                best.add(entry);
            } else if (specificity == bestSpecificity) {
                best.add(entry);
            }
        }

        debugLog(snapshot, event.getPlayingMusic(), best.size(), trackClass, aliasDim);

        if (best.isEmpty()) return; // nothing matches: vanilla's (or another mod's) pick stands

        // Stability: while a track from the current pool is playing, keep selecting it -
        // otherwise per-tick re-rolls would (in replace mode) constantly restart music.
        // When it ends or the context pool changes, roll a fresh weighted pick.
        DynmusConfig.TrackDelay delay = DynmusConfig.get().settings.trackDelay;
        SoundInstance playing = event.getPlayingMusic();
        ResourceLocation selected = null;
        if (playing != null) {
            for (SongEntry entry : best) {
                if (entry.resolvedSound.equals(playing.getLocation())) {
                    selected = entry.resolvedSound;
                    break;
                }
            }
        }
        if (selected == null) selected = pickWeighted(best).resolvedSound;

        event.setMusic(new Music(Holder.direct(soundEvent(selected)),
            delay.minTicks, delay.maxTicks, delay.replaceOnContextChange));
    }

    /** How much dimension identity the track vanilla proposed carries. */
    private enum TrackClass {
        /** Another mod's track (non-minecraft namespace). */
        MOD_SUPPLIED,
        /** Vanilla biome/dimension-specific music (music.nether.*, music.overworld.*, music.end, ...). */
        VANILLA_SPECIFIC,
        /** Vanilla's dimensionless catch-alls; fully replaceable, wildcards and borrowed pools apply. */
        GENERIC
    }

    private static final Set<String> GENERIC_VANILLA_TRACKS =
        Set.of("music.game", "music.creative", "music.under_water");

    private static final Set<String> VANILLA_DIMENSIONS =
        Set.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end");

    /**
     * Which dimension's pool an unconfigured modded dimension borrows: the per-dimension
     * config choice if set, else nether/end pools for dimensions built on those dimension
     * types, else the global default. Null = borrow nothing.
     */
    private static String resolveFallback(DynmusConfig.DimensionRules rules, Minecraft minecraft) {
        String choice = rules != null ? rules.fallback : "";
        if (choice == null || choice.isBlank()) {
            DimensionType type = minecraft.level.dimensionType();
            ResourceLocation effects = type.effectsLocation();
            if (BuiltinDimensionTypes.NETHER_EFFECTS.equals(effects) || type.ultraWarm()) {
                return "minecraft:the_nether";
            }
            if (BuiltinDimensionTypes.END_EFFECTS.equals(effects)) {
                return "minecraft:the_end";
            }
            choice = DynmusConfig.get().settings.defaultDimensionFallback;
        }
        if (choice == null || choice.isBlank() || choice.equalsIgnoreCase("none")) return null;
        return choice;
    }

    private static SongEntry pickWeighted(List<SongEntry> pool) {
        int total = 0;
        for (SongEntry entry : pool) total += entry.weight;
        int roll = RANDOM.nextInt(total);
        for (SongEntry entry : pool) {
            roll -= entry.weight;
            if (roll < 0) return entry;
        }
        return pool.getLast();
    }

    private static SoundEvent soundEvent(ResourceLocation location) {
        return SOUND_CACHE.computeIfAbsent(location, SoundEvent::createVariableRangeEvent);
    }

    private static void debugLog(ContextSnapshot snapshot, SoundInstance playing, int poolSize,
                                 TrackClass trackClass, String aliasDim) {
        if (!DynmusConfig.get().settings.debugLog) return;
        String signature = snapshot.signature() + "|pool=" + poolSize + "|" + trackClass
            + (aliasDim != null ? "|borrowing=" + aliasDim : "");
        if (!signature.equals(lastLoggedSignature)) {
            lastLoggedSignature = signature;
            DynamicMusicReneoforged.LOGGER.info("[debug] context {}", signature);
        }
        ResourceLocation playingNow = playing != null ? playing.getLocation() : null;
        if (playingNow != null && !playingNow.equals(lastLoggedPlaying)) {
            DynamicMusicReneoforged.LOGGER.info("[debug] now playing {}", playingNow);
        }
        lastLoggedPlaying = playingNow;
    }
}
