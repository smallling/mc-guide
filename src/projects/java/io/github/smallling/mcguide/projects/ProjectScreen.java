package io.github.smallling.mcguide.projects;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.text.Text;
import io.github.smallling.mcguide.client.GuideClient;

import static io.github.smallling.mcguide.client.GuideUi.*;
import static io.github.smallling.mcguide.projects.Blueprint.Face;

final class ProjectScreen extends Screen {
    private enum Page { LIST, GUIDE, FIELD, STOCK, FAULTS, FIX, MOVE, LAYOUT }
    private final ProjectsClient owner;
    private final java.util.List<String> groups;
    private int group, number, x, y, w, h;
    private Project project;
    private Progress site;
    private Project.Fault fault;
    private Page page;
    private String note = "";
    private Blueprint.Pos pending;
    private int turns;
    private int layer;
    private Layouts.Lab lab;

    ProjectScreen(ProjectsClient owner, Tracking active) {
        super(Text.literal("MC Guide 进阶工程"));
        this.owner = owner;
        groups = owner.catalog.stream().map(Project::group).distinct().toList();
        page = Page.LIST;
        if (active != null) {
            select(active.project, active.number);
            page = fault != null ? Page.FIX : active.gathering ? Page.STOCK : Page.GUIDE;
        }
    }

    ProjectScreen(ProjectsClient owner, Project selected, int slot) {
        this(owner, null);
        select(selected, slot);
        page = Page.GUIDE;
    }

    private void select(Project chosen, int slot) {
        group = groups.indexOf(chosen.group());
        project = chosen;
        number = slot;
        site = owner.book.get(chosen, slot);
        layer = 0;
        fault = active() == null ? null : active().fault;
        note = "";
    }

    private Tracking active() {
        return owner.tracking != null && owner.tracking.build == null && owner.tracking.site == site ? owner.tracking : null;
    }

    @Override protected void init() {
        w = Math.min(width - 12, 426);
        h = Math.min(height - 12, 272);
        x = (width - w) / 2;
        y = (height - h) / 2;
        show(page);
    }

    private void safe(Runnable action) {
        try { action.run(); }
        catch (RuntimeException | LinkageError failure) { owner.failed(failure); close(); }
    }

    private Button button(int left, int top, int len, int height, String text, boolean selected, Runnable action) {
        return addDrawableChild(new Button(x + left, y + top, len, height, text, selected, () -> safe(action)));
    }

    private Button row(int count, int i, int top, String text, boolean selected, Runnable action) {
        int len = (w - 16) / count;
        return button(10 + i * len, top, len - 4, 18, text, selected, action);
    }

