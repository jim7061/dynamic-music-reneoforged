package com.jrh.dynmus.mixin;

import com.jrh.dynmus.config.DynmusConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Random;

/**
 * The original Dynamic Music pitch shift, ported from LudoCrypt's PositionedSoundInstanceMixin /
 * celeri's SimpleSoundInstanceMixin. forMusic is only called by MusicManager when a background
 * track starts, so this cannot affect any other sound. The farther the current day time is from
 * the configured anchor (default 18000, deep night), the more the track may be pitched down
 * (to -12 semitones); the original's random gate makes it a sometimes-effect near the anchor.
 * Replacing the instance here (not in PlaySoundEvent) keeps MusicManager.currentMusic pointing
 * at the instance actually playing.
 */
@Mixin(value = SimpleSoundInstance.class, priority = 80)
public class SimpleSoundInstancePitchMixin {
    @Inject(method = "forMusic", at = @At("RETURN"), cancellable = true)
    private static void dynmus$changePitch(SoundEvent music, CallbackInfoReturnable<SimpleSoundInstance> ci) {
        DynmusConfig.DynamicPitch config = DynmusConfig.get().settings.dynamicPitch;
        if (!config.activated) return;

        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;

        // Fixed per-dimension pitch (Luminal's The Beginning): the whole dimension plays music
        // slowed/pitched for atmosphere, independent of the time-of-day dynamic pitch below.
        if (config.fixedPitchDimension != null && !config.fixedPitchDimension.isEmpty()
            && client.level.dimension().location().toString().equals(config.fixedPitchDimension)) {
            float fixed = (float) config.fixedPitch;
            if (fixed != 1.0F) {
                ci.setReturnValue(new SimpleSoundInstance(music.getLocation(), SoundSource.MUSIC, 1.0F, fixed,
                    SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0.0D, 0.0D, 0.0D, true));
            }
            return;
        }

        Random random = new Random();
        double absTime = Math.abs(client.level.getDayTime() % 24000 - config.getAnchor());
        double delta = absTime * 0.0001832172957;
        double chance = Mth.lerp(delta, 1, 0);
        if (random.nextDouble() < chance) {
            double minPitch = Mth.lerp(delta, -12, 0);
            double maxPitch = Mth.lerp(random.nextDouble(), minPitch / 3, random.nextDouble() * -1);
            double note = Mth.lerp(random.nextDouble(), config.faster ? -minPitch : minPitch, config.faster ? -maxPitch : maxPitch);
            double newPitch = Math.pow(2.0D, note / 12.0D);
            ci.setReturnValue(new SimpleSoundInstance(music.getLocation(), SoundSource.MUSIC, 1.0F, (float) newPitch,
                SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0.0D, 0.0D, 0.0D, true));
        }
    }
}
