package com.jrh.dynmus.context;

import com.jrh.dynmus.DynamicMusicReneoforged;
import com.jrh.dynmus.config.DynmusConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LayerLightEventListener;

import java.util.stream.IntStream;

/**
 * Ported from Dynamic Music Updated's DynamicMusic.tick (net.celeri.dynmus), extended with
 * Y-based cave tiers, weather, temperature bands and a submersion counter. The block scan
 * runs every 20 client ticks; only trivial counters run per tick.
 */
public final class ContextEngine {
    private static final TagKey<Block> CAVE_BLOCKS =
        TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(DynamicMusicReneoforged.MOD_ID, "cave_blocks"));
    private static final TagKey<Block> MINESHAFT_BLOCKS =
        TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(DynamicMusicReneoforged.MOD_ID, "mineshaft_blocks"));

    /**
     * Our dynmus:cave_blocks / mineshaft_blocks tags ship as mod data, which a server
     * without this (client-side) mod never syncs - the tags come back empty on such
     * servers. These vanilla-tag approximations keep cave detection working there.
     */
    private static boolean caveBlockFallback(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD)
            || state.is(BlockTags.STONE_BRICKS)
            || state.is(BlockTags.COAL_ORES) || state.is(BlockTags.IRON_ORES) || state.is(BlockTags.COPPER_ORES)
            || state.is(BlockTags.GOLD_ORES) || state.is(BlockTags.REDSTONE_ORES) || state.is(BlockTags.LAPIS_ORES)
            || state.is(BlockTags.DIAMOND_ORES) || state.is(BlockTags.EMERALD_ORES)
            || state.is(Blocks.SCULK) || state.is(Blocks.AMETHYST_BLOCK) || state.is(Blocks.CALCITE)
            || state.is(Blocks.MOSS_BLOCK) || state.is(Blocks.CLAY) || state.is(Blocks.GLOW_LICHEN);
    }

    private static boolean mineshaftBlockFallback(BlockState state) {
        return state.is(BlockTags.PLANKS) || state.is(BlockTags.WOODEN_FENCES)
            || state.is(Blocks.RAIL) || state.is(Blocks.COBWEB) || state.is(Blocks.CHEST);
    }

    private static boolean tagsAvailable() {
        return BuiltInRegistries.BLOCK.getTag(CAVE_BLOCKS).map(named -> named.size() > 0).orElse(false);
    }

    private static int tickCounter = 0;
    private static int wetTicks = 0;
    private static int dryTicks = 0;
    private static boolean submerged = false;

    private static volatile ContextSnapshot snapshot = null;

    private ContextEngine() {
    }

    public static ContextSnapshot snapshot() {
        return snapshot;
    }

    public static boolean isInPseudoMineshaft() {
        ContextSnapshot s = snapshot;
        return s != null && s.inPseudoMineshaft();
    }

    public static double getAverageDarkness() {
        ContextSnapshot s = snapshot;
        return s != null ? s.averageDarkness() : 15;
    }

    public static void onClientTick() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        LocalPlayer player = minecraft.player;
        if (level == null || player == null) {
            snapshot = null;
            tickCounter = 0;
            wetTicks = 0;
            dryTicks = 0;
            submerged = false;
            return;
        }

        DynmusConfig.Settings settings = DynmusConfig.get().settings;

        // Submersion counter: distinguishes "actually been underwater a while" from a quick dip.
        if (player.isUnderWater()) {
            dryTicks = 0;
            if (++wetTicks >= settings.submersion.ticksToSubmerge) submerged = true;
        } else {
            wetTicks = 0;
            if (++dryTicks >= settings.submersion.ticksToSurface) submerged = false;
        }

        if (++tickCounter < 20 && snapshot != null) return;
        tickCounter = 0;
        snapshot = compute(level, player, settings);
    }

    private static ContextSnapshot compute(ClientLevel level, LocalPlayer player, DynmusConfig.Settings settings) {
        BlockPos pos = player.blockPosition();

        boolean inCave = false;
        boolean inPseudoMineshaft = false;
        double averageDarkness = 15;

        LayerLightEventListener blockLightListener = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
        int caveSearchRange = settings.caveDetection.searchRange;
        int mineshaftSearchRange = settings.mineshaftDetection.searchRange;
        int searchRange = Math.max(caveSearchRange, mineshaftSearchRange);

        boolean useTags = tagsAvailable();

        if (searchRange >= 1) {
            int airBlocks = 0;
            int lightSum = 0;
            int caveAllSolidBlocks = 0;
            int caveBlocks = 0;
            int mineshaftAllSolidBlocks = 0;
            int mineshaftBlocks = 0;

            for (int x = -searchRange; x < searchRange; x++) {
                for (int y = -searchRange; y < searchRange; y++) {
                    for (int z = -searchRange; z < searchRange; z++) {
                        BlockPos offsetPos = pos.offset(x, y, z);
                        BlockState blockState = level.getBlockState(offsetPos);

                        if (blockState.isAir()) {
                            airBlocks++;
                            lightSum += blockLightListener.getLightValue(offsetPos);
                        } else if (!blockState.is(Blocks.LAVA) && !blockState.is(Blocks.WATER)) {
                            int biggestCoordinate = IntStream.of(x, y, z).max().getAsInt();
                            int smallestCoordinate = IntStream.of(x, y, z).min().getAsInt();

                            if (smallestCoordinate > -caveSearchRange && biggestCoordinate < caveSearchRange) {
                                caveAllSolidBlocks++;
                                if (useTags ? blockState.is(CAVE_BLOCKS) : caveBlockFallback(blockState)) caveBlocks++;
                            }
                            if (smallestCoordinate > -mineshaftSearchRange && biggestCoordinate < mineshaftSearchRange) {
                                mineshaftAllSolidBlocks++;
                                if (useTags ? blockState.is(MINESHAFT_BLOCKS) : mineshaftBlockFallback(blockState)) mineshaftBlocks++;
                            }
                        }
                    }
                }
            }

            inCave = !level.canSeeSky(pos)
                && caveAllSolidBlocks > 0
                && settings.caveDetection.stonePercent <= (double) caveBlocks / caveAllSolidBlocks;
            inPseudoMineshaft = inCave
                && mineshaftAllSolidBlocks > 0
                && settings.mineshaftDetection.percent <= (double) mineshaftBlocks / mineshaftAllSolidBlocks;
            if (airBlocks > 0) averageDarkness = (double) lightSum / airBlocks;
        }

        ContextSnapshot.CaveTier tier = ContextSnapshot.CaveTier.NONE;
        if (inCave) {
            int y = pos.getY();
            if (y >= settings.caveTiers.shallowAboveY) tier = ContextSnapshot.CaveTier.SHALLOW;
            else if (y < settings.caveTiers.deepBelowY) tier = ContextSnapshot.CaveTier.DEEP;
            else tier = ContextSnapshot.CaveTier.MID;
        }

        long dayTime = level.dayTime() % 24000;
        ContextSnapshot.TimeOfDay time = (dayTime >= 12000 && dayTime < 23000)
            ? ContextSnapshot.TimeOfDay.NIGHT : ContextSnapshot.TimeOfDay.DAY;

        ContextSnapshot.Weather weather = level.isThundering() ? ContextSnapshot.Weather.THUNDER
            : level.isRaining() ? ContextSnapshot.Weather.RAIN : ContextSnapshot.Weather.CLEAR;

        float biomeTemp = level.getBiome(pos).value().getBaseTemperature();
        ContextSnapshot.Temperature temperature = biomeTemp < 0.15F ? ContextSnapshot.Temperature.COLD
            : biomeTemp > 0.95F ? ContextSnapshot.Temperature.HOT : ContextSnapshot.Temperature.TEMPERATE;

        return new ContextSnapshot(
            level.dimension().location(),
            inCave, tier, inPseudoMineshaft, averageDarkness,
            time, weather, temperature, submerged
        );
    }
}
