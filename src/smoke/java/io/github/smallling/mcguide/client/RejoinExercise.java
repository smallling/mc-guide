package io.github.smallling.mcguide.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import static io.github.smallling.mcguide.client.SmokeClient.*;

/** A → B → A with one player and two disposable saves. Exercise actual disconnect/join callbacks. */
final class RejoinExercise {
    private final String first, second;
    private final boolean projects = FabricLoader.getInstance().isModLoaded("mcguide_projects");
    private int visit, frame;
    private boolean waitingAtTitle;

    RejoinExercise(String world) {
        first = world;
        second = world + "-second";
    }

    static RejoinExercise uninstall() {
        var loader = FabricLoader.getInstance();
        String sample = System.getProperty("mcguide.sample", "");
        var saves = loader.getGameDir().resolve("saves");
        if (loader.isModLoaded("mcguide_projects") || loader.isModLoaded("mcguide_questions")
                || !sample.matches("mcguide-qa-[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}")
                || !Files.isRegularFile(saves.resolve(sample).resolve("level.dat"))
                || !Files.isRegularFile(saves.resolve(sample + "-second").resolve("level.dat")))
            throw new IllegalStateException("Provide the sample id from a passing rejoin test, without add-ons");
        var result = new RejoinExercise(sample);
        result.visit = 3;
        return result;
    }

    boolean reopen(MinecraftClient mc) {
        if (visit == 0) return false;
        mc.createIntegratedServerLoader().start(first, () -> {
            throw new AssertionError("Could not reopen the initial test save");
        });
        return true;
    }

    void tick(MinecraftClient mc) {
        if (waitingAtTitle) {
            if (!(mc.currentScreen instanceof TitleScreen) || mc.getOverlay() != null || mc.getServer() != null) return;
            if (++frame < 20) return;
            waitingAtTitle = false;
            frame = 0;
            if (visit == 1) createWorld(mc, second);
            else reopen(mc);
            return;
        }
        if (mc.player == null || mc.world == null || mc.getServer() == null
                || mc.currentScreen instanceof DownloadingTerrainScreen || mc.getOverlay() != null) return;
        var server = mc.getServer();
        String expected = visit == 1 ? second : first;
        if (!expected.equals(server.getSaveProperties().getLevelName())
                || !expected.equals(server.getSavePath(WorldSavePath.ROOT).normalize().getFileName().toString()))
            throw new AssertionError("Unexpected test world");
        mc.getToastManager().clear();
        if (visit == 3) {
            switch (++frame) {
                case 55 -> pressG();
                case 65 -> {
                    var guide = (GuideScreen) mc.currentScreen;
                    if (guide.currentStep() == null || !guide.currentStep().id().equals("done.DRAGON"))
                        throw new AssertionError("Goal or milestone lost during uninstall");
                    click(mc, "偏好设置");
                    require(mc, "提示位置 · 右上");
                    click(mc, "选择目标");
                    click(mc, "修建小屋");
                    dismiss(mc);
                }
                case 90 -> {
                    expect("build.plan");
                    capture(mc, "uninstall");
                    System.out.println("MCGUIDE UNINSTALL PASS");
                    mc.scheduleStop();
                }
            }
            return;
        }
        switch (++frame) {
            case 55 -> {
                expect(visit == 2 ? "build.plan" : "wood.log");
                pressG();
            }
            case 65 -> {
                if (visit == 0) {
                    click(mc, "选择目标");
                    click(mc, "修建小屋");
                }
                click(mc, "偏好设置");
                require(mc, visit == 2 ? "提示位置 · 右上" : "提示位置 · 左上");
                if (visit == 0) click(mc, "提示位置 · 左上");
            }
            case 70 -> {
                capture(mc, "rejoin-" + visit + "-options");
                dismiss(mc);
            }
            case 85 -> {
                expect(visit == 1 ? "wood.log" : "build.plan");
                if (projects) {
                    mc.player.setPitch(90f);
                    KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_B, 0));
                }
            }
            case 96 -> {
                if (!projects) break;
                click(mc, "红石入门");
                click(mc, "自动路灯");
                click(mc, "逐格建造");
                require(mc, visit == 2 ? "重设原点" : "标记原点");
                if (visit == 0) {
                    click(mc, "下一格");
                    click(mc, "标记原点");
                    require(mc, "重设原点");
                } else if (visit == 2) {
                    click(mc, "上一格");
                    require(mc, "回到书签");
                    click(mc, "回到书签");
                    require(mc, "继续建造");
                }
                System.out.println("MCGUIDE REJOIN BOOKMARK " + visit);
                click(mc, "工程指南");
                click(mc, "目录");
                click(mc, "刷怪与铁锭");
                click(mc, "普通刷怪笼经验房");
                if (visit == 0) {
                    click(mc, "确认此步");
                    click(mc, "追踪工程");
                } else {
                    if (visit == 2) click(mc, "上一步");
                    require(mc, visit == 2 ? "撤销记录" : "确认此步");
                    require(mc, "追踪工程");
                }
            }
            case 103 -> {
                if (projects && visit != 0) {
                    capture(mc, "rejoin-" + visit + "-checks");
                    click(mc, "返回游戏");
                }
            }
            case 124 -> {
                if (visit == 0 && projects) expect("work.spawner.rules");
                else expect(visit == 1 ? "wood.log" : "build.plan");
                if (visit < 2) {
                    System.out.println("MCGUIDE REJOIN LEAVE visit=" + visit);
                    visit++;
                    waitingAtTitle = true;
                    frame = 0;
                    mc.world.disconnect();
                    mc.disconnect();
                    mc.setScreen(new TitleScreen());
                    if (GuideClient.currentHint() != null) throw new AssertionError("Stale HUD after disconnect");
                } else {
                    // Give a test advancement through the server. The client must learn it via normal sync.
                    server.execute(() -> {
                        var player = server.getPlayerManager().getPlayerList().getFirst();
                        for (var id : new String[]{"end/root", "end/kill_dragon"}) {
                            var advancement = server.getAdvancementLoader().get(Identifier.ofVanilla(id));
                            if (advancement == null) throw new AssertionError("Missing vanilla advancement " + id);
                            for (var criterion : advancement.value().criteria().keySet())
                                player.getAdvancementTracker().grantCriterion(advancement, criterion);
                        }
                    });
                }
            }
            case 180 -> {
                expect("build.plan");
                pressG();
            }
            case 190 -> {
                click(mc, "选择目标");
                click(mc, "挑战末影龙");
                var step = ((GuideScreen) mc.currentScreen).currentStep();
                if (step == null || !step.id().equals("done.DRAGON"))
                    throw new AssertionError("Synchronized advancement not recognized: " + step);
            }
            case 196 -> {
                capture(mc, "rejoin-dragon");
                System.out.println("MCGUIDE REJOIN PASS projects=" + projects + " advancement=done.DRAGON sample=" + first);
                mc.scheduleStop();
            }
        }
    }

    private static void require(MinecraftClient mc, String label) {
        if (mc.currentScreen == null || mc.currentScreen.children().stream().noneMatch(child ->
                child instanceof PressableWidget button && button.active && button.getMessage().getString().equals(label)))
            throw new AssertionError("Missing button " + label + " on " + mc.currentScreen);
    }

    private static void expect(String expected) {
        var actual = GuideClient.currentHint();
        if (actual == null || !expected.equals(actual.id()))
            throw new AssertionError("Expected " + expected + " after loading. Found " + actual);
        System.out.println("MCGUIDE REJOIN HINT " + actual.id());
    }
}
