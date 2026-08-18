package com.jrh.dynmus.pack;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.jrh.dynmus.DynamicMusicReneoforged;
import com.jrh.dynmus.config.DynmusConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * In-memory resource pack serving the player's config/dynmus/songs/*.ogg files under the
 * dynmus_user namespace: a generated sounds.json (one streamed sound event per file) plus
 * the ogg bytes streamed straight from the config folder. Nothing is copied.
 */
public class UserSongPack extends AbstractPackResources {
    public static final String NAMESPACE = "dynmus_user";
    /** 1.21.1 client resource-pack format. */
    public static final int PACK_FORMAT = 34;

    private final Map<String, Path> songs;
    private final byte[] soundsJson;

    public UserSongPack(PackLocationInfo location) {
        super(location);
        this.songs = scanSongs();
        this.soundsJson = generateSoundsJson(this.songs);
    }

    /** Maps a file name like "My Song.ogg" to its stable sound event id dynmus_user:my_song. */
    public static ResourceLocation soundEventIdFor(String fileName) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, sanitize(fileName));
    }

    private static String sanitize(String fileName) {
        String base = fileName.toLowerCase(Locale.ROOT);
        if (base.endsWith(".ogg")) base = base.substring(0, base.length() - 4);
        StringBuilder out = new StringBuilder(base.length());
        for (char c : base.toCharArray()) {
            out.append((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-' || c == '.' ? c : '_');
        }
        return out.toString();
    }

    public static Map<String, Path> scanSongs() {
        Map<String, Path> map = new LinkedHashMap<>();
        Path dir = DynmusConfig.songsDir();
        if (!Files.isDirectory(dir)) return map;
        try (Stream<Path> files = Files.list(dir)) {
            files.filter(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".ogg"))
                .sorted()
                .forEach(f -> {
                    String id = sanitize(f.getFileName().toString());
                    if (map.putIfAbsent(id, f) != null) {
                        DynamicMusicReneoforged.LOGGER.warn(
                            "Two song files in config/dynmus/songs map to the same id '{}'; ignoring {}", id, f.getFileName());
                    }
                });
        } catch (IOException e) {
            DynamicMusicReneoforged.LOGGER.error("Could not scan config/dynmus/songs", e);
        }
        return map;
    }

    private static byte[] generateSoundsJson(Map<String, Path> songs) {
        JsonObject root = new JsonObject();
        for (String id : songs.keySet()) {
            JsonObject event = new JsonObject();
            JsonArray sounds = new JsonArray();
            JsonObject sound = new JsonObject();
            sound.addProperty("name", NAMESPACE + ":" + id);
            sound.addProperty("stream", true);
            sounds.add(sound);
            event.add("sounds", sounds);
            root.add(id, event);
        }
        return root.toString().getBytes(StandardCharsets.UTF_8);
    }

    private byte[] packMcmeta() {
        return ("{\"pack\":{\"pack_format\":" + PACK_FORMAT
            + ",\"description\":\"Dynamic Music Reneoforged user songs (config/dynmus/songs)\"}}")
            .getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        if (path.length == 1 && path[0].equals("pack.mcmeta")) {
            return () -> new ByteArrayInputStream(packMcmeta());
        }
        return null;
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        if (type != PackType.CLIENT_RESOURCES || !location.getNamespace().equals(NAMESPACE)) return null;
        String path = location.getPath();
        if (path.equals("sounds.json")) {
            return () -> new ByteArrayInputStream(soundsJson);
        }
        if (path.startsWith("sounds/") && path.endsWith(".ogg")) {
            String id = path.substring("sounds/".length(), path.length() - 4);
            Path file = songs.get(id);
            if (file != null) {
                return () -> Files.newInputStream(file);
            }
        }
        return null;
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        if (type != PackType.CLIENT_RESOURCES || !namespace.equals(NAMESPACE)) return;
        for (String id : songs.keySet()) {
            String resourcePath = "sounds/" + id + ".ogg";
            if (resourcePath.startsWith(path)) {
                ResourceLocation location = ResourceLocation.fromNamespaceAndPath(NAMESPACE, resourcePath);
                output.accept(location, getResource(type, location));
            }
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES && !songs.isEmpty() ? Set.of(NAMESPACE) : Set.of();
    }

    @Override
    public void close() {
    }

    public boolean isEmpty() {
        return songs.isEmpty();
    }
}
