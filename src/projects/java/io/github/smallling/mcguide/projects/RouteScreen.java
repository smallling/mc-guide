package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.world.World;

import static io.github.smallling.mcguide.client.GuideUi.*;
import static io.github.smallling.mcguide.projects.Blueprint.Pos;

/** Reference tools. No progress writes, no automatic tracking and no request to the server. */
final class RouteScreen extends Screen {
    private final ProjectScreen parent;
    private final ProjectsClient owner;
    private final Project project;
    private final Progress hall;
    private int bay;
    private int x, y, w, h, page, slot, job;
    private boolean surface, masked, loaded;
    private String inputX = "", inputZ = "", length = "16";
    private String message = "";
    private TextFieldWidget first, second;
    private BuildPlan rail, ice;

    RouteScreen(ProjectsClient owner, ProjectScreen parent, Project project, int slot) {
        super(Text.literal(project.transport() ? "下界交通工具" : "村民交易手册"));
        this.parent = parent;
        this.owner = owner;
        this.project = project;
        this.slot = slot;
        hall = project.id().equals("trade_hall") ? owner.book.get(project, slot) : null;
        job = TradeGuide.index(project.id());
        page = project.clinic() ? 3 : project.id().equals("emerald_exchange") ? 1 : 0;
    }

    @Override protected void init() {
        w = Math.min(width - 12, 426);
        h = Math.min(height - 12, 272);
        x = (width - w) / 2;
        y = (height - h) / 2;
        if (client.hasReducedDebugInfo() && !masked) {
            owner.links.clear();
            inputX = inputZ = "";
            if (page == 0) first = second = null;
        }
        masked = client.hasReducedDebugInfo();
        if (project.transport() && !loaded) {
            surface = !in(World.NETHER);
            if (canUsePosition()) current();
            loaded = true;
        }
        show(page);
    }

    @Override public void tick() {
        if (client.world == null || client.player == null || !client.player.isAlive() || owner.book == null) {
            client.setScreen(null);
        } else if (project.transport() && masked != client.hasReducedDebugInfo()) {
            // Do not carry a previously visible coordinate into a reduced-debug session.
            owner.links.clear();
            inputX = inputZ = "";
            if (page == 0) first = second = null;
            masked = client.hasReducedDebugInfo();
            show(page);
        }
    }

