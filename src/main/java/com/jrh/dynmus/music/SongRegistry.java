package com.jrh.dynmus.music;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.jrh.dynmus.DynamicMusicReneoforged;
import com.jrh.dynmus.config.DynmusConfig;
import com.jrh.dynmus.pack.UserSongPack;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Merges built-in vanilla-track definitions with user entries from config/dynmus/music.json
 * into one candidate list. Also auto-registers any .ogg dropped into config/dynmus/songs/
 * that has no entry yet, so a plain file drop plays with zero JSON editing.
 */
public final class SongRegistry {
    private static final List<SongEntry> entries = new ArrayList<>();
    private static final Set<String> explicitDimensions = new HashSet<>();

    private SongRegistry() {
    }

    public static List<SongEntry> entries() {
        return entries;
    }

    /**
     * Dimension ids named explicitly by at least one loaded entry. A dimension with a
     * curated pool never borrows a fallback pool.
     */
    public static Set<String> explicitDimensions() {
        return explicitDimensions;
    }

    public static void load() {
        entries.clear();
        explicitDimensions.clear();
        DynmusConfig config = DynmusConfig.get();

        if (config.settings.builtinSongs) {
            entries.addAll(loadBuiltin());
        }

        autoRegisterDroppedSongs(config);

        for (SongEntry entry : config.songs) {
            if (resolve(entry)) entries.add(entry);
        }

        for (SongEntry entry : entries) {
            if (entry.hasExplicitDimension()) explicitDimensions.add(entry.contexts.dimension);
        }

        DynamicMusicReneoforged.LOGGER.info("Loaded {} song entries ({} from config/dynmus/music.json)",
            entries.size(), config.songs.size());
    }

    private static List<SongEntry> loadBuiltin() {
        try (InputStream in = SongRegistry.class.getResourceAsStream("/assets/dynmus/builtin_songs.json")) {
            if (in == null) {
                DynamicMusicReneoforged.LOGGER.error("builtin_songs.json missing from jar");
                return List.of();
            }
            Map<String, List<SongEntry>> parsed = new Gson().fromJson(
                new InputStreamReader(in, StandardCharsets.UTF_8),
                new TypeToken<Map<String, List<SongEntry>>>() {}.getType());
            List<SongEntry> list = parsed.getOrDefault("songs", List.of());
            List<SongEntry> resolved = new ArrayList<>();
            for (SongEntry entry : list) {
                if (resolve(entry)) resolved.add(entry);
            }
            return resolved;
        } catch (IOException e) {
            DynamicMusicReneoforged.LOGGER.error("Could not read builtin_songs.json", e);
            return List.of();
        }
    }

    /** Any .ogg in config/dynmus/songs/ without a config entry gets a default one appended. */
    private static void autoRegisterDroppedSongs(DynmusConfig config) {
        Path songsDir = DynmusConfig.songsDir();
        if (!Files.isDirectory(songsDir)) return;
        boolean added = false;
        try (Stream<Path> files = Files.list(songsDir)) {
            for (Path file : files.filter(f -> f.getFileName().toString().toLowerCase().endsWith(".ogg")).toList()) {
                String rel = "songs/" + file.getFileName();
                boolean known = config.songs.stream().anyMatch(s -> rel.equals(s.sound));
                if (!known) {
                    SongEntry entry = new SongEntry();
                    entry.sound = rel;
                    entry.contexts.dimension = "minecraft:overworld";
                    config.songs.add(entry);
                    added = true;
                    DynamicMusicReneoforged.LOGGER.info(
                        "New song file {} - added a default entry to music.json (plays as overworld music; edit its contexts to scope it)",
                        file.getFileName());
                }
            }
        } catch (IOException e) {
            DynamicMusicReneoforged.LOGGER.error("Could not scan config/dynmus/songs", e);
        }
        if (added) DynmusConfig.save();
    }

    /** Fills entry.resolvedSound; false (with a log line) drops the entry instead of crashing. */
    private static boolean resolve(SongEntry entry) {
        if (entry == null || entry.sound == null || entry.sound.isBlank()) {
            DynamicMusicReneoforged.LOGGER.warn("Skipping song entry without a \"sound\" value");
            return false;
        }
        if (entry.contexts == null) entry.contexts = new SongEntry.Contexts();
        if (entry.weight < 1) entry.weight = 1;

        if (entry.sound.toLowerCase().endsWith(".ogg")) {
            Path file = DynmusConfig.configDir().resolve(entry.sound.replace('\\', '/'));
            if (!Files.isRegularFile(file)) {
                DynamicMusicReneoforged.LOGGER.warn("Skipping song entry {}: file not found under config/dynmus", entry.sound);
                return false;
            }
            entry.resolvedSound = UserSongPack.soundEventIdFor(file.getFileName().toString());
            return true;
        }

        ResourceLocation id = ResourceLocation.tryParse(entry.sound);
        if (id == null) {
            DynamicMusicReneoforged.LOGGER.warn("Skipping song entry {}: not a valid sound event id or .ogg path", entry.sound);
            return false;
        }
        entry.resolvedSound = id;
        return true;
    }
}
