package io.github.smallling.mcguide.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.smallling.mcguide.guide.Goal;
import io.github.smallling.mcguide.guide.Profile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/** Writes only guidance preferences and milestones, outside the actual save. */
final class ProfileStore {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static final System.Logger LOGGER = System.getLogger("mcguide");
    private final Path file;
    private boolean writable;
    private long saved;

    static Path key(Path config, UUID player, Path world) {
        String id = player + "\n" + world.toAbsolutePath().normalize();
        return config.resolve("mcguide").resolve(UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8)) + ".json");
    }

    ProfileStore(Path file) {
        this.file = file;
        writable = file != null;
    }

    boolean persistent() { return writable; }

    void replace(Profile p) {
        saved = -1;
        save(p);
    }

    Profile load() {
        Profile p = new Profile();
        if (file == null || !Files.exists(file)) return p;
        try {
            if (Files.size(file) > 65536) throw new IOException("profile too large");
            JsonObject data = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (data.get("version").getAsInt() != 1) {
                writable = false;
                return p;
            }
            p.select(Goal.valueOf(data.get("goal").getAsString()));
            p.corner(Profile.Corner.valueOf(data.get("corner").getAsString()));
            p.alerts(data.get("alerts").getAsBoolean());
            p.silent(data.get("silent").getAsBoolean());
            p.spoilers(data.get("spoilers").getAsBoolean());
            for (var value : data.getAsJsonArray("marks")) p.mark(Profile.Mark.valueOf(value.getAsString()));
            saved = p.revision();
            return p;
        } catch (IOException | RuntimeException ex) {
            LOGGER.log(System.Logger.Level.WARNING, "Cannot read MC Guide profile. Preserving the original file.", ex);
            try {
                Files.copy(file, file.resolveSibling(file.getFileName() + ".bak-" + System.currentTimeMillis()));
            } catch (IOException | RuntimeException ignored) {
                writable = false;
            }
            return new Profile();
        }
    }

    void save(Profile p) {
        if (!writable || p.revision() == saved) return;
        JsonObject data = new JsonObject();
        data.addProperty("version", 1);
        data.addProperty("goal", p.goal().name());
        data.addProperty("corner", p.corner().name());
        data.addProperty("alerts", p.alerts());
        data.addProperty("silent", p.silent());
        data.addProperty("spoilers", p.spoilers());
        data.add("marks", JSON.toJsonTree(p.marks()));
        try {
            Files.createDirectories(file.getParent());
            Path staging = Files.createTempFile(file.getParent(), "mc-guide-", ".tmp");
            try {
                Files.writeString(staging, JSON.toJson(data) + "\n");
                try {
                    Files.move(staging, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(staging, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(staging);
            }
            saved = p.revision();
        } catch (IOException | RuntimeException ex) {
            writable = false;
            LOGGER.log(System.Logger.Level.WARNING, "MC Guide switched to session-only storage.", ex);
        }
    }
}
