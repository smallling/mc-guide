package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.MerchantScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import net.minecraft.village.TradedItem;
import net.minecraft.village.VillagerProfession;
import net.minecraft.world.GameRules;
import org.lwjgl.glfw.GLFW;

import java.util.Optional;
import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.SmokeClient.*;

/** Real screens and a controlled villager offer. The only input is opening the window, never buying. */
public final class PlanHandbook implements Consumer<MinecraftClient> {
    private final ProjectsClient owner;
    private boolean rendered;
    private int tick, waits;
    private static final BlockPos BASE = new BlockPos(0, 70, 0);

    public PlanHandbook() {
        owner = FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
                .filter(ProjectsClient.class::isInstance).map(ProjectsClient.class::cast).findFirst().orElseThrow();
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> ScreenEvents.afterRender(screen)
                .register((s, draw, x, y, delta) -> rendered = true));
    }

    private static void setup(MinecraftClient mc) {
        var server = mc.getServer();
        server.execute(() -> {
            var w = server.getOverworld();
            new PlanFixture().build(w, "librarian", BASE);
            var person = new VillagerEntity(EntityType.VILLAGER, w);
            person.refreshPositionAndAngles(.5, 71, .5, 0, 0);
            person.setVillagerData(person.getVillagerData().withProfession(VillagerProfession.LIBRARIAN));
            person.setAiDisabled(true);
            var book = new ItemStack(Items.ENCHANTED_BOOK);
            var enchants = new ItemEnchantmentsComponent.Builder(ItemEnchantmentsComponent.DEFAULT);
            enchants.add(w.getRegistryManager().get(RegistryKeys.ENCHANTMENT).getEntry(Enchantments.MENDING).orElseThrow(), 1);
            book.set(DataComponentTypes.STORED_ENCHANTMENTS, enchants.build());
            var trades = new TradeOfferList();
            trades.add(new TradeOffer(new TradedItem(Items.PAPER, 24), new ItemStack(Items.EMERALD), 16, 2, .05f));
            trades.getFirst().disable();
            var mending = new TradeOffer(new TradedItem(Items.EMERALD, 18), Optional.of(new TradedItem(Items.BOOK)),
                    book, 12, 1, .2f);
            mending.setSpecialPrice(-3);
            trades.add(mending);
            person.setOffers(trades);
            if (!w.spawnEntity(person)) throw new AssertionError("Librarian spawn");
            server.getPlayerManager().getPlayerList().getFirst().teleport(w, .5, 71, 3.5, 180, 0);
        });
    }

    private static void menu() { KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_B, 0)); }

    private void survival() {
        var step = GuideClient.currentHint();
        require(owner.tracking == null && step != null && step.id().equals("build.plan"), "Survival " + step);
    }

    private void require(boolean ok, String detail) {
        if (!ok) throw new AssertionError("Handbook t=" + tick + " " + detail);
    }

    @Override public void accept(MinecraftClient mc) {
        if (mc.currentScreen != null && !rendered) return;
        // The GUI can close between frames while the integrated server is still paused. The
        // core deliberately hides its HUD in this state. Count only resumed gameplay ticks.
        if (mc.currentScreen == null && mc.isPaused()) return;
        rendered = false;
        boolean ready = switch (tick) {
            case 1 -> mc.player.squaredDistanceTo(.5, 71, 3.5) < .02 && mc.crosshairTarget instanceof EntityHitResult;
            case 105 -> mc.currentScreen instanceof MerchantScreen screen && screen.getScreenHandler().getRecipes().size() == 2;
            case 146 -> mc.hasReducedDebugInfo() && !owner.links.recorded();
            default -> true;
        };
        if (!ready) {
            require(++waits < 300, "Not ready " + mc.currentScreen + " " + mc.crosshairTarget);
            return;
        }
        waits = 0;
        switch (++tick) {
            case 1 -> setup(mc);
            // The automatic first-log prompt intentionally fades after 240 active ticks. An
            // explicit goal makes a long UI trial independent of chunk loading and render speed.
            case 2 -> pressG();
            case 7 -> {
                click(mc, "选择目标");
                click(mc, "修建小屋");
                click(mc, "关闭");
            }
            case 12 -> {
                survival();
                mc.options.getGuiScale().setValue(3);
                mc.onResolutionChanged();
                menu();
            }
            case 16 -> {
                // At the 320-wide GUI scale the line under the layer map has 284 pixels.
                for (var entry : owner.catalog) {
                    if (!entry.transport() && !entry.village() && !entry.home()) continue;
                    String anchor = BuildPlan.create(entry, false).anchor();
                    for (int turn = 0; turn < 4; turn++) {
                        String line = BuildPlan.rotate(anchor, turn);
                        require(mc.textRenderer.getWidth(line) <= 284, "Anchor truncated " + line);
                    }
                }
                click(mc, "下界交通");
            }
            case 20 -> {
                capture(mc, "r01-transit");
                click(mc, "地狱门与交通枢纽");
                click(mc, "坐标工具");
                var inputs = mc.currentScreen.children().stream().filter(TextFieldWidget.class::isInstance)
                        .map(TextFieldWidget.class::cast).toList();
                require(inputs.size() == 2, "Coordinate input");
                inputs.get(0).setText("-9");
                inputs.get(1).setText("327");
            }
            case 24 -> {
                capture(mc, "r02-coordinate");
                click(mc, "门对核查");
                click(mc, "门对 2");
                click(mc, "记录当前门口");
                require(new Blueprint.Pos(0, 71, 3).equals(owner.links.get(1, true)), "Recorded feet");
            }
            case 28 -> {
                capture(mc, "r03-portal");
                click(mc, "线路用料");
                click(mc, "128 格");
            }
            case 32 -> {
                capture(mc, "r04-costs");
                click(mc, "返回工程");
                click(mc, "目录");
                click(mc, "矿车站与自动发车");
                click(mc, "逐格建造");
                for (int i = 0; i < 3; i++) click(mc, "下一段");
                click(mc, "右转 90°");
            }
            case 36 -> {
                capture(mc, "r05-delay");
                click(mc, "材料清单");
            }
            case 40 -> {
                capture(mc, "r06-bill");
                click(mc, "工程指南");
                click(mc, "目录");
                click(mc, "村民交易");
                // The core HUD intentionally goes idle while a single-player menu is paused.
                require(owner.tracking == null, "Browsing started a project");
            }
            case 44 -> {
                capture(mc, "r07-village");
                click(mc, "图书管理员与修补");
                click(mc, "职业手册");
                for (var job : TradeGuide.JOBS) click(mc, job.name());
                click(mc, "图书管理员");
            }
            case 48 -> {
                capture(mc, "r08-careers");
                click(mc, "绿宝石");
            }
            case 52 -> {
                capture(mc, "r09-emeralds");
                click(mc, "选书补货");
            }
            case 56 -> {
                capture(mc, "r10-mending");
                click(mc, "救治");
            }
            case 60 -> {
                capture(mc, "r11-cure");
                click(mc, "返回工程");
                click(mc, "逐格建造");
                for (int i = 0; i < 4; i++) click(mc, "下一段");
                click(mc, "下一格");
            }
            case 64 -> {
                capture(mc, "r12-booth");
                click(mc, "工程指南");
                click(mc, "返回游戏");
            }
            case 73 -> {
                survival();
                mc.options.getGuiScale().setValue(2);
                mc.onResolutionChanged();
                menu();
            }
            case 78 -> {
                click(mc, "村民交易");
                click(mc, "图书管理员与修补");
                click(mc, "职业手册");
            }
            case 82 -> {
                capture(mc, "r13-careers");
                click(mc, "返回工程");
                click(mc, "追踪工程");
            }
            case 104 -> {
                var step = GuideClient.currentHint();
                require(step != null && step.id().equals("work.librarian.site") && step.action().contains("讲台"),
                        "Villager sight " + step);
                capture(mc, "r14-occupation");
            }
            case 105 -> {
                require(mc.crosshairTarget instanceof EntityHitResult, "Not looking through window");
                var entity = ((EntityHitResult)mc.crosshairTarget).getEntity();
                require(mc.interactionManager.interactEntity(mc.player, entity, Hand.MAIN_HAND).isAccepted(), "Open trading");
            }
            case 110 -> {
                var handler = ((MerchantScreen)mc.currentScreen).getScreenHandler();
                var quote = RouteReader.offers(handler);
                require(quote.contains("1 项售罄") && quote.contains("15 绿宝石 + 1 书 → 经验修补")
                        && quote.contains("剩 12 次"), "Offer " + quote);
                System.out.println("MCGUIDE HANDBOOK offer " + quote);
                capture(mc, "r15-offer");
                mc.options.hudHidden = true;
            }
            case 115 -> {
                capture(mc, "r16-hidden");
                mc.options.hudHidden = false;
                require(((MerchantScreen)mc.currentScreen).getScreenHandler().getRecipes().getLast().getUses() == 0,
                        "Unexpected trade");
                mc.player.closeHandledScreen();
            }
            case 123 -> menu();
            case 129 -> click(mc, "暂停追踪");
            case 146 -> {
                survival();
                var server = mc.getServer();
                server.execute(() -> server.getOverworld().getGameRules().get(GameRules.REDUCED_DEBUG_INFO).set(true, server));
            }
            case 155 -> menu();
            case 160 -> {
                click(mc, "下界交通");
                click(mc, "动力铁路直线段");
                click(mc, "坐标工具");
                for (var child : mc.currentScreen.children())
                    if (child instanceof TextFieldWidget field) require(field.getText().isEmpty(), "Leaked feet");
                click(mc, "门对核查");
            }
            case 165 -> {
                capture(mc, "r17-private");
                click(mc, "返回工程");
                click(mc, "目录");
                click(mc, "村民交易");
                click(mc, "模块化交易大厅");
                click(mc, "职业手册");
                click(mc, "分配工位");
                click(mc, "图书管理员");
                click(mc, "2 · 任选");
                click(mc, "牧师");
                click(mc, "3 · 任选");
                click(mc, "盔甲匠");
            }
            case 169 -> {
                capture(mc, "r18-assign");
                click(mc, "查看这组图纸");
                click(mc, "材料清单");
                var hall = owner.catalog.stream().filter(p -> p.id().equals("trade_hall")).findFirst().orElseThrow();
                var job = BuildPlan.create(hall, false, owner.book.get(hall, 0));
                require(job.materials(0).keySet().containsAll(java.util.List.of("讲台", "酿造台", "高炉")), "Choice");
            }
            case 173 -> {
                capture(mc, "r19-custom");
                click(mc, "返回逐格");
                click(mc, "返回游戏");
            }
            case 191 -> {
                survival();
                System.out.println("MCGUIDE HANDBOOK PASS jobs=13 counters=3 offers=2 trades=0 privacy=1");
                mc.scheduleStop();
            }
        }
    }
}