    @Override public void close() {
        client.setScreen(owner.book == null ? null : parent);
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (!(getFocused() instanceof TextFieldWidget)
                && (owner.key.matchesKey(key, scan) || GuideClient.isDetailsKey(key, scan))) {
            client.setScreen(null);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private boolean in(net.minecraft.registry.RegistryKey<World> dimension) {
        return client.world != null && client.world.getRegistryKey().equals(dimension);
    }

    private boolean canUsePosition() {
        return client.player != null && !client.hasReducedDebugInfo() && (in(World.OVERWORLD) || in(World.NETHER));
    }

    private void current() {
        if (!canUsePosition()) return;
        surface = in(World.OVERWORLD);
        inputX = Integer.toString(client.player.getBlockX());
        inputZ = Integer.toString(client.player.getBlockZ());
    }

    private Button button(int left, int top, int len, String name, boolean selected, Runnable press) {
        return addDrawableChild(new Button(x + left, y + top, len, 18, name, selected, press));
    }

    private Button row(int n, int col, int top, String name, boolean selected, Runnable press) {
        int len = (w - 16) / n;
        return button(10 + col * len, top, len - 4, name, selected, press);
    }

    private TextFieldWidget input(int dx, int dy, int len, String label, String value) {
        var box = new TextFieldWidget(textRenderer, x + dx, y + dy, len, 16, Text.literal(label));
        box.setMaxLength(10);
        box.setTextPredicate(s -> s.matches("-?[0-9]*"));
        box.setText(value);
        return addDrawableChild(box);
    }

    private void show(int next) {
        if (first != null && page == 0) {
            inputX = first.getText();
            inputZ = second.getText();
        } else if (first != null) length = first.getText();
        first = second = null;
        clearChildren();
        setFocused(null);
        page = next;
        message = "";
        button(w - 81, 6, 71, "返回工程", false, this::close);
        String[] tabs = project.transport() ? new String[]{"坐标换算", "门对核查", "线路用料"}
                : hall != null ? new String[]{"职业表", "绿宝石", "选书补货", "救治", "分配工位"}
                : new String[]{"职业表", "绿宝石", "选书补货", "救治"};
        for (int i = 0; i < tabs.length; i++) {
            int target = i;
            row(tabs.length, i, 30, tabs[i], page == i, () -> show(target));
        }
        if (project.village()) {
            if (page == 4) {
                for (int i = 0; i < 3; i++) {
                    int seat = i;
                    row(3, i, 70, (i + 1) + " · " + (hall.job(i) == null ? "任选" : hall.job(i).station()),
                            i == bay, () -> { bay = seat; show(4); });
                }
                for (int i = 0; i < TradeGuide.JOBS.size(); i++) {
                    var choice = TradeGuide.JOBS.get(i);
                    row(5, i % 5, 97 + i / 5 * 21, choice.name(), choice == hall.job(bay), () -> assign(choice));
                }
                row(5, 3, 139, "任选", hall.job(bay) == null, () -> assign(null));
                row(1, 0, h - 29, "查看这组图纸", false,
                        () -> client.setScreen(new BuildScreen(owner, project, slot)));
            } else if (page == 0) {
                for (int i = 0; i < TradeGuide.JOBS.size(); i++) {
                    int index = i;
                    row(5, i % 5, 55 + (i / 5) * 21, TradeGuide.JOBS.get(i).name(), i == job,
                            () -> { job = index; show(0); });
                }
            } else if (page == 1) {
                for (int i = 0; i < 3; i++) {
                    int index = i;
                    row(3, i, h - 30, TradeGuide.JOBS.get(i).name() + "工位", false, () -> { job = index; show(0); });
                }
            }
            return;
        }
        if (page == 0) {
            row(2, 0, 57, surface ? "主世界 → 下界" : "下界 → 主世界", true,
                    () -> { surface = !surface; show(0); });
            row(2, 1, 57, "取脚下坐标", false, () -> {
                if (canUsePosition()) { first = second = null; current(); show(0); }
            }).active = canUsePosition();
            first = input(27, 86, w / 2 - 42, "X 坐标", inputX);
            second = input(w / 2 + 20, 86, w / 2 - 36, "Z 坐标", inputZ);
            row(1, 0, h - 30, "核对门口实测位置", false, () -> show(1));
        } else if (page == 1) {
            for (int i = 0; i < SiteBook.SITES; i++) {
                int index = i;
                row(SiteBook.SITES, i, 57, "门对 " + (i + 1), slot == i, () -> { slot = index; show(1); });
            }
            row(2, 0, h - 30, "记录当前门口", true, () -> {
                if (!canUsePosition()) return;
                var p = client.player.getBlockPos();
                owner.links.mark(slot, in(World.OVERWORLD), new Pos(p.getX(), p.getY(), p.getZ()));
                show(1);
                message = "已记脚下位置。到另一端重新按 B 选择同一门对。";
            }).active = canUsePosition();
            row(2, 1, h - 30, "清空这一对", false, () -> {
                owner.links.forget(slot);
                show(1);
                message = "本对已清空，建造工地不变。";
            }).active = !masked && (owner.links.get(slot, true) != null || owner.links.get(slot, false) != null);
        } else {
            first = input(99, 60, w - 115, "直线路面格数", length);
            row(3, 0, h - 30, "16 格", false, () -> first.setText("16"));
            row(3, 1, h - 30, "64 格", false, () -> first.setText("64"));
            row(3, 2, h - 30, "128 格", false, () -> first.setText("128"));
            if (rail == null) {
                rail = linePlan("rail_line");
                ice = linePlan("ice_line");
            }
        }
    }

    private void assign(TradeGuide.Job choice) {
        if (owner.book == null || owner.book.get(project, slot) != hall) return;
        hall.assign(bay, choice);
        owner.book.save();
        show(4);
    }

    private BuildPlan linePlan(String id) {
        return BuildPlan.create(owner.catalog.stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow(), false);
    }

    @Override public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        ctx.fill(0, 0, width, height, 0x8105100e);
        ctx.fill(x, y, x + w, y + h, 0xfa102925);
        ctx.drawBorder(x, y, w, h, LINE);
        ctx.fill(x, y, x + w, y + 2, GREEN);
        compass(ctx, x + 11, y + 10, GREEN);
        ctx.drawText(textRenderer, fit(textRenderer, getTitle().getString() + "   ·   " + project.name(), w - 118),
                x + 27, y + 11, GREEN, false);
        if (client.world == null || client.player == null) return;
        if (project.village()) village(ctx);
        else if (page == 0) convert(ctx);
        else if (page == 1) pairs(ctx);
        else costs(ctx);
    }

    private void line(DrawContext ctx, String text, int top, int color) {
        paragraph(ctx, text, top, color, 1);
    }

    private void paragraph(DrawContext ctx, String text, int top, int color, int lines) {
        String full = text;
        for (int i = 0; i < lines && !text.isEmpty(); i++) {
            int end = wrapEnd(text, textRenderer.trimToWidth(text, w - 24).length());
            String part = i + 1 == lines ? text : text.substring(0, end);
            String display = fit(textRenderer, part, w - 24);
            ctx.drawText(textRenderer, display, x + 12, y + top, color, false);
            if (!display.equals(part)) {
                double mx = client.mouse.getX() * width / client.getWindow().getWidth();
                double my = client.mouse.getY() * height / client.getWindow().getHeight();
                if (mx >= x + 10 && mx <= x + w - 10 && my >= y + top && my < y + top + 11) setTooltip(Text.literal(full));
            }
            text = text.substring(part.length()).stripLeading();
            top += 11;
        }
    }

    private void convert(DrawContext ctx) {
        ctx.drawText(textRenderer, "X", x + 12, y + 90, WHITE, false);
        ctx.drawText(textRenderer, "Z", x + w / 2 + 6, y + 90, WHITE, false);
        try {
            var result = PortalLinks.convert(surface, Integer.parseInt(first.getText()), Integer.parseInt(second.getText()));
            line(ctx, result == null ? "输入或候选点超出默认世界边界" :
                    (surface ? "下界" : "主世界") + "候选   " + result.display(), 116, result == null ? RED : GOLD);
        } catch (NumberFormatException invalid) {
            line(ctx, "请在 X 和 Z 各填一个有效的整数方块坐标", 116, RED);
        }
        line(ctx, (surface ? "X、Z 除以 8，负数向下取整" : "X、Z 乘以 8，按方块估算") + "。Y 不缩放。", 136, WHITE);
        paragraph(ctx, canUsePosition() ? "点击上方方向可切换。站在安全门口记录两端，实际链接还受高度、邻门和服主边界影响。"
                : "此处仅能手动换算。服务器隐藏坐标时不读取脚下位置，也不保留已记录的门口。", 154, MUTED, 3);
    }

    private String endpoint(boolean overworld) {
        Pos point = owner.links.get(slot, overworld);
        return (overworld ? "主世界" : "下界") + "门口   " + (point == null ? "未记录" : point.display());
    }

    private void pairs(DrawContext ctx) {
        if (client.hasReducedDebugInfo()) {
            paragraph(ctx, "服务器隐藏坐标。门对已清空，无法使用脚下定位。", 90, GOLD, 3);
            return;
        }
        line(ctx, endpoint(true), 85, WHITE);
        line(ctx, endpoint(false), 100, WHITE);
        line(ctx, owner.links.comparison(slot, true), 119, GREEN);
        line(ctx, owner.links.comparison(slot, false), 134, GREEN);
        paragraph(ctx, !message.isEmpty() ? message : "仅本次连接。站在门口记录，过门后再打开同一门对。偏差只作参考，须双向实测。", 154, GOLD, 3);
    }

    private void costs(DrawContext ctx) {
        line(ctx, "直线路面格数", 64, WHITE);
        try {
            var span = PortalLinks.Span.of(Integer.parseInt(first.getText()));
            int full = span.full();
            line(ctx, full + " 个整段 × 16 格   ·   另有 " + span.tail() + " 格未计材料", 88, GOLD);
            var r = rail.materials(0);
            var i = ice.materials(0);
            line(ctx, "铁路   普通轨 " + full * r.get("铁轨") + "   动力轨 " + full * r.get("动力铁轨"), 106, GREEN);
            line(ctx, "红石块 " + full * r.get("红石块") + "   实心块 " + full * r.get("实心建材")
                    + "   荧石 " + full * r.get("荧石"), 120, WHITE);
            line(ctx, "冰道   蓝冰 " + full * i.get("蓝冰") + "   实心块 " + full * i.get("实心建材"), 138, GREEN);
            line(ctx, "荧石 " + full * i.get("荧石"), 152, WHITE);
        } catch (IllegalArgumentException invalid) {
            line(ctx, "请填写默认世界范围内的非负整数", 90, RED);
        }
        paragraph(ctx, "两种路线分别估算，只算完整直段。余段、站台、分岔和临时支撑需另备。", 168, MUTED, 2);
    }

    private void village(DrawContext ctx) {
        if (page == 4) {
            line(ctx, "工地 " + (slot + 1) + "   ·   先选摊位，再为这间选择职业", 55, GOLD);
            var chosen = hall.job(bay);
            String status = chosen == null ? "接受任意职业方块" : chosen.name() + "用" + chosen.station();
            line(ctx, "第 " + (bay + 1) + " 间   ·   " + status, 165, GREEN);
            line(ctx, "选择会更新用料和逐格检查，已建部分需自行复核。", 180, MUTED);
        } else if (page == 0) {
            var j = TradeGuide.JOBS.get(job);
            line(ctx, j.name() + "   ·   " + j.station() + "     " + (job + 1) + " / 13", 124, GOLD);
            line(ctx, "卖给他   " + j.buys(), 140, WHITE);
            line(ctx, "向他买   " + j.sells(), 154, WHITE);
            paragraph(ctx, j.tip(), 171, GREEN, 3);
            line(ctx, "默认规则各等级示例，实际以交易窗口为准。", h - 17, MUTED);
        } else if (page == 1) {
            entry(ctx, 60, "先做一笔小单", "木头做木棍试制箭师。农民只卖多余作物，石匠先带黏土球。");
            entry(ctx, 105, "按现价轮换", "追踪工程后打开交易窗口，查看报价和库存。把绿宝石留给书、工具和护甲。");
            entry(ctx, 149, "遇到红叉", "留在附近等工作时段，检查本人能接触的工位。每天最多补货两次。");
        } else if (page == 2) {
            entry(ctx, 60, "默认规则   ·   先选书再锁定", "普通世界可在工作时间拆放未成交者的讲台。认准修补后再成交，第一次交易就会锁定。");
            entry(ctx, 112, "实验性交易再平衡   ·   先问服主", "培养沼泽型图书管理员到大师。仅搬进沼泽不会改变既有类型。");
            entry(ctx, 164, "售罄和补货", "先核对书与绿宝石数量。红叉要等本人工作补货，每天最多两次，Java 版不要求床。");
        } else {
            entry(ctx, 60, "先查难度   ·   " + clinicWarning(), "优先找现有僵尸村民。主动转化仅限困难，由僵尸击杀。先遮阳、隔离，别用贵重村民试错。");
            entry(ctx, 112, "只留患者   ·   先虚弱再给金苹果", "移除普通僵尸。从安全距离投喷溅型虚弱药水，再对患者使用普通金苹果，看抖动和红色粒子。");
            entry(ctx, 164, "等候约 3 至 5 分钟", "保持区块运转，康复后才开门。回工位核价，同一人重复治疗不叠加永久折扣。");
        }
    }

    private String clinicWarning() {
        return switch (client.world.getDifficulty()) {
            case PEACEFUL -> "和平会移除患者";
            case EASY -> "简单不会转化";
            case NORMAL -> "普通有一半死亡风险";
            case HARD -> "困难可选转化";
        };
    }

    private void entry(DrawContext ctx, int top, String title, String body) {
        line(ctx, title, top, GOLD);
        paragraph(ctx, body, top + 14, WHITE, 3);
    }
}