    private void show(Page target) {
        clearChildren();
        setFocused(null);
        page = target;
        button(w - 44, 6, 34, 16, "关闭", false, this::close);
        if (page == Page.LIST) {
            button(w - 114,6,66,16,"工程工坊",false,() -> owner.workshop(client).open(this,false));
            directory(); return;
        }
        button(w - 82, 6, 34, 16, "目录", false, () -> { note = ""; show(Page.LIST); });
        if (page == Page.MOVE) {
            row(2, 0, h - 28, "保留原工地", true, () -> show(Page.FIELD));
            row(2, 1, h - 28, "确认调整", false, this::move);
            return;
        }
        row(5, 0, 28, "步骤", page == Page.GUIDE, () -> show(Page.GUIDE));
        if (project.home()) {
            row(5, 1, 28, "看成品", false, () -> client.setScreen(new HomeScreen(owner, this, project, number)));
        } else if (project.transport() || project.village()) {
            row(5, 1, 28, project.transport() ? "坐标工具" : "职业手册", false,
                    () -> client.setScreen(new RouteScreen(owner, this, project, number)));
        } else row(5, 1, 28, project.smelter() ? "分层图纸" : project.iron() || project.spawn() ? "现场" : "读数与图纸",
                page == Page.FIELD || page == Page.LAYOUT, () -> show(Page.FIELD));
        row(5, 2, 28, "备料", page == Page.STOCK, () -> show(Page.STOCK));
        row(5, 3, 28, "排错", page == Page.FAULTS || page == Page.FIX, () -> show(Page.FAULTS));
        row(5, 4, 28, "逐格建造", false, () -> client.setScreen(new BuildScreen(owner, project, number)));
        boolean active = active() != null;
        row(3, 0, h - 27, "工地 " + (number + 1) + " / " + SiteBook.SITES, false, () -> {
            select(project, (number + 1) % SiteBook.SITES);
            show(Page.GUIDE);
        });
        row(3, 1, h - 27, "返回游戏", false, this::close);
        row(3, 2, h - 27, active ? "暂停追踪" : "追踪工程", !active, () -> {
            if (active) { owner.stop(); close(); }
            else start(page == Page.FIX ? fault : null);
        }).active = active || !site.complete(project) || page == Page.FIX;
        switch (page) {
            case GUIDE -> steps();
            case FIELD -> field();
            case LAYOUT -> {
                row(3, 0, h - 51, "降低一层", false, () -> { layer--; show(page); }).active = layer > 0;
                row(3, 1, h - 51, "现场读数", false, () -> show(Page.FIELD));
                row(3, 2, h - 51, "升高一层", false, () -> { layer++; show(page); }).active = layer + 1 < lab.layers().size();
            }
            case STOCK -> {
                if (project.smelter()) gatherButton(1, 0);
            }
            case FAULTS -> faults();
            case FIX -> {
                row(2, 0, h - 51, "返回症状", false, () -> show(Page.FAULTS));
                row(2, 1, h - 51, active && active().fault == fault ? "已排除，接续工程" : "追踪这项故障",
                        true, () -> {
                    if (active() != null && active().fault == fault) {
                        active().fault = null;
                        fault = null;
                        changed(Page.GUIDE);
                    } else start(fault);
                });
            }
            default -> { }
        }
    }

    private boolean wrapGroups() {
        int budget = (w - 16) / groups.size() - 10;
        return groups.stream().anyMatch(title -> textRenderer.getWidth(title) > budget);
    }

    private void directory() {
        boolean wrap = wrapGroups();
        int columns = wrap ? (groups.size() + 1) / 2 : groups.size();
        for (int i = 0; i < groups.size(); i++) {
            int index = i;
            row(columns, i % columns, 28 + (i / columns) * 21, groups.get(i), i == group,
                    () -> { group = index; show(Page.LIST); });
        }
        int top = wrap ? 74 : 63;
        int row = (h - top - 45) / 3, len = (w - 16) / 2, i = 0;
        for (Project entry : owner.catalog) {
            if (!entry.group().equals(groups.get(group))) continue;
            boolean selected = owner.tracking != null && owner.tracking.project == entry;
            Button b = button(10 + (i % 2) * len, top + (i / 2) * row, len - 4, row - 6, entry.name(), selected, () -> {
                select(entry, selected && owner.tracking != null ? owner.tracking.number : 0);
                show(Page.GUIDE);
            });
            b.setTooltip(Tooltip.of(Text.literal(entry.summary())));
            i++;
        }
        if (owner.tracking != null) {
            row(2, 0, h - 28, "回到工程", false, () -> owner.open(owner.tracking));
            row(2, 1, h - 28, "暂停追踪", false, () -> { owner.stop(); close(); });
        }
    }

    private void steps() {
        boolean recorded = site.passed(site.phase) || site.replaced(site.phase);
        row(4, 0, h - 51, "上一步", false, () -> { site.phase--; changed(Page.GUIDE); }).active = site.phase > 0;
        row(4, 1, h - 51, recorded ? "撤销记录" : "确认此步", !recorded, () -> {
            if (recorded) site.undo();
            else site.confirm(project, false);
            changed(Page.GUIDE);
        });
        row(4, 2, h - 51, "用其他方案", false, () -> {
            site.confirm(project, true);
            changed(Page.GUIDE);
        }).active = !recorded;
        row(4, 3, h - 51, "下一步", false, () -> { site.phase++; changed(Page.GUIDE); })
                .active = site.phase + 1 < project.stages().size();
    }

