package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.guide.GuideSession;
import io.github.smallling.mcguide.guide.GuideOverlay;
import io.github.smallling.mcguide.guide.HintSlot;
import io.github.smallling.mcguide.guide.Profile;
import io.github.smallling.mcguide.guide.Safety;
import io.github.smallling.mcguide.guide.Step;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.AbstractFurnaceScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.AreaEffectCloudEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.screen.AbstractFurnaceScreenHandler;
import net.minecraft.util.ActionResult;
import net.minecraft.util.TypedActionResult;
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
    private final NetherTrail trail = new NetherTrail();
    private final PortalUses portalUses = new PortalUses();
    private BlockPos buildAnchor;
    private final KeyBinding key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.mcguide.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.mcguide"));
    private GuideSession session;
    private ProfileStore store;
    private ClientObservation reader;
    private ClientPlayerEntity player;
    private BlockPos stationAnchor;
    private int age, stableTicks;
    private boolean enabled, restrictedLastTick;
    private int previousScreenId = -1;

    // The first click after closing a pause menu can precede the next HUD refresh.
    private boolean acceptingUses() {
        var mc = MinecraftClient.getInstance();
        return session != null && session.state() != null && player != null && player.isAlive()
                && mc.player == player && mc.interactionManager != null
                && mc.interactionManager.getCurrentGameMode() == GameMode.SURVIVAL;
    }

    public void register() {
        instance = this;
        UseBlockCallback.EVENT.register((actor, world, hand, hit) -> {
            if (world.isClient() && actor == player && acceptingUses())
                portalUses.use(world, actor.getStackInHand(hand), hit, age);
            return ActionResult.PASS;
        });
        UseItemCallback.EVENT.register((actor, world, hand) -> {
            if (world.isClient() && actor == player && acceptingUses())
                portalUses.throwAttempt(world, actor.getStackInHand(hand), age);
            return TypedActionResult.pass(actor.getStackInHand(hand));
        });
        ClientEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (player != null && world == player.getWorld()) portalUses.observeSpawn(entity, player, age);
        });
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
        trail.clear();
        portalUses.clear();
        buildAnchor = null;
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

    private boolean nearBreath() {
        if (player.getWorld().getRegistryKey() != World.END || !session.profile().alerts()) return false;
        // Limit to clouds at this height and within one step. A cloud's bounding box
        // is square, but the actual affected area is circular.
        return !player.getWorld().getEntitiesByClass(AreaEffectCloudEntity.class,
                player.getBoundingBox().expand(.75, 0, .75), cloud -> {
                    if (cloud.getParticleType().getType() != ParticleTypes.DRAGON_BREATH) return false;
                    double dx = player.getX() - cloud.getX(), dz = player.getZ() - cloud.getZ();
                    double radius = cloud.getRadius() + .75;
                    return dx * dx + dz * dz <= radius * radius;
                }).isEmpty();
    }

    private void tick(MinecraftClient mc) {
        boolean open = false;
        while (key.wasPressed()) open = true;
        enabled = false;
        // A server may tighten the rule while a screen is open or the player is spectating.
        boolean restricted = mc.player != null && mc.hasReducedDebugInfo();
        if (restricted) {
            trail.clear();
            if (session != null) session.forgetDeathLocations();
        }
        if (mc.player == null || mc.world == null || mc.interactionManager == null
                || mc.interactionManager.getCurrentGameMode() != GameMode.SURVIVAL) {
            portalUses.clear();
            slot.detach();
            return;
        }
        if (mc.player != player) {
            portalUses.clear();
            buildAnchor = null;
            player = mc.player;
            age = stableTicks = 0;
            if (session == null) connect(mc);
        }
        if (restricted != restrictedLastTick) {
            restrictedLastTick = restricted;
            slot.refresh(session);
        }
        if (!player.isAlive()) {
            portalUses.clear();
            buildAnchor = null;
            session.die();
            age = 0;
            return;
        }
        if (mc.isPaused()) return;
        var resistance = player.getStatusEffect(StatusEffects.FIRE_RESISTANCE);
        boolean protectedFromFire = resistance != null && (resistance.isInfinite() || resistance.getDuration() > 100);
        var ailment = player.hasStatusEffect(StatusEffects.WITHER) ? Safety.Ailment.WITHER
                : player.hasStatusEffect(StatusEffects.POISON) ? Safety.Ailment.POISON : Safety.Ailment.NONE;
        session.tick(new Safety.Vitals(player.getHealth(), player.getMaxHealth(), player.getAir(),
                player.getMaxAir(), player.isSubmergedInWater(), player.isOnFire() && !protectedFromFire,
                nearBreath(), player.isInLava() && !protectedFromFire, ailment));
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
                (session.state() == null || changed || portalUses.retrying() || age % (furnace ? 2 : 10) == 0 || open)) {
            var state = reader.read(mc);
            if (mc.getNetworkHandler() != null)
                Advancements.observe(mc.getNetworkHandler().getAdvancementHandler(), session.profile());
            if (buildAnchor != null && !buildAnchor.isWithinDistance(player.getBlockPos(), 16)) {
                session.route().leaveBuildSite();
                buildAnchor = null;
            }
            portalUses.check(mc.world, age, session.state(), state).ifPresent(placed -> {
                if (placed.obsidian() > 0) buildAnchor = player.getBlockPos();
                session.update(state, restricted ? java.util.Optional.empty()
                        : player.getLastDeathPos().map(GuideClient::describe), placed);
                slot.refresh(session);
                if (stationAnchor == null) stationAnchor = player.getBlockPos();
            });
        }
        enabled = session.state() != null;
        if (age % 100 == 0) store.save(session.profile());
        if (open && enabled && mc.currentScreen == null && !slot.open(session)) {
            mc.setScreen(new GuideScreen(session, key, store.persistent(), this::reset, trail));
        }
    }

    private static String describe(GlobalPos global) {
        var pos = global.pos();
        String dim = global.dimension().equals(World.OVERWORLD) ? "主世界" :
                global.dimension().equals(World.NETHER) ? "下界" :
                global.dimension().equals(World.END) ? "末地" : global.dimension().getValue().toString();
        return dim + " " + pos.toShortString();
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
