package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.guide.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;

import java.util.List;

import static io.github.smallling.mcguide.client.GuideUi.*;

final class GuideScreen extends Screen {
    private enum Page { DETAIL, GOALS, OPTIONS, SLOTS, RESET, TRAIL }
    private final GuideSession session;
    private final KeyBinding key;
    private final boolean persistent;
    private final Runnable reset;
    private final NetherTrail trail;
    private Button addMark;
    private boolean offeredTrail;
    private int x, y, w, h;
    private Page page = Page.DETAIL;
    private Step current;

    Step currentStep() { return current; }

    GuideScreen(GuideSession session, KeyBinding key, boolean persistent, Runnable reset, NetherTrail trail) {
        super(Text.literal("MC Guide 生存手册"));
        this.session = session;
        this.key = key;
        this.persistent = persistent;
        this.reset = reset;
        this.trail = trail;
    }

    @Override protected void init() {
        w = Math.min(408, width - 12);
        h = Math.min(262, height - 12);
        x = (width - w) / 2;
        y = (height - h) / 2;
        show(page);
    }

    private void show(Page next) {
        offeredTrail = trailAvailable();
        if (next == Page.TRAIL && !offeredTrail) next = Page.DETAIL;
        page = next;
        current = session.detail();
        clearChildren();
        setFocused(null);
        button(w - 44, 6, 34, 16, "关闭", false, this::close);
        if (offeredTrail) button(80, 6, 64, 16, "返程路标", next == Page.TRAIL, () -> show(Page.TRAIL));
        int tab = (w - 28) / 3;
        button(10, 28, tab, 18, "当前建议", next == Page.DETAIL, () -> show(Page.DETAIL));
        button(14 + tab, 28, tab, 18, "选择目标", next == Page.GOALS, () -> show(Page.GOALS));
        button(18 + tab * 2, 28, tab, 18, "偏好设置", next == Page.OPTIONS, () -> show(Page.OPTIONS));
        switch (page) {
            case DETAIL -> detailControls(tab);
            case TRAIL -> trailControls();
            case GOALS -> goals(tab);
            case SLOTS -> slots();
            case OPTIONS -> options();
            case RESET -> {
                button(12, h - 40, (w - 30) / 2, 22, "取消", true, () -> show(Page.OPTIONS));
                button(18 + (w - 30) / 2, h - 40, (w - 30) / 2, 22, "确认重置", false, () -> {
                    close();
                    reset.run();
                });
            }
        }
    }

    private Button button(int dx, int dy, int width, int height, String label, boolean selected, Runnable action) {
        return addDrawableChild(new Button(x + dx, y + dy, width, height, label, selected, action));
    }

    private boolean trailAvailable() {
        return client != null && client.player != null && client.player.isAlive() && client.world != null
                && client.world.getRegistryKey() == World.NETHER && !client.hasReducedDebugInfo()
                && client.interactionManager != null && client.interactionManager.getCurrentGameMode() == GameMode.SURVIVAL
                && !session.dangerous();
    }

    private NetherTrail.Point here() {
        var pos = client.player.getBlockPos();
        return new NetherTrail.Point(pos.getX(), pos.getY(), pos.getZ());
    }

    private void trailControls() {
        int half = (w - 24) / 2;
        button(10, h - 54, half, 19, "上一处", false, () -> {
            trail.earlier();
            show(Page.TRAIL);
        }).active = trail.number() > 1;
        button(14 + half, h - 54, half, 19, "下一处", false, () -> {
            trail.later();
            show(Page.TRAIL);
        }).active = trail.number() < trail.size();
        addMark = button(10, h - 28, half, 19, "记下这里", false, () -> {
            if (trailAvailable()) trail.add(here());
            show(Page.TRAIL);
        });
        addMark.active = trail.canAdd(here());
        button(14 + half, h - 28, half, 19, "撤销末点", false, () -> {
            trail.undo();
            show(Page.TRAIL);
        }).active = trail.size() > 0 && trail.size() == trail.number();
    }