    private void faults() {
        for (int i = 0; i < project.faults().size(); i++) {
            var issue = project.faults().get(i);
            row(2, i % 2, 78 + i / 2 * 24, issue.symptom(), issue == fault, () -> {
                fault = issue;
                show(Page.FIX);
            });
        }
        if (active() != null && active().fault != null)
            row(1, 0, h - 51, "结束排错", false, () -> {
                active().fault = null;
                fault = null;
                changed(Page.GUIDE);
            });
    }

    private void gatherButton(int count, int index) {
        boolean gathering = active() != null && active().gathering;
        row(count, index, h - 51, gathering ? "回到工地" : "去备料", false, () -> {
            active().gathering = !gathering;
            active().fault = null;
            owner.start(active());
            close();
        }).active = active() != null && active().bill != null;
    }

    private void field() {
        if (project.smelter()) {
            owner.plan();
            row(3, 0, h - 51, "设置原点", false, () -> mark(0));
            row(3, 1, h - 51, "旋转 90°", false, () -> {
                turns = (site.turns + 1) % 4;
                pending = site.origin;
                if (site.count() > 0 || site.phase > 0) show(Page.MOVE);
                else move();
            });
            gatherButton(3, 2);
        } else if (project.spawner()) {
            row(1, 0, h - 51, "标记笼子", false, () -> mark(0));
        } else if (project.spawn()) {
            row(3, 0, h - 51, "标记平台", false, () -> mark(0));
            row(3, 1, h - 51, "标记远端", false, () -> mark(1)).active = site.origin != null;
            row(3, 2, h - 51, "标记收尾区", false, () -> mark(2)).active = site.origin != null;
            if (project.id().equals("natural"))
                row(1, 0, h - 75, site.xp ? "收尾方式 · 玩家补刀拿经验" : "收尾方式 · 自动收集掉落物", false, () -> {
                    site.xp = !site.xp;
                    int keep = (1 << (project.stages().size() - 1)) - 1;
                    site.checked &= keep;
                    site.alternative &= keep;
                    changed(Page.FIELD);
                });
        } else if (project.iron()) {
            String other = project.id().equals("panic") ? "social" : "panic";
            row(2, 0, h - 51, "标记村民区", false, () -> mark(0));
            owner.catalog.stream().filter(p -> p.id().equals(other)).findFirst().ifPresent(p ->
                    row(2, 1, h - 51, "查看" + p.name(), false, () -> { select(p, 0); show(Page.GUIDE); }));
        } else row(1, 0, h - 51, "查看参考布局", false, () -> {
            lab = owner.layouts().get(project);
            show(Page.LAYOUT);
        });
    }

    private void mark(int index) {
        var target = SiteReader.target(client, project, owner.target(client));
        if (target == null) {
            note = project.spawner() ? "请先对准普通刷怪笼" : project.smelter() ? "对准成品箱或地面上表面"
                    : project.iron() ? "请对准床位旁的方块" : "请先对准平台上的方块";
            return;
        }
        if (index > 0) {
            if (index == 1) site.far = target;
            else site.exit = target;
            changed(Page.FIELD);
            return;
        }
        pending = target;
        turns = site.turns;
        if (site.origin != null && !target.equals(site.origin) && (site.count() > 0 || site.phase > 0)) show(Page.MOVE);
        else move();
    }

    private void move() {
        if (pending == null) {
            site.turns = turns;
            site.phase = site.checked = site.alternative = 0;
        } else if (site.origin == null) {
            site.origin = pending;
            site.turns = turns;
        } else site.relocate(pending, turns);
        if (active() != null) active().gathering = false;
        changed(Page.FIELD);
    }

