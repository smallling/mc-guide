package io.github.smallling.mcguide.client;

import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/** Late binding keeps the core-only smoke classpath free of all optional add-ons. */
public interface PlanHook {
    void build(ServerWorld world, String id, BlockPos origin);

    static Object load(String name) {
        try {
            return Class.forName("io.github.smallling.mcguide.projects." + name).getConstructor().newInstance();
        } catch (ReflectiveOperationException missing) {
            throw new IllegalStateException("Run the test with -PguideAddons", missing);
        }
    }

    static PlanHook farms() {
        return Boolean.getBoolean("mcguide.planFixtures") ? (PlanHook) load("PlanFixture") : null;
    }
}
