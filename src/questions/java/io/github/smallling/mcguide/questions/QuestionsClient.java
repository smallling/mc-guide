package io.github.smallling.mcguide.questions;

import io.github.smallling.mcguide.client.GuideClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.world.GameMode;
import org.lwjgl.glfw.GLFW;

/** A single, optional key binding. No background model, credentials prompt or automatic requests. */
public final class QuestionsClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        var key = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.mcguide_questions.open",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_U, "category.mcguide"));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            boolean open = false;
            while (key.wasPressed()) open = true;
            if (open && mc.currentScreen == null && mc.world != null && mc.player != null
                    && mc.player.isAlive() && mc.interactionManager != null
                    && mc.interactionManager.getCurrentGameMode() == GameMode.SURVIVAL)
                mc.setScreen(new QuestionScreen(ModelConfig.read(System.getenv()), GuideClient.currentHint()));
        });
    }
}
