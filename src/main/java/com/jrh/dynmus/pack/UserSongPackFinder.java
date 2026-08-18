package com.jrh.dynmus.pack;

import com.jrh.dynmus.DynamicMusicReneoforged;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.neoforge.event.AddPackFindersEvent;

import java.util.Optional;

/**
 * Registers the user-song pack as a hidden, always-active client resource pack. Runs at
 * PackRepository creation and on every resource reload (F3+T picks up new files without
 * a restart; the auto-generated music.json entry still needs the next launch).
 */
public final class UserSongPackFinder {
    private static final String PACK_ID = "dynmus_user_songs";

    private UserSongPackFinder() {
    }

    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;

        event.addRepositorySource(consumer -> {
            PackLocationInfo location = new PackLocationInfo(
                PACK_ID,
                Component.literal("Dynamic Music user songs"),
                PackSource.BUILT_IN,
                Optional.empty());

            UserSongPack packResources = new UserSongPack(location);
            if (packResources.isEmpty()) return;

            Pack pack = Pack.readMetaAndCreate(
                location,
                new Pack.ResourcesSupplier() {
                    @Override
                    public UserSongPack openPrimary(PackLocationInfo info) {
                        return packResources;
                    }

                    @Override
                    public UserSongPack openFull(PackLocationInfo info, Pack.Metadata metadata) {
                        return packResources;
                    }
                },
                PackType.CLIENT_RESOURCES,
                new PackSelectionConfig(true, Pack.Position.TOP, true));

            if (pack != null) {
                consumer.accept(pack);
                DynamicMusicReneoforged.LOGGER.info("Registered user song pack with {} track(s)", UserSongPack.scanSongs().size());
            }
        });
    }
}