    private void drawTrail(DrawContext ctx) {
        if (!trailAvailable()) return;
        NetherTrail.Point pos = here();
        label(ctx, "下界返程路标", 12, 58, GOLD);
        right(ctx, trail.size() == 0 ? "未记录" : "第 " + trail.number() + " / " + trail.size() + " 处", w - 12, 58, MUTED);
        ctx.fill(x + 12, y + 72, x + w - 12, y + 73, LINE);
        label(ctx, "脚下    " + pos.coordinates(), 12, 81, MUTED);
        if (trail.current() == null) {
            lines(ctx, "在门旁的安全处记下第一点，转弯时再记。回程点“上一处”逐段查看。", 12, 100, w - 24, 3, WHITE);
        } else {
            label(ctx, "路标    " + trail.current().coordinates(), 12, 99, WHITE);
            lines(ctx, "相对脚下    " + trail.current().relativeTo(pos), 12, 117, w - 24, 2, GREEN);
        }
        String tip = trail.size() == NetherTrail.LIMIT ? "已达 " + NetherTrail.LIMIT + " 处上限，保留原路标。"
                : "沿安全路线返回，留意熔岩和断崖。";
        lines(ctx, tip + "离开下界或断线即清空。", 12, 144, w - 24, 2, MUTED);
    }

    private void detailControls(int tab) {
        List<Step.Choice> choices = current == null ? List.of() : current.choices();
        if (!choices.isEmpty()) {
            int each = (w - 20 - (choices.size() - 1) * 4) / choices.size();
            for (int i = 0; i < choices.size(); i++) {
                var choice = choices.get(i);
                button(10 + i * (each + 4), h - 52, each, 19, choice.label, false, () -> {
                    if (choice == Step.Choice.SLOTS) show(Page.SLOTS);
                    else {
                        session.choose(choice);
                        show(Page.DETAIL);
                    }
                });
            }
        }
        boolean regular = current != null && current.tone() == Step.Tone.NORMAL;
        button(10, h - 27, tab, 18, regular ? "换条路" : "选择目标", false, () -> {
            if (!regular || !session.alternate()) show(Page.GOALS);
            else show(Page.DETAIL);
        });
        var pause = button(14 + tab, h - 27, tab, 18, session.snoozeSeconds() > 0 ? "恢复提醒" : "稍后 5 分钟",
                false, () -> {
                    if (session.snoozeSeconds() > 0) session.resetPrompt();
                    else session.snooze();
                    close();
                });
        pause.active = regular;
        boolean free = session.profile().goal() == Goal.FREE;
        button(18 + tab * 2, h - 27, tab, 18, free ? "恢复自动" : "自由探索", false, () -> {
            session.select(free ? Goal.AUTO : Goal.FREE);
            close();
        });
    }

    private void goals(int col) {
        Goal[] goals = Goal.values();
        int row = Math.min(32, (h - 63) / Math.ceilDiv(goals.length, 3));
        for (int i = 0; i < goals.length; i++) {
            Goal goal = goals[i];
            var b = button(10 + i % 3 * (col + 4), 55 + i / 3 * row, col, row - 4, goal.title,
                    session.profile().goal() == goal, () -> {
                        session.select(goal);
                        show(Page.DETAIL);
                    });
            b.setTooltip(Tooltip.of(Text.literal(goal.description)));
        }
    }

    private void slots() {
        int col = (w - 20) / 5;
        for (int n = 0; n <= 12; n++) {
            final int value = n;
            button(12 + n % 5 * col, 89 + n / 5 * 28, col - 4, 24, n + " 格",
                    session.route().slots() == n, () -> { session.slots(value); show(Page.DETAIL); });
        }
        button(12, h - 37, w - 24, 22, "还没看全，暂不估算", false,
                () -> { session.slots(-1); show(Page.DETAIL); });
    }

