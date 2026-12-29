package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.guide.GuideSession;
import io.github.smallling.mcguide.guide.GuideOverlay;
import io.github.smallling.mcguide.guide.HintSlot;
import io.github.smallling.mcguide.guide.Profile;
import io.github.smallling.mcguide.guide.Safety;
import io.github.smallling.mcguide.guide.Step;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.AbstractFurnaceScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.screen.AbstractFurnaceScreenHandler;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;

public final class GuideClient {
    private static GuideClient instance;

    /** Current recommendation. Only access these methods on the client thread. */
    public static Step currentHint() {
        return instance == null || !instance.enabled || instance.session == null
                ? null : instance.slot.visible(instance.session);
    }

    public static boolean isDetailsKey(int code, int scanCode) {
        return instance != null && instance.key.matchesKey(code, scanCode);
    }

    /** May also be called from a paused screen following an explicit player action. */
    public static boolean track(GuideOverlay overlay) {
        return instance != null && instance.slot.attach(overlay, instance.session);
    }

    public static void stop(GuideOverlay overlay) {
        if (instance != null && instance.slot.owns(overlay)) instance.slot.detach();
    }

    /** Optional world rendering has the same visibility restrictions as the HUD. */
    public static boolean showing(GuideOverlay overlay) {
        if (instance == null || !instance.enabled || !instance.slot.owns(overlay)
                || instance.session == null || !instance.slot.active(instance.session)) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.currentScreen == null && !mc.options.hudHidden && mc.player == instance.player
                && mc.player != null && mc.player.isAlive();
    }

    private final HintSlot slot = new HintSlot();
    private final KeyBinding key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.mcguide.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.mcguide"));
    private GuideSession session;
    private ProfileStore store;
    private ClientObservation reader;
    private ClientPlayerEntity player;
    private BlockPos stationAnchor;
    private int age, stableTicks;
    private boolean enabled;
    private int previousScreenId = -1;

    public void register() {
        instance = this;
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> disconnect());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> disconnect());
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) -> {
            if (session != null) session.changeDimension();
            invalidate();
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> disconnect());
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        HudRenderCallback.EVENT.register((ctx, delta) -> render(ctx, MinecraftClient.getInstance(), false));
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof AbstractFurnaceScreen<?>) {
                ScreenEvents.afterRender(screen).register((s, ctx, mouseX, mouseY, delta) -> render(ctx, client, true));
            }
        });
    }

    private void invalidate() {
        slot.detach();
        enabled = false;
        player = null;
        reader = new ClientObservation();
        stationAnchor = null;
        previousScreenId = -1;
        age = stableTicks = 0;
    }

    private void disconnect() {
        if (session != null) store.save(session.profile());
        session = null;
        store = null;
        invalidate();
    }

    private void connect(MinecraftClient mc) {
        // An address alone cannot distinguish two sub-worlds on a multiplayer network.
        Path path = mc.isIntegratedServerRunning() && mc.getServer() != null ?
                ProfileStore.key(FabricLoader.getInstance().getConfigDir(), player.getUuid(),
                        mc.getServer().getSavePath(WorldSavePath.ROOT)) : null;
        store = new ProfileStore(path);
        session = new GuideSession(store.load());
        reader = new ClientObservation();
    }

    private void reset() {
        if (session == null) return;
        Profile p = new Profile();
        session = new GuideSession(p);
        store.replace(p);
        invalidate();
    }

    private void tick(MinecraftClient mc) {
        boolean open = false;
        while (key.wasPressed()) open = true;
        enabled = false;
        if (mc.player == null || mc.world == null || mc.interactionManager == null
                || mc.interactionManager.getCurrentGameMode() != GameMode.SURVIVAL) {
            slot.detach();
            return;
        }
        if (mc.player != player) {
            player = mc.player;
            age = stableTicks = 0;
            if (session == null) connect(mc);
        }
        if (!player.isAlive()) {
            session.die();
            age = 0;
            return;
        }
        if (mc.isPaused()) return;
        session.tick(new Safety.Vitals(player.getHealth(), player.getMaxHealth(), player.getAir(),
                player.getMaxAir(), player.isSubmergedInWater(), player.isOnFire()));
        boolean stable = player.currentScreenHandler.getCursorStack().isEmpty();
        stableTicks = stable ? stableTicks + 1 : 0;
        if (stationAnchor != null && !stationAnchor.isWithinDistance(player.getBlockPos(), 5)) {
            session.leaveArea();
            stationAnchor = null;
        }
        int id = player.currentScreenHandler.syncId;
        boolean changed = id != previousScreenId;
        previousScreenId = id;
        ++age;
        // Don't treat transient cursor transfers or the login gap as an empty inventory.
        boolean furnace = player.currentScreenHandler instanceof AbstractFurnaceScreenHandler;
        boolean blocked = mc.currentScreen instanceof HandledScreen<?> && !furnace;
        if (age >= 10 && stableTicks >= 2 && !blocked &&
                (session.state() == null || changed || age % (furnace ? 2 : 10) == 0 || open)) {
            var state = reader.read(mc);
            if (mc.getNetworkHandler() != null)
                Advancements.observe(mc.getNetworkHandler().getAdvancementHandler(), session.profile());
            session.update(state, player.getLastDeathPos().map(GuideClient::describe));
            slot.refresh(session);
            if (stationAnchor == null) stationAnchor = player.getBlockPos();
        }
        enabled = session.state() != null;
        if (age % 100 == 0) store.save(session.profile());
        if (open && enabled && mc.currentScreen == null && !slot.open(session)) {
            mc.setScreen(new GuideScreen(session, key, store.persistent(), this::reset));
        }
    }

    private static String describe(GlobalPos global) {
        var pos = global.pos();
        String dim = global.dimension().equals(World.OVERWORLD) ? "主世界" :
                global.dimension().equals(World.NETHER) ? "下界" :
                global.dimension().equals(World.END) ? "末地" : global.dimension().getValue().toString();
        return "上次死亡在" + dim + " " + pos.toShortString();
    }

    private void render(DrawContext ctx, MinecraftClient mc, boolean furnace) {
        if (!enabled || session == null || mc.player == null || mc.options.hudHidden
                || !mc.player.isAlive() || mc.player != player) return;
        if (!furnace && mc.currentScreen != null) return;
        Step step = slot.visible(session);
        if (step == null) return;
        if (furnace && (session.state().furnace() == null || !step.id().startsWith("iron.")
                && !step.id().startsWith("fuel") && step.tone() != Step.Tone.ALERT)) return;
        GuideUi.hud(ctx, mc, session, step, key.getBoundKeyLocalizedText().getString(), furnace,
                !slot.active(session) && session.idle());
    }
}
