package io.github.smallling.mcguide;

import net.fabricmc.api.ClientModInitializer;

public final class McGuideClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        System.getLogger("mcguide").log(System.Logger.Level.INFO, "MC Guide initialized");
    }
}
