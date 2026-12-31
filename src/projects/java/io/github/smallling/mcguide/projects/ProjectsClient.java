package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import io.github.smallling.mcguide.client.GuideUi;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.screen.CrafterScreenHandler;
import net.minecraft.screen.EnchantmentScreenHandler;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.HopperScreenHandler;
import net.minecraft.screen.MerchantScreenHandler;
import net.minecraft.text.Text;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ProjectsClient implements ClientModInitializer {
    private final Map<String, SiteBook> books = new HashMap<>();
    final PortalLinks links = new PortalLinks();
    private Blueprint blueprint;
    private Layouts layouts;
    private BlockHitResult entryTarget;
    private Vec3d entryPosition;
    KeyBinding key;
    List<Project> catalog;
    Tracking tracking;
    SiteBook book;

    @Override public void onInitializeClient() {
        key = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.mcguide_projects.open",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, "category.mcguide"));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            stop();
            books.clear();
            links.clear();
            book = null;
            entryTarget = null;
            entryPosition = null;
        });
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, world) -> {
            stop();
            book = null;
            entryTarget = null;
            entryPosition = null;
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (links.recorded() && mc.player != null && mc.hasReducedDebugInfo()) links.clear();
            boolean open = false;
            while (key.wasPressed()) open = true;
            if (open && mc.currentScreen == null && mc.world != null && mc.player != null && mc.player.isAlive()
                    && mc.interactionManager != null && mc.interactionManager.getCurrentGameMode() == GameMode.SURVIVAL)
                open(tracking);
        });
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(context -> {
            if (tracking == null || tracking.marker < 0 || !GuideClient.showing(tracking)) return;
            try { Marker.draw(context, tracking); }
            catch (RuntimeException | LinkageError ex) { failed(ex); }
        });
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            if (tracking == null || !(screen instanceof HandledScreen<?> handled)) return;
            var handler = handled.getScreenHandler();
            boolean storage = screen instanceof GenericContainerScreen
                    && (tracking.project.iron() || tracking.project.spawn() && !tracking.project.spawner())
                    && SiteReader.lookingAtChest(mc);
            boolean merchant = tracking.project.village() && handler instanceof MerchantScreenHandler;
            boolean library = tracking.project.id().equals("library") && handler instanceof EnchantmentScreenHandler;
            boolean mill = tracking.project.id().equals("windmill") && screen instanceof GenericContainerScreen;
            if (!storage && !merchant && !library && !mill
                    && !(handler instanceof CrafterScreenHandler || handler instanceof HopperScreenHandler)) return;
            ScreenEvents.afterRender(screen).register((s, ctx, mx, my, delta) -> {
                if (tracking == null || mc.options.hudHidden || mc.player == null
                        || mc.player.currentScreenHandler != handler || GuideClient.currentHint() != tracking.hint
                        || tracking.hint == null || height < 205) return;
                try {
                    String note;
                    if (library && tracking.project.id().equals("library") && handler instanceof EnchantmentScreenHandler table) {
                        if (mc.currentScreen != screen || height < 210) return;
                        note = HomeReader.enchanting(table);
                    } else if (mill && tracking.project.id().equals("windmill")
                            && handler instanceof GenericContainerScreenHandler container) {
                        if (mc.currentScreen != screen || height < 210) return;
                        note = HomeReader.storage(container);
                        if (note.isEmpty()) return;
                    } else if (merchant && tracking.project.village() && handler instanceof MerchantScreenHandler offers) {
                        if (mc.currentScreen != screen || height < 210) return;
                        note = RouteReader.offers(offers);
                        if (note.isEmpty()) return;
                    } else if (handler instanceof CrafterScreenHandler crafter && tracking.project.id().equals("crafter"))
                        note = SiteReader.crafter(crafter);
                    else if (handler instanceof HopperScreenHandler hopper && tracking.project.id().equals("sorter"))
                        note = SiteReader.sorter(hopper);
                    else if (storage && handler instanceof GenericContainerScreenHandler chest) {
                        // Keep the warning entirely above the chest title, including on double chests.
                        if (height < 114 + 18 * chest.getRows() + 40) return;
                        note = SiteReader.storage(chest);
                        if (note.isEmpty()) return;
                    } else return;
                    String label = GuideUi.fit(mc.textRenderer, note, width - 24);
                    int x = (width - mc.textRenderer.getWidth(label)) / 2;
                    ctx.fill(x - 6, 3, width - x + 6, 19, GuideUi.INK);
                    ctx.drawText(mc.textRenderer, label, x, 7, GuideUi.GOLD, false);
                } catch (RuntimeException | LinkageError ex) { failed(ex); }
            });
        });
    }

    // Opening a screen releases sneak. On a paused world the new eye height can shift
    // the ray to the next block even though the player never moved the mouse.
    HitResult target(MinecraftClient mc) {
        if (entryPosition != null && mc.getServer() != null && mc.player != null
                && mc.player.getPos().squaredDistanceTo(entryPosition) < .01) return entryTarget;
        return mc.crosshairTarget;
    }

    void open(Tracking active) {
        var mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return;
        if (mc.currentScreen == null) {
            entryTarget = mc.crosshairTarget instanceof BlockHitResult hit ? hit : null;
            entryPosition = mc.player.getPos();
        }
        try {
            if (catalog == null) catalog = Project.load();
            if (book == null) {
                String dim = mc.world.getRegistryKey().getValue().toString();
                book = books.computeIfAbsent(dim, id -> new SiteBook(mc.getServer() == null ? null :
                        SiteBook.file(FabricLoader.getInstance().getConfigDir(), mc.player.getUuid(),
                                mc.getServer().getSavePath(WorldSavePath.ROOT), id), catalog));
            }
            if (active != null && active.build != null) {
                active.build.save();
                mc.setScreen(new BuildScreen(this, active.project, active.number));
            } else mc.setScreen(new ProjectScreen(this, active));
        } catch (RuntimeException | LinkageError ex) {
            failed(ex);
            mc.player.sendMessage(Text.literal("工程手册暂时不可用，已恢复原目标。"), true);
        }
    }

    Blueprint plan() {
        if (blueprint == null) blueprint = Blueprint.load();
        return blueprint;
    }

    Layouts layouts() {
        if (layouts == null) layouts = Layouts.load();
        return layouts;
    }

    boolean start(Tracking next) {
        if (tracking != next) stop();
        tracking = next;
        if (GuideClient.track(next)) return true;
        tracking = null;
        return false;
    }

    void stop() {
        if (tracking != null) GuideClient.stop(tracking);
        tracking = null;
    }

    void failed(Throwable error) {
        stop();
        System.getLogger("mcguide_projects").log(System.Logger.Level.WARNING, "Project tracking stopped.", error);
    }
}