    private void options() {
        var p = session.profile();
        int col = (w - 26) / 2;
        button(10, 60, col, 23, "提示位置 · " + p.corner().label, false, () -> {
            var corners = Profile.Corner.values();
            p.corner(corners[(p.corner().ordinal() + 1) % corners.length]);
            show(Page.OPTIONS);
        });
        button(16 + col, 60, col, 23, "危险提醒 · " + on(p.alerts()), false,
                () -> { p.alerts(!p.alerts()); show(Page.OPTIONS); });
        button(10, 89, col, 23, "后续用途 · " + on(p.spoilers()), false,
                () -> { p.spoilers(!p.spoilers()); show(Page.OPTIONS); });
        button(16 + col, 89, col, 23, "完全静默 · " + on(p.silent()), p.silent(),
                () -> { p.silent(!p.silent()); show(Page.OPTIONS); });
        button(10, h - 35, w - 20, 23, "重置本世界的指导记录", false, () -> show(Page.RESET));
    }

    private static String on(boolean value) { return value ? "开" : "关"; }

    @Override public void tick() {
        if (offeredTrail != trailAvailable()
                || page == Page.DETAIL && !java.util.Objects.equals(current, session.detail())) show(page);
        if (page == Page.TRAIL) addMark.active = trail.canAdd(here());
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (key.matchesKey(keyCode, scanCode)) { close(); return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public boolean shouldPause() { return true; }

    @Override public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        ctx.fill(0, 0, width, height, 0x80030f0d);
        ctx.fill(x + 3, y + 4, x + w + 3, y + h + 4, 0x60000000);
        ctx.fill(x, y, x + w, y + h, 0xfa102925);
        ctx.drawBorder(x, y, w, h, LINE);
        ctx.fill(x, y, x + w, y + 2, GOLD);
        compass(ctx, x + 11, y + 10, GOLD);
        label(ctx, "生存手册", 27, 11, GOLD);
        String status = session.profile().silent() ? "已静默" : session.snoozeSeconds() > 0 ?
                "稍后提醒" : session.profile().goal().title;
        right(ctx, fit(textRenderer, status, w - (offeredTrail ? 204 : 134)), w - 53, 11, MUTED);
        switch (page) {
            case DETAIL -> drawDetail(ctx, mx, my);
            case TRAIL -> drawTrail(ctx);
            case SLOTS -> {
                label(ctx, "还剩几个没有眼睛的门框？", 12, 58, WHITE);
                label(ctx, "按看清的实际数量填写，队友填入后可随时更正。", 12, 72, MUTED);
            }
            case OPTIONS -> {
                lines(ctx, "完全静默会隐藏所有屏幕提示。按 " + key.getBoundKeyLocalizedText().getString()
                        + " 仍可打开手册。按键可在游戏控制设置中修改。", 12, 125, w - 24, 3, MUTED);
                lines(ctx, persistent ? "里程碑和偏好只保存在本机，按玩家与世界分开。" :
                        "当前仅保留本次连接的记录，退出后清空。", 12, h - 65, w - 24, 2, GREEN);
            }
            case RESET -> {
                label(ctx, "清除手册记录？", 12, 66, GOLD);
                lines(ctx, "将清除本世界的目标、偏好和已记住的里程碑。不会修改游戏存档、物品或原版进度。",
                        12, 88, w - 24, 5, WHITE);
            }
            default -> { }
        }
    }

    private void drawDetail(DrawContext ctx, int mx, int my) {
        if (current == null) {
            if (session.profile().goal() == Goal.AUTO && session.profile().knows(Profile.Mark.DRAGON)) {
                label(ctx, "已击败末影龙，生存主线完成", 12, 64, GOLD);
                lines(ctx, "你可以继续自由探索，也可以在“选择目标”里探索末地城、安家或建设。手册不会自动切换目标。",
                        12, 85, w - 24, 3, MUTED);
                return;
            }
            label(ctx, session.profile().goal() == Goal.FREE ? "自由探索中" : "暂时没有新建议", 12, 64, GOLD);
            lines(ctx, "可以在“选择目标”里指定想做的事。没有可靠线索时，手册会安静等待。", 12, 85, w - 24, 3, MUTED);
            return;
        }
        var step = current;
        int color = step.tone() == Step.Tone.ALERT ? RED : GOLD;
        label(ctx, fit(textRenderer, step.action(), w - 32 - textRenderer.getWidth(step.count())), 12, 57, WHITE);
        right(ctx, step.count(), w - 12, 57, color);
        ctx.fill(x + 12, y + 72, x + w - 12, y + 73, LINE);
        boolean crafting = step.recipe() != null;
        int textWidth = w - 26 - (crafting ? 68 : 0);
        int pos = lines(ctx, "原因  " + step.why(), 12, 81, textWidth, 2, MUTED);
        pos = lines(ctx, "做法  " + step.how(), 12, pos + 3, textWidth, 3, WHITE);
        int limit = h - (step.choices().isEmpty() ? 35 : 59) - (crafting ? 15 : 0);
        if (session.profile().spoilers() && pos + 14 <= limit)
            lines(ctx, "接着  " + step.next(), 12, pos + 3, textWidth, Math.min(2, (limit - pos - 2) / 11), GREEN);
        if (crafting) {
            drawGrid(ctx, step.recipe(), mx, my);
            label(ctx, fit(textRenderer, step.materialLine(session.state().bag()), w - 24), 12, limit, GOLD);
        }
    }

    private void drawGrid(DrawContext ctx, Formula recipe, int mx, int my) {
        int startX = x + w - 68, startY = y + 80;
        int size = recipe.table() ? 3 : 2;
        for (int row = 0; row < size; row++) for (int col = 0; col < size; col++) {
            int left = startX + col * 18 + (3 - size) * 9;
            int top = startY + row * 18 + (3 - size) * 9;
            ctx.fill(left, top, left + 17, top + 17, 0xff2a4943);
            if (row >= recipe.height() || col >= recipe.width()) continue;
            Kind cell = recipe.cells().get(row * recipe.width() + col);
            if (cell == null) continue;
            ctx.drawItem(Registries.ITEM.get(Identifier.ofVanilla(cell.icon)).getDefaultStack(), left, top);
            if (mx >= left && mx < left + 17 && my >= top && my < top + 17) setTooltip(Text.literal(cell.label));
        }
    }

    private void label(DrawContext ctx, String text, int dx, int dy, int color) {
        ctx.drawText(textRenderer, text, x + dx, y + dy, color, false);
    }
    private void right(DrawContext ctx, String text, int dx, int dy, int color) {
        label(ctx, text, dx - textRenderer.getWidth(text), dy, color);
    }
    private int lines(DrawContext ctx, String text, int dx, int dy, int limit, int max, int color) {
        // Break Chinese text at glyph boundaries. Vanilla's space wrapping can orphan "做法".
        for (int i = 0; i < max && !text.isEmpty(); i++) {
            int end = wrapEnd(text, textRenderer.trimToWidth(text, limit).length());
            String line = text.substring(0, end);
            if (line.isEmpty()) break;
            if (i == max - 1 && line.length() < text.length()) {
                line = fit(textRenderer, text, limit);
                if (mouseOver(dx, dy, limit)) setTooltip(Text.literal(text));
            }
            ctx.drawText(textRenderer, line, x + dx, y + dy, color, false);
            text = text.substring(Math.min(line.length(), text.length())).stripLeading();
            dy += 11;
        }
        return dy;
    }

    private boolean mouseOver(int dx, int dy, int limit) {
        if (client == null) return false;
        double mx = client.mouse.getX() * width / client.getWindow().getWidth();
        double my = client.mouse.getY() * height / client.getWindow().getHeight();
        return mx >= x + dx && mx < x + dx + limit && my >= y + dy && my < y + dy + 11;
    }
}
