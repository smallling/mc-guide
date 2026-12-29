package io.github.smallling.mcguide.projects;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Separate from the survival profile. Never overwrite an unreadable or incompatible file. */
final class SiteBook {
    static final int SITES = 3;
    private static final Gson JSON = new Gson();
    private record Data(int version, Map<String, Progress> sites) {}
    private final Map<String, Progress> sites = new HashMap<>();
    private final Path path;
    private boolean unavailable;

    static Path file(Path config, UUID player, Path save, String dimension) {
        String identity = player + "\n" + save.toAbsolutePath().normalize() + "\n" + dimension;
        return config.resolve("mcguide-projects").resolve(
                UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)) + ".json");
    }

    SiteBook(Path path, List<Project> catalog) {
        this.path = path;
        if (path == null) return;
        try {
            if (!Files.exists(path)) return;
            if (Files.size(path) > 131072) throw new IOException("Large file");
            Data data = JSON.fromJson(Files.readString(path), Data.class);
            if (data.version != 1) throw new IOException("Unknown version");
            for (var project : catalog) for (int slot = 0; slot < SITES; slot++) {
                String key = key(project, slot);
                if (!data.sites.containsKey(key)) continue;
                var saved = data.sites.get(key);
                if (!saved.valid(project)) throw new IOException("Invalid record");
                sites.put(key, saved);
            }
            if (data.sites.size() != sites.size()) throw new IOException("Unknown project");
        } catch (IOException | RuntimeException failure) {
            unavailable = true;
        }
    }

    private String key(Project project, int slot) {
        if (slot < 0 || slot >= SITES) throw new IllegalArgumentException("Invalid site");
        return project.id() + "." + slot;
    }
    Progress get(Project project, int slot) { return sites.computeIfAbsent(key(project, slot), k -> new Progress()); }
    String status() { return unavailable ? "记录异常 · 仅本次有效" : path == null ? "仅本次连接" : "本地记录"; }

    void save() {
        if (path == null || unavailable) return;
        try {
            Files.createDirectories(path.getParent());
            Path temporary = Files.createTempFile(path.getParent(), "mcguide-projects-", ".tmp");
            try {
                Files.writeString(temporary, JSON.toJson(new Data(1, sites)) + "\n");
                try {
                    Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException failure) {
                    Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException | RuntimeException failure) {
            unavailable = true;
        }
    }
}
