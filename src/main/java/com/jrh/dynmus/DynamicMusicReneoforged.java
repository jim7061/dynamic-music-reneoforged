package com.jrh.dynmus;

import com.jrh.dynmus.compat.BattleMusicCompat;
import com.jrh.dynmus.compat.DelayModCompat;
import com.jrh.dynmus.config.DynmusConfig;
import com.jrh.dynmus.context.ContextEngine;
import com.jrh.dynmus.music.MusicSelector;
import com.jrh.dynmus.music.SongRegistry;
import com.jrh.dynmus.pack.UserSongPackFinder;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(value = DynamicMusicReneoforged.MOD_ID, dist = Dist.CLIENT)
public class DynamicMusicReneoforged {
    public static final String MOD_ID = "dynmus";
    public static final Logger LOGGER = LoggerFactory.getLogger("Dynamic Music Reneoforged");

    public DynamicMusicReneoforged(IEventBus modBus) {
        DynmusConfig.load();
        SongRegistry.load();

        modBus.addListener(UserSongPackFinder::onAddPackFinders);

        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> ContextEngine.onClientTick());
        // LOW priority: run after other mods' listeners so anything they set is visible to us,
        // and our modded-music bail-out keeps their choice intact.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, MusicSelector::onSelectMusic);

        BattleMusicCompat.init();
        DelayModCompat.logDetection();
    }
}
