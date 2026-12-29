package io.github.smallling.mcguide;

import io.github.smallling.mcguide.client.GuideClient;
import net.fabricmc.api.ClientModInitializer;

public final class McGuideClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        new GuideClient().register();
        System.getLogger("mcguide").log(System.Logger.Level.INFO, "MC Guide initialized");
    }
}
