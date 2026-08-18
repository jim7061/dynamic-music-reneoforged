package com.jrh.dynmus.mixin;

import com.jrh.dynmus.context.ContextEngine;
import net.minecraft.client.resources.sounds.BiomeAmbientSoundsHandler;
import net.minecraft.world.level.biome.AmbientMoodSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

/**
 * Carried over from the original mod: in mineshaft-like caves the darker the surroundings,
 * the faster the cave-mood (ambience) meter fills. Optional polish - defaultRequire 0, so a
 * mapping change just disables it rather than crashing.
 */
@Mixin(BiomeAmbientSoundsHandler.class)
public class BiomeAmbientSoundsHandlerMoodMixin {
    @Shadow
    private float moodiness;

    @Shadow
    private Optional<AmbientMoodSettings> moodSettings = Optional.empty();

    @Inject(method = "tick", at = @At("HEAD"))
    private void dynmus$tick(CallbackInfo ci) {
        this.moodSettings.ifPresent(settings -> {
            if (ContextEngine.isInPseudoMineshaft()) {
                this.moodiness += (float) ((15 - ContextEngine.getAverageDarkness()) / (float) settings.getTickDelay());
            }
        });
    }
}
