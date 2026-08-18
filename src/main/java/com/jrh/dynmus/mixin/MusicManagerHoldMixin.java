package com.jrh.dynmus.mixin;

import com.jrh.dynmus.config.DynmusConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import javax.annotation.Nullable;

/**
 * #11 — keep music playing continuously through the main-menu → create-world → LOADING flow,
 * cutting only once the player is actually in the world.
 *
 * <p>The silence that used to appear "when you hit Create, all through loading, until in-game" was
 * NOT a screen-transition stop (every menu screen resolves to the same {@code Musics.MENU}, so
 * {@link MusicManager#tick()} never swaps music between them). It was the explicit world-entry cut:
 * {@code ClientPacketListener} calls {@link MusicManager#stopPlaying()} on login, which fires while
 * the {@link ReceivingLevelScreen} "Loading terrain" screen is up. The old version only guarded
 * {@code tick()} and, worse, stopped holding the moment {@code level != null} (which happens during
 * loading) — so it never covered the one place the cut actually occurred.
 *
 * <p>Now we hold while {@link #dynmus$shouldHold()} — enabled, music audible, and not yet in active
 * gameplay (no client player, or a loading screen is showing). That suppresses both the tick-time
 * replace AND the login {@code stopPlaying()}, so the current track survives creation and loading.
 * The instant real gameplay begins (player present, loading screen gone) we stop intervening; the
 * next {@code tick()} fires dynmus's normal {@code SelectMusicEvent} selection, which hands off to
 * in-world music. Also covers dimension-change loads (no silence across portals).
 */
@Mixin(MusicManager.class)
public abstract class MusicManagerHoldMixin {

    @Shadow @Nullable private SoundInstance currentMusic;

    /** True while the current track should be held unbroken (menus, world creation, any load). */
    private static boolean dynmus$shouldHold() {
        if (!DynmusConfig.get().settings.enabled) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        // Respect "music off": if the player's music volume is silent, never interfere.
        if (mc.options.getSoundSourceVolume(SoundSource.MUSIC) <= 0.0F) {
            return false;
        }
        // Hold in the menus/creation flow (no player yet) and on the world-loading screen. Release
        // once the player is truly in-world with no loading screen, so vanilla/dynmus take over.
        return mc.player == null || mc.screen instanceof ReceivingLevelScreen;
    }

    private boolean dynmus$holdingActiveTrack() {
        return dynmus$shouldHold()
                && this.currentMusic != null
                && Minecraft.getInstance().getSoundManager().isActive(this.currentMusic);
    }

    // Don't let the manager stop/replace the current track while holding — it just keeps playing.
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void dynmus$holdMusicThroughLoad(CallbackInfo ci) {
        if (dynmus$holdingActiveTrack()) {
            ci.cancel();
        }
    }

    // Suppress the explicit world-entry cut (login stopPlaying(), fired during the loading screen)
    // so the track survives loading and is handed off to in-world music only on real world entry.
    @Inject(method = "stopPlaying()V", at = @At("HEAD"), cancellable = true)
    private void dynmus$keepPlayingWhileLoading(CallbackInfo ci) {
        if (dynmus$holdingActiveTrack()) {
            ci.cancel();
        }
    }
}
