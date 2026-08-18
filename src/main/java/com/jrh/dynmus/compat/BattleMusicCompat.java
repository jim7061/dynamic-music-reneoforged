package com.jrh.dynmus.compat;

import com.jrh.dynmus.DynamicMusicReneoforged;
import net.neoforged.fml.ModList;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;

/**
 * Soft integration with nekotune's Battle Music (mod id "battlemusic", the one on CurseForge
 * that plays per-boss combat tracks). Its jar is All Rights Reserved, so we neither compile
 * against nor bundle anything: its public static state is read via reflection only.
 *
 * BattleMusic.playing is the live BattleMusicInstance (an AbstractTickableSoundInstance) and
 * QUEUED_TO_PLAY holds mobs whose track is about to start. While either signals a fight, our
 * SelectMusicEvent listener selects silence; when the fight ends, ambient selection resumes
 * on the next MusicManager tick automatically. Any reflection failure (an incompatible future
 * Battle Music version) permanently disables the integration with a single log line.
 */
public final class BattleMusicCompat {
    private static boolean active = false;
    private static Field playingField;
    private static Field queuedField;
    private static Method isStoppedMethod;

    private BattleMusicCompat() {
    }

    public static void init() {
        if (!ModList.get().isLoaded("battlemusic")) return;
        try {
            Class<?> battleMusic = Class.forName("com.nekotune.battlemusic.BattleMusic");
            playingField = battleMusic.getField("playing");
            queuedField = battleMusic.getField("QUEUED_TO_PLAY");
            isStoppedMethod = Class.forName("com.nekotune.battlemusic.BattleMusicInstance").getMethod("isStopped");
            active = true;
            DynamicMusicReneoforged.LOGGER.info("Battle Music detected - ambient music will yield to combat tracks");
        } catch (ReflectiveOperationException e) {
            DynamicMusicReneoforged.LOGGER.warn(
                "Battle Music is present but its internals changed ({}); combat-music arbitration disabled - "
                    + "both mods still work, ambient music just won't pause during fights", e.toString());
            active = false;
        }
    }

    public static boolean isBattleMusicActive() {
        if (!active) return false;
        try {
            Object playing = playingField.get(null);
            if (playing != null && !(Boolean) isStoppedMethod.invoke(playing)) return true;
            Object queued = queuedField.get(null);
            return queued instanceof Collection<?> collection && !collection.isEmpty();
        } catch (ReflectiveOperationException | ClassCastException e) {
            DynamicMusicReneoforged.LOGGER.warn("Battle Music state read failed ({}); arbitration disabled", e.toString());
            active = false;
            return false;
        }
    }
}
