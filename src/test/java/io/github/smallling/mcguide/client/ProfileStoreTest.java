package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.guide.Goal;
import io.github.smallling.mcguide.guide.Profile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ProfileStoreTest {
    @TempDir Path root;

    @Test void localProfilesAreIsolatedAndContainNoCoordinatesOrSaveName() throws Exception {
        var player = UUID.randomUUID();
        Path one = ProfileStore.key(root, player, root.resolve("MyWorld"));
        Path two = ProfileStore.key(root, player, root.resolve("MyWorld2"));
        Path guest = ProfileStore.key(root, UUID.randomUUID(), root.resolve("MyWorld"));
        ProfileStore store = new ProfileStore(one);
        Profile original = store.load();
        original.mark(Profile.Mark.NETHER);
        original.silent(true);
        original.spoilers(false);
        original.alerts(false);
        original.corner(Profile.Corner.BOTTOM_LEFT);
        original.select(Goal.SHIELD);
        store.save(original);
        Profile restored = new ProfileStore(one).load();
        assertTrue(restored.knows(Profile.Mark.NETHER));
        assertTrue(restored.silent());
        assertFalse(restored.alerts());
        assertFalse(restored.spoilers());
        assertEquals(Profile.Corner.BOTTOM_LEFT, restored.corner());
        assertEquals(Goal.SHIELD, restored.goal());
        assertFalse(new ProfileStore(two).load().silent());
        assertFalse(new ProfileStore(guest).load().silent());
        String data = Files.readString(one);
        assertFalse(data.contains(player.toString()));
        assertFalse(data.contains("MyWorld"));
        assertFalse(data.contains("position"));
        store.replace(new Profile());
        assertEquals(Goal.AUTO, new ProfileStore(one).load().goal());
        assertTrue(new ProfileStore(one).load().marks().isEmpty());
    }

    @Test void malformedProfileIsBackedUpAndNewerVersionsLeftAlone() throws Exception {
        Path file = root.resolve("profile.json");
        Files.writeString(file, "not-json");
        ProfileStore store = new ProfileStore(file);
        assertEquals(Goal.AUTO, store.load().goal());
        try (var children = Files.list(root)) {
            assertEquals(1, children.filter(f -> f.getFileName().toString().startsWith("profile.json.bak-")).count());
        }
        Files.writeString(file, "{\"version\":2}");
        store = new ProfileStore(file);
        Profile temp = store.load();
        temp.silent(true);
        store.save(temp);
        assertFalse(store.persistent());
        assertEquals("{\"version\":2}", Files.readString(file));
    }

    @Test void multiplayerSessionOnly() {
        var store = new ProfileStore(null);
        Profile p = store.load();
        p.select(Goal.FARM);
        store.save(p);
        assertFalse(store.persistent());
        assertEquals(Goal.AUTO, store.load().goal());
    }
}