    private void changed(Page next) {
        note = "";
        owner.book.save();
        if (active() != null) {
            if (site.complete(project)) owner.stop();
            else owner.start(active());
        }
        show(next);
    }

    private void start(Project.Fault issue) {
        var task = new Tracking(owner, project, number, site, issue);
        owner.book.save();
        if (owner.start(task)) close();
        else note = "请等世界同步完毕再追踪";
    }


    @Override public boolean keyPressed(int code, int scan, int modifiers) {
        if (owner.key.matchesKey(code, scan) || GuideClient.isDetailsKey(code, scan)) { close(); return true; }
        return super.keyPressed(code, scan, modifiers);
    }

    @Override public boolean shouldPause() { return true; }

    @Override public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        ctx.fill(0, 0, width, height, 0x8105100e);
        ctx.fill(x + 3, y + 4, x + w + 3, y + h + 4, 0x60000000);
        ctx.fill(x, y, x + w, y + h, 0xfa102925);
        ctx.drawBorder(x, y, w, h, LINE);
        ctx.fill(x, y, x + w, y + 2, GREEN);
        compass(ctx, x + 11, y + 10, GREEN);
        String heading = page == Page.LIST ? "进阶工程" : project.name();
        text(ctx, heading, 27, 11, w - 180, GREEN);
        String status = page == Page.LIST ? owner.book.status() : active() == null ?
                site.complete(project) ? "已记录全部步骤" : "浏览中" : "追踪中";
        right(ctx, status, page == Page.LIST ? w - 120 : w - 90, 11, MUTED);
        switch (page) {
            case LIST -> {
                if (!wrapGroups()) text(ctx, "选择要解决的问题 · 悬停查看用途", 12, 51, w - 24, MUTED);
                if (owner.tracking == null) {
                    text(ctx, "只在选择追踪后切换提示 · 原版 Java 1.21.1", 12, h - 35, w - 24, GREEN);
                    text(ctx, "每项可存三个工地。已有设备可直接进入排错。", 12, h - 19, w - 24, MUTED);
                } else text(ctx, "正在追踪  " + owner.tracking.project.name(), 12, h - 42, w - 24, GREEN);
            }
            case GUIDE -> drawGuide(ctx);
            case STOCK -> drawStock(ctx);
            case FIELD -> drawField(ctx);
            case LAYOUT -> drawLayout(ctx, mx - x, my - y);
            case FAULTS -> text(ctx, "选最接近的现象，再逐项排除", 12, 59, w - 24, GOLD);
            case FIX -> {
                text(ctx, fault.symptom(), 12, 59, w - 24, RED);
                text(ctx, fault.action(), 12, 79, w - 24, GOLD);
                lines(ctx, fault.check(), 12, 99, w - 24, 5, WHITE);
            }
            case MOVE -> {
                text(ctx, "调整工地将重新核对所有步骤", 12, 56, w - 24, GOLD);
                lines(ctx, "调整原点或朝向后，此工地的检查记录会清空。想保留记录可以切换至另一个工地。不会移动或拆除实际方块。",
                        12, 79, w - 24, 6, WHITE);
            }
        }
        if (!note.isEmpty()) {
            ctx.fill(x + 10, y + h - 69, x + w - 10, y + h - 54, INK);
            text(ctx, note, 12, h - 66, w - 24, RED);
        }
    }

    private void drawGuide(DrawContext ctx) {
        var stage = Tracking.stage(project, site);
        String mark = site.passed(site.phase) ? "已确认" : site.replaced(site.phase) ? "其他方案" : "待确认";
        text(ctx, (site.phase + 1) + " / " + project.stages().size() + "   " + stage.action(), 12, 56, w - 82, GOLD);
        right(ctx, mark, w - 12, 56, GREEN);
        int unit = (w - 20) / project.stages().size();
        for (int i = 0; i < project.stages().size(); i++) {
            int start = x + 11 + unit * i;
            ctx.fill(start, y + 71, start + unit - 3, y + 74, site.passed(i) ? GREEN :
                    site.replaced(i) ? MUTED : i == site.phase ? GOLD : LINE);
        }
        int dy = lines(ctx, stage.how(), 12, 83, w - 24, 4, WHITE);
        dy = lines(ctx, "验收  " + stage.test(), 12, dy + 6, w - 24, 3, GREEN);
        if (dy < h - 68) {
            String hint = active() != null && active().hint != null ? active().hint.action() : project.summary();
            if (site.complete(project)) hint = "已记录全部步骤，可随时撤销单步记录。";
            lines(ctx, hint, 12, dy + 5, w - 24, Math.max(1, (h - 60 - dy) / 11), MUTED);
        }
    }

    private void text(DrawContext c, String text, int dx, int dy, int max, int color) {
        String display = fit(textRenderer, text, max);
        c.drawText(textRenderer, display, x + dx, y + dy, color, false);
        if (!display.equals(text)) {
            var mx = client.mouse.getX() * width / client.getWindow().getWidth();
            var my = client.mouse.getY() * height / client.getWindow().getHeight();
            if (mx >= x + dx && mx < x + dx + max && my >= y + dy && my < y + dy + 11)
                setTooltip(Text.literal(text));
        }
    }

    private void right(DrawContext ctx, String text, int dx, int dy, int color) {
        text(ctx, text, dx - textRenderer.getWidth(text), dy, dx, color);
    }

    private int lines(DrawContext ctx, String value, int dx, int dy, int len, int max, int color) {
        for (int i = 0; i < max && !value.isEmpty(); i++) {
            String part = i == max - 1 ? value
                    : value.substring(0, wrapEnd(value, textRenderer.trimToWidth(value, len).length()));
            text(ctx, part, dx, dy, len, color);
            value = value.substring(part.length()).stripLeading();
            dy += 11;
        }
        return dy;
    }


    private void drawStock(DrawContext ctx) {
        int top = lines(ctx, project.supplies(), 12, 57, w - 24, 3, GOLD);
        if (!project.smelter() || active() == null || active().bill == null) {
            lines(ctx, project.summary(), 12, top + 10, w - 24, 3, WHITE);
            lines(ctx, project.smelter() ? "追踪后计算缺口。未定原点时按空地估算，设置后仅统计可见部件。" :
                    project.home() ? "点「看成品」旋转、剖开建筑。逐格建造的材料页按剩余放置量计数，脚手架另备。" :
                    project.transport() || project.village() ? "打开逐格建造的材料页可核对每种方块数量。另备实体、工具和试运行物资。" :
                    "按你的规模备料。水桶和工具可重复使用，已有成品无需重新合成。", 12, top + 53, w - 24, 3, MUTED);
            return;
        }
        var bill = active().bill;
        int dy = top + 4;
        String[] labels = {"部件", "就位", "调整", "未知", "随身", "制作"};
        for (int i = 0; i < labels.length; i++) text(ctx, labels[i], 12 + (w - 24) / 6 * i, dy, 42, MUTED);
        drawLine(ctx, dy + 13, "漏斗", bill.hoppers());
        drawLine(ctx, dy + 26, "箱子", bill.chests());
        drawLine(ctx, dy + 39, "熔炉", bill.furnaces());
        text(ctx, "还缺  铁锭 " + bill.iron() + "    木板 " + bill.planks() + "    圆石 " + bill.stone(), 12, dy + 56, w - 24, GREEN);
        String basis = site.origin == null ? "按空地估算" : active().gathering ? "按上次检查" : "按可见部件";
        text(ctx, basis + " · 箱数含漏斗用料，未知格未扣料", 12, dy + 72, w - 24, MUTED);
    }

    private void drawLine(DrawContext ctx, int dy, String name, Survey.Line line) {
        text(ctx, name, 12, dy, 42, WHITE);
        int[] values = {line.installed(), line.adjust(), line.unknown(), line.have(), line.make()};
        for (int i = 0; i < values.length; i++)
            text(ctx, String.valueOf(values[i]), 12 + (w - 24) / 6 * (i + 1), dy, 40, i == 4 ? GOLD : WHITE);
    }

    private void drawField(DrawContext ctx) {
        var track = active();
        if (project.smelter()) { drawPlan(ctx, track); return; }
        String title = track == null ? "追踪后显示读数" : track.reading.isEmpty() ? "对准相关部件查看读数" : track.reading;
        if (track != null && !track.restriction.isEmpty()) title = track.restriction;
        text(ctx, title, 12, 56, w - 24, GOLD);
        if (project.spawn()) {
            String from = project.spawner() ? "笼中心" : "最近点";
            text(ctx, from + "   " + point(site.origin, track == null ? null : track.near), 12, 74, w - 24, WHITE);
            if (!project.spawner()) {
                text(ctx, "最远点   " + point(site.far, track == null ? null : track.far), 12, 89, w - 24, WHITE);
                text(ctx, "收尾区   " + point(site.exit, track == null ? null : track.exit), 12, 104, w - 24, WHITE);
            }
            String guide = track == null || track.distance.isEmpty() ? project.spawner() ?
                    "对准普通刷怪笼并标记，默认激活范围约 16 格。" : "分别瞄准要核对的位置，标记脚下方块。" : track.distance;
            if (track != null && !track.restriction.isEmpty()) {
                guide = "先核对上面的环境限制，再试产。";
            } else if (track != null) {
                String trial = Checks.towerTrial(project, site.xp, track.near, track.far, track.exit);
                if (!trial.isEmpty()) {
                    text(ctx, guide, 12, 122, w - 24, GREEN);
                    text(ctx, trial, 12, 136, w - 24, WHITE);
                    return;
                }
            }
            lines(ctx, guide, 12, 122, w - 24, 2, GREEN);
        } else if (project.iron()) {
            text(ctx, "村民区  " + (site.origin == null ? "请对准床旁方块标记" : coordinate(site.origin)), 12, 74, w - 24, WHITE);
            text(ctx, track == null ? "追踪后对准躺下的成年村民" : track.slept, 12, 90, w - 24, GREEN);
            lines(ctx, "只记录标记点 12 格内、准星指到且可见的成年村民。记录保留一个游戏日，暂停后清空。看不到村民内部记忆，请自行核对。",
                    12, 109, w - 24, 4, MUTED);
        } else {
            String check = switch (project.id()) {
                case "crafter" -> "追踪后打开合成器，核对九格铁锭和禁用格。关闭容器后停止读取。";
                case "sorter" -> "追踪后打开过滤漏斗核对首格与四个填充槽。比较器后第一格红石粉应从 2 升到 3 再回 2。";
                default -> "对准红石粉、漏斗、中继器或阳光探测器后打开此页。短脉冲可能错过，可以改用拉杆或指示灯逐段测试。";
            };
            int down = lines(ctx, check, 12, 79, w - 24, 4, WHITE);
            lines(ctx, "本步验收  " + Tracking.stage(project, site).test(), 12, down + 10, w - 24, 3, GREEN);
        }
    }

    private String coordinate(Blueprint.Pos pos) {
        return client.hasReducedDebugInfo() ? "已标记" : pos.display();
    }

    private String point(Blueprint.Pos pos, Double distance) {
        if (pos == null) return "未标记";
        return coordinate(pos) + (distance == null ? "" : "     " + Checks.format(distance));
    }

    private void drawLayout(DrawContext ctx, int mx, int my) {
        var current = lab.layers().get(layer);
        int rows = current.rows().size(), columns = current.rows().getFirst().length();
        int region = h - 168;
        int size = Math.min(29, Math.min((w - 24) / columns, region / rows));
        int left = (w - columns * size) / 2;
        int top = 69 + (region - rows * size) / 2;
        String level = current.y() > 0 ? "+" + current.y() : String.valueOf(current.y());
        text(ctx, "俯视 · 上北右东   高度 " + level, 12, 54, w - 92, GOLD);
        right(ctx, (layer + 1) + " / " + lab.layers().size(), w - 12, 54, GREEN);
        String hover = "";
        for (int j = 0; j < rows; j++) for (int i = 0; i < columns; i++) {
            int dx = left + i * size, dy = top + j * size;
            int x0 = x + dx, y0 = y + dy, x1 = x0 + size - 1, y1 = y0 + size - 1;
            String code = current.rows().get(j).substring(i, i + 1);
            var s = owner.layouts().legend().get(code);
            if (s == null) {
                ctx.drawBorder(x0, y0, size - 1, size - 1, 0xff24413c);
                continue;
            }
            int colour = switch (s.style()) {
                case "power" -> 0xff7c3830;
                case "wire" -> 0xff684642;
                case "storage" -> 0xff365774;
                case "base" -> 0xff46524e;
                case "crop" -> 0xff42703b;
                default -> 0xff306155;
            };
            ctx.fill(x0, y0, x1, y1, colour);
            switch (s.edge()) {
                case "east" -> ctx.fill(x1 - 2, y0 + 2, x1, y1 - 2, GOLD);
                case "west" -> ctx.fill(x0, y0 + 2, x0 + 2, y1 - 2, GOLD);
                case "north" -> ctx.fill(x0 + 2, y0, x1 - 2, y0 + 2, GOLD);
                case "south" -> ctx.fill(x0 + 2, y1 - 2, x1 - 2, y1, GOLD);
            }
            ctx.drawText(textRenderer, s.glyph(), x0 + (size - textRenderer.getWidth(s.glyph())) / 2,
                    y0 + (size - 8) / 2, WHITE, true);
            if (mx >= dx && mx < dx + size && my >= dy && my < dy + size) {
                ctx.drawBorder(x0, y0, size - 1, size - 1, WHITE);
                hover = (lab.x() + i) + "  " + current.y() + "  " + (lab.z() + j) + "    " + s.meaning();
            }
        }
        text(ctx, hover.isEmpty() ? "悬停查看部件 · 金边标方向 · 下层需支撑" : hover, 12, h - 94, w - 24, GREEN);
        lines(ctx, current.how(), 12, h - 78, w - 24, 2, WHITE);
    }

    private void drawPlan(DrawContext ctx, Tracking track) {
        var plan = owner.plan();
        var view = track == null || site.origin == null || track.gathering ? null : track.survey;
        String origin = site.origin == null ? "请先对准成品箱或地面上表面" : "原点 " + coordinate(site.origin);
        text(ctx, origin, 12, 55, w - 107, WHITE);
        right(ctx, "正面朝" + Face.SOUTH.turn(site.turns).text, w - 12, 55, GREEN);
        int cell = (w - 50) / 2;
        for (int row = 0; row < 5; row++)
            text(ctx, "+" + (4 - row), 12, 73 + 16 * row, 22, MUTED);
        for (int i = 0; i < plan.steps().size(); i++) {
            var part = plan.steps().get(i);
            int left = 36 + part.pos().get(0) * cell, top = 73 + (4 - part.pos().get(1)) * 16;
            boolean next = view != null && view.next() == i;
            ctx.fill(x + left, y + top - 3, x + left + cell - 2, y + top + 11, next ? 0xff395748 : 0xff1e3c36);
            String status = view == null ? "" : "  " + view.cells().get(i).label;
            text(ctx, part.name() + " · " + part.face(site.turns).text + status, left + 4, top, cell - 9,
                    next ? GOLD : view != null && view.cells().get(i) == Survey.Status.FIT ? GREEN : WHITE);
        }
        String hint = track != null && track.hint != null ? track.hint.action() : "面向成品箱 · 右列为燃料通路";
        text(ctx, hint, 12, 154, w - 24, GOLD);
        if (h >= 244) text(ctx, "高度 +0 至 +4 · 潜行对准接收端放置漏斗", 12, 171, w - 24, MUTED);
    }
}
