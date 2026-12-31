package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.guide.Kind;
import io.github.smallling.mcguide.guide.Step;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.item.Items;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;

import static io.github.smallling.mcguide.client.NetworkTest.require;

/** Optional local client observations. Do not load any guide classes on a guide-free host. */
final class LocalGuideChecks {
    private int preparedVisit = -1;
    private int ticks;
    private int eyes;
    private int sample;
    private int exitAge;
    private boolean exitIdle;

    // The host can pause its integrated server. Test the real G menu before publishing the port.
    boolean preferences(MinecraftClient mc, int visit) {
        if (preparedVisit == visit) return true;
        if (++ticks < 35) return false;
        if (ticks == 35) {
            require(mc.currentScreen == null, "Blocked local handbook");
            KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_G, 0));
            return false;
        }
        if (ticks == 44) button(mc, "偏好设置").onPress();
        if (ticks < 49) return false;
        String expected = visit == 2 ? "右上" : "左上";
        if (ticks == 49) {
            PressableWidget corner = button(mc, "提示位置 · " + expected);
            capture(mc, visit + "-preferences");
            if (visit == 0) corner.onPress();
            return false;
        }
        button(mc, "提示位置 · " + (visit == 1 ? "左上" : "右上"));
        button(mc, "关闭").onPress();
        System.out.printf("MCGUIDE NETWORK LOCAL visit=%d corner=%s%n", visit, expected);
        ticks = 0;
        eyes = 16;
        preparedVisit = visit;
        return false;
    }

    private static PressableWidget button(MinecraftClient mc, String label) {
        if (mc.currentScreen instanceof GuideScreen screen)
            for (var child : screen.children())
                if (child instanceof PressableWidget b && b.active && b.getMessage().getString().equals(label)) return b;
        throw new AssertionError("Missing local " + label + " on " + mc.currentScreen);
    }

    static boolean probe(String task) {
        return switch (task) {
            case "ready", "missing", "stored", "other-player", "placed", "death", "nether", "recovered", "leave" -> true;
            default -> false;
        };
    }

    private void checkHint(Step hint, String task) {
        require(hint != null && hint.id().equals("eyes.trace") && hint.count().equals("随身 " + eyes + " 颗"),
                "Unexpected local guidance on " + task + ": " + hint);
    }

    boolean verify(MinecraftClient mc, int visit, String task) {
        if (++ticks < 24) return false;
        if (task.equals("other-player")) eyes = 15;
        require(mc.isIntegratedServerRunning() && mc.player != null && mc.world != null
                && mc.getNetworkHandler().getConnection().isLocal()
                && mc.getNetworkHandler().getPlayerList().size() == 2, "Expected a local player and a remote guest");
        var own = new ClientObservation().read(mc);
        require(own.overworld() && own.has(Kind.MINE_OBSIDIAN) && own.canSmeltIron(),
                "Guest dimension, inventory or recipe leaked to host");
        require(own.count(Kind.ENDER_EYE) == eyes && mc.player.getInventory().count(Items.ENDER_EYE) == eyes,
                "Unexpected local eye count on " + task);
        Step hint;
        if (task.equals("leave")) {
            // An unchanged HUD intentionally fades after 1,900 client ticks. Check it
            // before opening G (the host can pause), then always verify the live detail.
            if (ticks == 24) {
                require(mc.currentScreen == null, "Blocked host exit check");
                var hud = GuideClient.currentHint();
                exitAge = mc.player.age;
                exitIdle = hud == null;
                if (!exitIdle || exitAge <= 1900) checkHint(hud, task);
                KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_G, 0));
                return false;
            }
            if (ticks < 30) return false;
            require(mc.currentScreen instanceof GuideScreen, "Host could not open G before leaving");
            hint = ((GuideScreen) mc.currentScreen).currentStep();
            checkHint(hint, "handbook on " + task);
            System.out.printf("MCGUIDE NETWORK BOOK visit=%d eyes=%d hint=%s hud=%s age=%d%n",
                    visit, eyes, hint.id(), exitIdle ? "idle" : "visible", exitAge);
        } else {
            hint = GuideClient.currentHint();
            checkHint(hint, task);
        }
        ticks = 0;
        capture(mc, visit + "-" + (++sample) + "-" + task);
        if (task.equals("leave")) button(mc, "关闭").onPress();
        System.out.printf("MCGUIDE NETWORK LOCAL visit=%d task=%s eyes=%d hint=%s%n", visit, task, eyes, hint.id());
        return true;
    }

    private static void capture(MinecraftClient mc, String name) {
        try (var image = ScreenshotRecorder.takeScreenshot(mc.getFramebuffer())) {
            var dir = mc.runDirectory.toPath().resolve("captures");
            Files.createDirectories(dir);
            image.writeTo(dir.resolve(name + ".png"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
