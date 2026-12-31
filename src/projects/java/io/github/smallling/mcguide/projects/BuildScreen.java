package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import static io.github.smallling.mcguide.projects.ProjectionView.*;

import static io.github.smallling.mcguide.client.GuideUi.*;
import static io.github.smallling.mcguide.projects.Blueprint.Pos;

/** North-up, rotatable plan viewer. Browsing moves a preview, never the active game cursor. */
final class BuildScreen extends Screen {
    private enum Page { BUILD, MATERIALS, SECTIONS, PROJECTION, TRIAL, CHANGE }
    private enum Scope { FROM, TOTAL, LAYER }

    private final ProjectsClient owner;
    private final Project project;
    private final int slot;
    private final Progress site;
    private final List<Integer> sections = new ArrayList<>();
    private BuildPlan plan;
    private Page page = Page.BUILD;
    private int x, y, w, h, index, turns, part;
    private int mouseX, mouseY;
    private Pos origin;
    private boolean xp;
    private BuildMark pending;
    private String note = "";
    private List<PackList.Row> materials;
    private Scope scope = Scope.FROM;
    private boolean shortOnly;
    private int materialLayer;
    private ProjectionView draft;
    private Projection.Counts survey;
    private BuildProbe.Reading reading;
    private Grid grid;

    BuildScreen(ProjectsClient owner, Project project, int slot) {
        super(Text.literal("逐格建造 · " + project.name()));
        this.owner = owner;
        this.project = project;
        this.slot = slot;
        site = owner.book.get(project, slot);
        draft = site.view();
        var saved = site.construction;
        xp = project.id().equals("natural") && site.xp;
        if (saved != null) {
            origin = saved.origin();
            turns = saved.turns();
            index = saved.index();
            if (saved.xp() != xp) {
                pending = BuildMark.at(origin, turns, 0, xp);
                xp = saved.xp();
                page = Page.CHANGE;
            }
        }
        loadPlan();
        if (active()!=null && active().trialStart!=null) {
            var temporary=active().mark();
            origin=temporary.origin();
            turns=temporary.turns();
            index=temporary.index();
            page=Page.TRIAL;
        }
    }

    void preview(int step, boolean materialsOnly) {
        if (step>=0) index=plan.clamp(step);
        part=0;
        materialLayer=billLayer();
        page=materialsOnly?Page.MATERIALS:Page.BUILD;
    }

    int previewTurns() { return turns; }

    private void loadPlan() {
        var run = active();
        plan = run != null && run.mark().xp() == xp ? run.plan : BuildPlan.create(project, xp, site);
        sections.clear();
        for (int i = 0; i >= 0; i = plan.section(i, 1)) sections.add(i);
    }

    private BuildRun active() {
        return owner.tracking != null && owner.tracking.site == site ? owner.tracking.build : null;
    }

    @Override protected void init() {
        w = Math.min(width - 12, 470);
        h = Math.min(height - 12, 292);
        x = (width - w) / 2;
        y = (height - h) / 2;
        show(page);
    }

    private boolean connected() {
        return client != null && client.world != null && client.player != null && client.player.isAlive()
                && owner.book != null && owner.book.get(project, slot) == site;
    }

    @Override public void tick() {
        if (!connected()) { close(); return; }
        if (page == Page.MATERIALS && client.getServer() == null && client.player.age % 10 == 0
                && !materials.equals(bill())) show(page);
    }

    private Button button(int left, int top, int len, int height, String text, boolean selected, Runnable action) {
        return addDrawableChild(new Button(x + left, y + top, len, height, text, selected, () -> {
            if (!connected()) { close(); return; }
            try { action.run(); }
            catch (RuntimeException | LinkageError failure) { owner.failed(failure); close(); }
        }));
    }

    private Button row(int count, int position, int top, String label, boolean selected, Runnable action) {
        int len = (w - 16) / count;
        return button(10 + len * position, top, len - 4, 18, label, selected, action);
    }

    private void show(Page target) {
        page = target;
        clearChildren();
        setFocused(null);
        var run = active();
        button(w - 44, 6, 34, 16, "关闭", false, this::close);
        if (page==Page.TRIAL) {
            if (run==null || run.trialStart==null) { close(); return; }
            trialButtons(run);
            return;
        }
        if (page!=Page.CHANGE) button(w-(project.home()?198:148),6,36,16,"工坊",false,() -> {
            var work=owner.workshop(client);
            work.classic(project,slot,xp,origin,turns,index);
            work.open(this,false);
        });
        if (project.home() && page!=Page.CHANGE) button(w-158,6,46,16,"看成品",false,
                () -> client.setScreen(new HomeScreen(owner,this,project,slot)));
        button(w - 108, 6, 60, 16, run == null ? "工程指南" : "暂停返回", false, () -> {
            if (run != null) owner.stop();
            client.setScreen(new ProjectScreen(owner, project, slot));
        });
        if (page == Page.CHANGE) {
            row(2, 0, h - 28, "保留书签", false, () -> {
                pending = null;
                show(Page.BUILD);
            });
            row(2, 1, h - 28, "确认调整", true, () -> set(pending));
            return;
        }
        row(5, 0, 28, origin == null ? "标记原点" : "重设原点", false, () -> anchor(false));
        row(5, 1, 28, "右转 90°", false, () -> {
            int next = (turns + 1) % 4;
            if (origin == null) {
                turns = next;
                go(index);
            } else propose(BuildMark.at(origin, next, 0, xp));
        });
        row(5, 2, 28, "全息投影", page == Page.PROJECTION, () -> {
            draft = site.view();
            toggle(Page.PROJECTION);
        });
        row(5, 3, 28, "材料清单", page == Page.MATERIALS, () -> {
            scope = Scope.FROM;
            shortOnly = false;
            materialLayer = page == Page.PROJECTION ? draft.height(plan, cursor()) : billLayer();
            toggle(Page.MATERIALS);
        });
        row(5, 4, 28, "施工段落", page == Page.SECTIONS, () -> toggle(Page.SECTIONS));
        if (page == Page.PROJECTION) {
            projectionButtons();
            return;
        }
        if (page == Page.SECTIONS || page == Page.MATERIALS) {
            if (page == Page.MATERIALS) {
                materials = bill();
                row(4, 0, 50, "从此步起", scope==Scope.FROM, () -> scope(Scope.FROM));
                row(4, 1, 50, "图纸总量", scope==Scope.TOTAL, () -> scope(Scope.TOTAL));
                row(4, 2, 50, "单层 Y"+materialLayer, scope==Scope.LAYER, () -> scope(Scope.LAYER));
                row(4, 3, 50, "只看缺口", shortOnly, () -> { shortOnly=!shortOnly; scope(scope); });
            }
            int perPage = perPage();
            int size = page == Page.MATERIALS ? materials.size() : sections.size();
            part = Math.clamp(part, 0, Math.max(0, (size - 1) / perPage));
            row(3, 0, h - 27, "上一页", false, () -> { part--; show(page); }).active = part > 0;
            row(3, 1, h - 27, "返回逐格", true, () -> go(index));
            row(3, 2, h - 27, "下一页", false, () -> { part++; show(page); })
                    .active = (part + 1) * perPage < size;
            if (page == Page.SECTIONS) {
                for (int i = part * perPage; i < Math.min(sections.size(), (part + 1) * perPage); i++) {
                    int offset = i % perPage, start = sections.get(i);
                    var section = plan.at(start).section();
                    row(2, offset % 2, 68 + 21 * (offset / 2), (i + 1) + "  " + section.title(),
                            section == cell().section(), () -> go(start));
                }
            }
            return;
        }
        grid = new Grid();
        reading = origin == null || !connected() ? null : BuildProbe.inspect(client, cell(), pos(), turns);
        int back = plan.section(index, -1), ahead = plan.section(index, 1);
        row(4, 0, h - 49, "上一段", false, () -> go(back)).active = back >= 0;
        row(4, 1, h - 49, "上一格", false, () -> go(index - 1)).active = index > 0;
        row(4, 2, h - 49, "下一格", false, () -> go(index + 1)).active = index < plan.length() - 1;
        row(4, 3, h - 49, "下一段", false, () -> go(ahead)).active = ahead >= 0;
        boolean marked = site.construction != null;
        boolean same = marked && site.construction.index() == index;
        row(3, 0, h - 27, run == null ? "返回游戏" : "暂停追踪", false, () -> {
            if (run != null) owner.stop();
            close();
        });
        row(3, 1, h - 27, marked && !same ? "回到书签" : "从头查看", false,
                () -> go(marked && !same ? site.construction.index() : 0)).active = index > 0 || marked && !same;
        boolean check = cell().tile() == Tile.CHECK;
        String label = origin == null ? "标记并追踪" : !same ? "从此格追踪" : run == null ? "继续建造" :
                !check ? "返回施工" : index == plan.length() - 1 ? "结束逐格" : "已确认，继续";
        row(3, 2, h - 27, label, true, () -> {
            if (origin == null) anchor(true);
            else if (run != null && same && check) {
                if (index + 1 < plan.length()) start(index + 1);
                else {
                    owner.stop();
                    client.setScreen(new ProjectScreen(owner, project, slot));
                }
            } else start(index);
        });
    }

    private int perPage() {
        return page==Page.MATERIALS ? Math.max(1,(h-157)/15) : 2 * Math.max(1,(h-104)/21);
    }

    private int cursor() {
        return site.construction == null ? index : site.construction.index();
    }

    private int billLayer() {
        return site.view().enabled() && (site.view().mode()==Mode.SINGLE || site.view().mode()==Mode.BELOW)
                ? site.view().height(plan,cursor()) : cell().at().y();
    }

    private Projection scan() { return active()==null ? null : active().projection; }

    private void scope(Scope next) {
        scope=next;
        part=0;
        show(Page.MATERIALS);
    }

    private List<PackList.Row> bill() {
        var rows=PackList.calculate(plan,scope==Scope.FROM?index:0,scope==Scope.LAYER?materialLayer:null,
                scope==Scope.TOTAL?null:scan(),PackList.read(client.player.getInventory()));
        return shortOnly?rows.stream().filter(row->row.shortfall()>0).toList():rows;
    }

    private void edit(ProjectionView next) {
        draft=next;
        note="";
        show(Page.PROJECTION);
    }

    private void projectionButtons() {
        int y=draft.height(plan,cursor());
        survey=scan()==null?null:scan().counts(draft,cursor());
        row(4,0,66,"整座投影",draft.mode()==Mode.ALL,()->edit(draft.mode(Mode.ALL,y)));
        row(4,1,66,"跟随步骤",draft.mode()==Mode.FOLLOW,()->edit(draft.mode(Mode.FOLLOW,y)));
        row(4,2,66,"单层投影",draft.mode()==Mode.SINGLE,()->edit(draft.mode(Mode.SINGLE,y)));
        row(4,3,66,"逐层累积",draft.mode()==Mode.BELOW,()->edit(draft.mode(Mode.BELOW,y)));
        row(3,0,88,"降低一层",false,()->edit(draft.shift(plan,cursor(),-1))).active=y>plan.min().y();
        row(3,1,88,"回到施工层",false,()->edit(draft.mode(Mode.SINGLE,plan.at(cursor()).at().y())));
        row(3,2,88,"升高一层",false,()->edit(draft.shift(plan,cursor(),1))).active=y<plan.max().y();
        row(3,0,110,"显示图纸",draft.filter()==Filter.PLAN,()->edit(draft.filter(Filter.PLAN)));
        row(3,1,110,"只看缺错",draft.filter()==Filter.DIFFERENCES,()->edit(draft.filter(Filter.DIFFERENCES)));
        row(3,2,110,"只看错误",draft.filter()==Filter.ERRORS,()->edit(draft.filter(Filter.ERRORS)));
        appearanceButtons(draft,132,this::edit,"准星提示",draft.labels(),()->edit(draft.labels(!draft.labels())));
        int end=w-10;
        if (survey!=null && survey.firstError()>=0) {
            button(end-56,48,56,16,"查看错格",false,()->go(survey.firstError()));
            end-=60;
        }
        var aim=active()==null?null:active().aim;
        if (aim!=null) button(end-56,48,56,16,"查看准星",false,()->go(aim.index()));
        row(3,0,h-27,"返回逐格",false,()->go(index));
        if (origin==null && !project.spawner()) row(3,1,h-27,"试摆位置",false,this::tryPosition);
        else row(3,1,h-27,"关闭投影",false,()-> {
            if (active()!=null) {
                active().view(site.view().enabled(false));
                close();
            } else {
                site.view(site.view().enabled(false));
                owner.book.save();
                go(index);
            }
        }).active=site.view().enabled();
        String label=origin==null?"标记并投影":scan()==null?"开启投影":"应用投影";
        row(3,2,h-27,label,true,this::applyProjection);
    }

    private void appearanceButtons(ProjectionView view, int at, java.util.function.Consumer<ProjectionView> set,
                                   String toggle, boolean selected, Runnable change) {
        row(6,0,at,"方块材质",!view.simple(),()->set.accept(view.simple(false)));
        row(6,1,at,"简化色块",view.simple(),()->set.accept(view.simple(true)));
        row(6,2,at,"淡显",view.intensity()==0,()->set.accept(view.intensity(0)));
        row(6,3,at,"标准",view.intensity()==1,()->set.accept(view.intensity(1)));
        row(6,4,at,"高亮",view.intensity()==2,()->set.accept(view.intensity(2)));
        row(6,5,at,toggle,selected,change);
    }

    private void tryPosition() {
        String warning=dimension();
        if (!warning.isEmpty()) { note=warning; return; }
        var target=BuildProbe.anchor(client,project,owner.target(client));
        if (target==null) { note=BuildPlan.rotate(plan.anchor(),turns); return; }
        if (!fits(target,turns)) return;
        var next=new Tracking(owner,project,slot,site,null);
        next.build=BuildRun.trial(plan,BuildMark.at(target,turns,index,xp),draft);
        if (owner.start(next)) close();
        else note="请等世界同步后再试摆";
    }

    private void trialButtons(BuildRun run) {
        row(3,0,57,"升高一格",false,()->nudge(0,1,0));
        row(3,1,57,"向北一格",false,()->nudge(0,0,-1));
        row(3,2,57,"右转 90°",false,()->moveTrial(origin,(turns+1)%4));
        row(3,0,79,"向西一格",false,()->nudge(-1,0,0));
        row(3,1,79,"恢复原位",false,()->moveTrial(run.trialStart.origin(),run.trialStart.turns()));
        row(3,2,79,"向东一格",false,()->nudge(1,0,0));
        row(3,0,101,"降低一格",false,()->nudge(0,-1,0));
        row(3,1,101,"向南一格",false,()->nudge(0,0,1));
        row(3,2,101,"重瞄地面",false,()->{
            var target=BuildProbe.anchor(client,project,owner.target(client));
            if (target!=null) moveTrial(target,turns);
            else note=BuildPlan.rotate(plan.anchor(),turns);
        });
        appearanceButtons(run.view(),123,next->{
            run.view(next.enabled(true));
            show(Page.TRIAL);
        },"现场核对",run.trialChecks,()->{
            run.trialChecks=!run.trialChecks;
            run.view(run.view().enabled(true));
            if (run.projection!=null) run.projection.invalidate();
            show(Page.TRIAL);
        });
        row(3,0,h-27,"取消试摆",false,()->{ owner.stop(); close(); });
        row(3,1,h-27,"继续试摆",false,()->{ run.view(run.view().enabled(true)); close(); });
        row(3,2,h-27,"确认开工",true,()->{
            if (site.construction!=null) { note="工地已标记，请先取消试摆"; return; }
            String warning=dimension();
            if (!warning.isEmpty()) { note=warning; return; }
            site.view(run.view().enabled(true));
            start(index);
        });
    }

    private void nudge(int dx,int dy,int dz) {
        moveTrial(origin.plus(new Pos(dx,dy,dz)),turns);
    }

    private void moveTrial(Pos point,int facing) {
        if (!plan.fits(point,facing,client.world.getBottomY(),client.world.getTopY())) {
            note="这次移动会超出可建造范围";
            return;
        }
        active().moveTrial(point,facing);
        origin=point;
        turns=facing;
        note="";
    }

    private void drawTrial(DrawContext ctx) {
        var run=active();
        if (run==null || run.trialStart==null) return;
        var base=run.trialStart.origin();
        String moved=BuildRun.offset(origin,base.x(),base.y(),base.z());
        label(ctx,"临时试摆    /    "+plan.size(turns)+"    /    旋转 "+turns*90+"°",12,32,w-24,GOLD);
        label(ctx,"从初始位置   "+(moved.isEmpty()?"未移动":moved),12,148,w-24,GREEN);
        label(ctx,client.hasReducedDebugInfo()? "相对定位 · 不显示绝对坐标":"图纸原点   "+origin.display(),12,162,w-24,WHITE);
        label(ctx,note.isEmpty()?BuildPlan.rotate(plan.anchor(),turns):note,12,176,w-24,note.isEmpty()?MUTED:RED);
        String checks=run.trialChecks?"现场核对中 · 关掉后只看外观":"只看外观 · 开启现场核对可查错格";
        label(ctx,checks,12,190,w-24,GREEN);
        if (h>=254) label(ctx,"点「继续试摆」回到现场，确认开工才会保存位置。",12,206,w-24,MUTED);
        if (h>=270) label(ctx,"开工时从第 "+(index+1)+" 步开始，保留投影层和显示设置。",12,222,w-24,MUTED);
    }

    private void applyProjection() {
        String warning=dimension();
        if (!warning.isEmpty()) { note=warning; return; }
        if (origin==null) {
            var target=BuildProbe.anchor(client,project,owner.target(client));
            if (target==null) { note=BuildPlan.rotate(plan.anchor(),turns); return; }
            if (!fits(target,turns)) return;
            set(BuildMark.at(target,turns,index,xp));
        }
        var next=draft.enabled(true);
        if (active()!=null) {
            active().view(next);
            close();
        } else {
            site.view(next);
            start(cursor());
        }
    }

    private void toggle(Page target) {
        part = 0;
        note = "";
        if (page == target) go(index);
        else show(target);
    }

    private void go(int next) {
        index = plan.clamp(next);
        note = "";
        show(Page.BUILD);
    }

    private String dimension() {
        return Checks.site(project, client.world.getRegistryKey().equals(net.minecraft.world.World.OVERWORLD),
                client.world.getRegistryKey().equals(net.minecraft.world.World.NETHER), client.world.getDimension().ultrawarm());
    }

    private void anchor(boolean track) {
        String warning = dimension();
        if (!warning.isEmpty()) {
            show(Page.BUILD);
            note = warning;
            return;
        }
        var target = BuildProbe.anchor(client, project, owner.target(client));
        if (target == null) {
            show(Page.BUILD);
            note = BuildPlan.rotate(plan.anchor(), turns);
            return;
        }
        if (!fits(target, turns)) return;
        if (origin == null) {
            set(BuildMark.at(target, turns, index, xp));
            if (track) start(index);
        } else if (!origin.equals(target)) propose(BuildMark.at(target, turns, 0, xp));
        else {
            go(index);
            note = "原点未变，保留书签";
        }
    }

    private boolean fits(Pos point, int facing) {
        if (plan.fits(point, facing, client.world.getBottomY(), client.world.getTopY())) return true;
        show(Page.BUILD);
        note = "超出世界高度或坐标范围，请换一个原点";
        return false;
    }

    private void propose(BuildMark next) {
        if (!fits(next.origin(), next.turns())) return;
        pending = next;
        show(Page.CHANGE);
    }

    private void set(BuildMark chosen) {
        if (active() != null) owner.stop();
        if (xp != chosen.xp()) {
            xp = chosen.xp();
            loadPlan();
        }
        origin = chosen.origin();
        turns = chosen.turns();
        pending = null;
        site.construction = chosen;
        owner.book.save();
        go(chosen.index());
    }

    private void start(int next) {
        String warning = dimension();
        if (!warning.isEmpty()) { note = warning; return; }
        if (!fits(origin, turns)) return;
        if (owner.tracking != null) owner.stop();
        site.construction = BuildMark.at(origin, turns, next, xp);
        owner.book.save();
        var tracking = new Tracking(owner, project, slot, site, null);
        tracking.build = new BuildRun(plan, site, owner.book);
        if (owner.start(tracking)) close();
        else note = "请等世界同步后再追踪";
    }

    private BuildPlan.Cell cell() { return plan.at(index); }
    private Pos pos() { return origin == null ? cell().at().turn(turns) : cell().position(origin, turns); }

    @Override public boolean keyPressed(int code, int scan, int modifiers) {
        if (owner.key.matchesKey(code, scan) || GuideClient.isDetailsKey(code, scan)) {
            close();
            return true;
        }
        if (page == Page.BUILD && (code == GLFW.GLFW_KEY_LEFT || code == GLFW.GLFW_KEY_RIGHT)) {
            go(index + (code == GLFW.GLFW_KEY_LEFT ? -1 : 1));
            return true;
        }
        return super.keyPressed(code, scan, modifiers);
    }

    @Override public boolean mouseClicked(double mx, double my, int key) {
        if (page == Page.BUILD && key == 0) {
            int point = grid.pick((int)mx, (int)my);
            if (point >= 0) { go(point); return true; }
        }
        return super.mouseClicked(mx, my, key);
    }

    @Override public boolean shouldPause() { return true; }

    private void label(DrawContext ctx, String text, int dx, int dy, int max, int color) {
        String shown = fit(textRenderer, text, max);
        ctx.drawText(textRenderer, shown, x + dx, y + dy, color, false);
        if (!shown.equals(text)) reveal(text, dx, dy, max, 11);
    }

    private void reveal(String text, int dx, int dy, int width, int height) {
        if (mouseX >= dx && mouseX < dx + width && mouseY >= dy && mouseY < dy + height)
            setTooltip(Text.literal(text));
    }

    private void paragraph(DrawContext ctx, String text, int dx, int dy, int len, int bottom, int color) {
        String full = text;
        int top = dy;
        while (!text.isEmpty() && dy + 9 <= bottom) {
            int length = textRenderer.trimToWidth(text, len).length();
            if (length == 0) return;
            if (length < text.length()) {
                // Break at a sentence boundary when possible. Don't strand Chinese punctuation.
                int stop = text.lastIndexOf('。', length - 1) + 1;
                if (stop > length / 2 && textRenderer.getWidth(text.substring(stop)) <= len) length = stop;
                else if (text.length() - length < 3 && length > 4) length -= 3;
                length = wrapEnd(text, length);
            }
            boolean last = dy + 21 > bottom;
            String line = last ? fit(textRenderer, text, len) : text.substring(0, length);
            ctx.drawText(textRenderer, line, x + dx, y + dy, color, false);
            if (last && !line.equals(text)) reveal(full, dx, top, len, bottom - top);
            text = text.substring(length).stripLeading();
            dy += 12;
        }
    }

    @Override public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        if (!connected()) return;
        mouseX = mx - x;
        mouseY = my - y;
        ctx.fill(0, 0, width, height, 0x8906110f);
        ctx.fill(x + 3, y + 4, x + w + 3, y + h + 4, 0x60000000);
        ctx.fill(x, y, x + w, y + h, 0xfc102925);
        ctx.drawBorder(x, y, w, h, LINE);
        ctx.fill(x, y, x + w, y + 2, GREEN);
        compass(ctx, x + 11, y + 10, GREEN);
        String suffix = project.id().equals("natural") ? xp ? " · 补刀" : " · 掉落" : "";
        label(ctx, project.name() + suffix + "   /   工地 " + (slot + 1), 27, 11, w - (project.home()?231:181), GREEN);
        switch (page) {
            case BUILD -> drawCell(ctx, mx, my);
            case MATERIALS -> drawParts(ctx);
            case PROJECTION -> drawProjection(ctx);
            case TRIAL -> drawTrial(ctx);
            case SECTIONS -> label(ctx, "跳到段首预览   ·   " + (part + 1) + " / " +
                    ((sections.size() + perPage() - 1) / perPage()) + " 页", 12, 53, w - 24, GOLD);
            case CHANGE -> {
                label(ctx, "这会把逐格书签移回第一步", 12, 46, w - 24, GOLD);
                label(ctx, "原来    " + (client.hasReducedDebugInfo() ? "已标记" : origin.display()) + "    " + (turns * 90) + "°    第 " + (index + 1) + " 步",
                        12, 73, w - 24, MUTED);
                label(ctx, "调整    " + (client.hasReducedDebugInfo() ?
                        pending.origin().equals(origin) ? "原点未变" : "移动原点" : pending.origin().display()) + "    " + (pending.turns() * 90) + "°",
                        12, 93, w - 24, WHITE);
                if (pending.xp() != xp) label(ctx, pending.xp() ? "切到补刀版 · 20 格" : "切到掉落版 · 30 格",
                        12, 113, w - 24, GOLD);
                paragraph(ctx, "调整只影响这处工地的逐格书签。保留现场测量和手动验收记录，世界方块不会改变。",
                        12, 139, w - 24, h - 34, GREEN);
            }
        }
    }

    private void drawProjection(DrawContext ctx) {
        int layer=draft.height(plan,cursor());
        String bounds="相对高度 "+plan.min().y()+" 至 "+plan.max().y();
        label(ctx,draft.label(layer)+"   /   "+bounds,12,54,w-146,GOLD);
        int column=(w-24)/3;
        label(ctx,"浅蓝  待核对",12,157,column,0xffa7ceff);
        label(ctx,"薄荷  缺方块",12+column,157,column,GREEN);
        label(ctx,"红叉  查错格",12+2*column,157,column,RED);
        String info=survey==null ? origin==null ? BuildPlan.rotate(plan.anchor(),turns) :
                "沿用工地书签 · 第 "+(cursor()+1)+" 步。切层不改变进度。" :
                "最近核对   相符 "+survey.matching()+"   缺 "+survey.missing()+"   错 "+survey.wrong()+"   待核 "+survey.unknown();
        label(ctx,note.isEmpty()?info:note,12,172,w-24,note.isEmpty()?WHITE:RED);
        String keys=owner.hologram.getBoundKeyLocalizedText().getString()+" 开关   "+
                owner.lower.getBoundKeyLocalizedText().getString()+" 降一层   "+
                owner.higher.getBoundKeyLocalizedText().getString()+" 升一层";
        label(ctx,keys+"   ·   材料清单可查背包",12,187,w-24,MUTED);
        if (h>=251) {
            String tip=draft.filter()==Filter.PLAN?"只检查 10 格内视线可达处，已对齐的投影自动隐去。":
                    "只显示近期核对的格子。若无标记，请靠近并检查遮挡。";
            label(ctx,tip,12,204,w-24,MUTED);
        }
        if (h>=269) label(ctx,"金框标出当前施工格。手动放置，先核对占用再返工。",12,220,w-24,MUTED);
        if (h>=285) label(ctx,"施工书签   第 "+(cursor()+1)+" 步   /   "+plan.at(cursor()).section().title()
                +"   ·   "+owner.book.status(),12,236,w-24,GREEN);
    }

    private void right(DrawContext ctx, String text, int end, int dy, int color) {
        label(ctx,text,end-textRenderer.getWidth(text),dy,49,color);
    }

    private void drawParts(DrawContext ctx) {
        int per=perPage();
        int unit=(w-24)/7;
        String pageText=(part+1)+"/"+Math.max(1,(materials.size()+per-1)/per);
        label(ctx,"建材   "+pageText,12,76,unit*3-5,GOLD);
        String[] names={"相符","需备","随身","还缺"};
        for(int j=0;j<4;j++) right(ctx,names[j],w-14-(3-j)*unit,76,GOLD);
        if (materials.isEmpty())
            label(ctx,shortOnly?"所选范围没有材料缺口":"所选范围没有放置用料",12,95,w-24,GREEN);
        for (int i=part*per; i<Math.min(materials.size(),(part+1)*per); i++) {
            var row=materials.get(i);
            int dy=92+i%per*15;
            ctx.fill(x+11,y+dy-2,x+w-11,y+dy+11,i%2==0?0xff18352f:0xff132e29);
            label(ctx,row.tile().material,14,dy,unit*3-4,WHITE);
            right(ctx,scan()==null || scope==Scope.TOTAL?"–":""+row.matched(),w-14-unit*3,dy,MUTED);
            right(ctx,""+row.need(),w-14-unit*2,dy,WHITE);
            right(ctx,""+row.carried(),w-14-unit,dy,GREEN);
            right(ctx,""+row.shortfall(),w-14,dy,row.shortfall()==0?GREEN:RED);
        }
        String text=switch(scope) {
            case FROM -> "从第 "+(index+1)+" 步起";
            case TOTAL -> "整份图纸";
            case LAYER -> "相对 Y"+materialLayer+" 全层";
        };
        text+=scope==Scope.TOTAL || scan()==null?" · 按放置次数含垫块":" · 仅减近期相符，未核按需备";
        label(ctx,text+" · 含副手",12,h-63,w-24,GREEN);
        paragraph(ctx,plan.extras(),12,h-49,w-24,h-29,MUTED);
    }

    private void drawCell(DrawContext ctx, int mx, int my) {
        var cell = cell();
        String count = (index + 1) + " / " + plan.length();
        int split = grid.split;
        label(ctx, "上北右东  " + (turns * 90) + "°   Y " + cell.at().y(), 12, 54, split - 12, MUTED);
        label(ctx, cell.section().title(), split + 9, 54, w - split - 22 - textRenderer.getWidth(count), GREEN);
        label(ctx, count, w - 12 - textRenderer.getWidth(count), 54, 84, MUTED);
        int body = w - split - 20;
        label(ctx, cell.title(turns), split + 9, 72, body, GOLD);
        boolean relative = origin == null || client.hasReducedDebugInfo();
        String coords = relative ? "相对   " + cell.at().turn(turns).display() : "坐标   " + pos().display();
        label(ctx, coords, split + 9, 88, body, WHITE);
        int end = h - 77;
        boolean extra = h >= 254;
        String placement = cell.placement(turns);
        int bottom = end - (extra ? 16 : 0);
        boolean advice = !placement.isEmpty() && bottom >= 139;
        paragraph(ctx, cell.how(turns), split + 9, 104, body, bottom - (advice ? 14 : 0), WHITE);
        if (advice) label(ctx, placement, split + 9, bottom - 10, body, GREEN);
        if (extra) {
            String status = origin == null ? plan.size(turns) + "  ·  预览" :
                    (relative ? "已设原点" : "原点 " + origin.display()) + "   " + owner.book.status();
            label(ctx, status, split + 9, end - 11, body, MUTED);
        }
        grid.draw(ctx, mx, my);
        int hover = grid.pick(mx, my);
        String caption;
        int color = GREEN;
        if (!note.isEmpty()) {
            caption = note;
            color = RED;
        } else if (hover >= 0 && hover != index) {
            var hovered = plan.at(hover);
            caption = "点击预览   " + hovered.title(turns) + "   " + (relative ?
                    "相对 " + hovered.at().turn(turns).display() : hovered.position(origin, turns).display());
        } else if (!dimension().isEmpty()) {
            caption = dimension();
            color = RED;
        } else if (origin == null) caption = BuildPlan.rotate(plan.anchor(), turns);
        else {
            boolean same = site.construction != null && index == site.construction.index();
            String status = !same ? "预览" : active() != null ? "追踪中" : "书签";
            caption = status + "   ·   " + (cell.tile() == Tile.CHECK ? "需要现场确认" : reading.note());
            var rules = Checks.difficulty(project, client.world.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL,
                    client.world.getRegistryKey().equals(net.minecraft.world.World.OVERWORLD));
            if (!rules.isEmpty()) caption += "   ·   " + rules;
            if (reading.problem() || !rules.isEmpty()) color = RED;
        }
        label(ctx, caption, 12, h - 65, w - 24, color);
        int width = w - 24;
        ctx.fill(x + 12, y + h - 73, x + w - 12, y + h - 71, LINE);
        ctx.fill(x + 12, y + h - 73, x + 12 + Math.max(2, width * (index + 1) / plan.length()), y + h - 71, GOLD);
    }

    /** Small north-up plan of the current Y layer. Colors are instructions, never inferred construction. */
    private final class Grid {
        private final int split = Math.min(175, w * 37 / 100);
        private final int size, left, top, dx, dz;
        private final int[][] steps;

        Grid() {
            var a = plan.min().turn(turns);
            var b = plan.max().turn(turns);
            dx = Math.min(a.x(), b.x());
            dz = Math.min(a.z(), b.z());
            int cols = Math.abs(a.x() - b.x()) + 1;
            int rows = Math.abs(a.z() - b.z()) + 1;
            size = Math.max(2, Math.min(27, Math.min((split - 14) / cols, (h - 153) / rows)));
            left = x + 9 + (split - 12 - cols * size) / 2;
            top = y + 66 + (h - 150 - rows * size) / 2;
            steps = new int[rows][cols];
            for (var row : steps) java.util.Arrays.fill(row, -1);
            for (int i = 0; i < plan.length(); i++) {
                var c = plan.at(i);
                if (c.at().y() != cell().at().y() || c.tile() == Tile.CHECK && i != index) continue;
                var p = c.at().turn(turns);
                // Show the latest instruction up to the cursor, or the first future one.
                if (steps[p.z() - dz][p.x() - dx] < 0 || i <= index)
                    steps[p.z() - dz][p.x() - dx] = i;
            }
        }

        int pick(int mx, int my) {
            if (mx < left || my < top) return -1;
            int r = (my - top) / size, col = (mx - left) / size;
            return r >= steps.length || col >= steps[0].length ? -1 : steps[r][col];
        }

        void draw(DrawContext ctx, int mx, int my) {
            int hover = pick(mx, my);
            ctx.fill(x + 10, y + 65, x + split, y + h - 79, 0xff091f1d);
            for (int r = 0; r < steps.length; r++) for (int col = 0; col < steps[r].length; col++) {
                int step = steps[r][col];
                int sx = left + size * col, sy = top + size * r;
                var part = step < 0 ? null : plan.at(step);
                boolean selected = step == index;
                int bg = selected ? GOLD : step == -1 ? 0xff14332e : switch (part.tile()) {
                    case WATER, BLUE_ICE -> 0xff27577c;
                    case OBSIDIAN -> 0xff524275;
                    case GLOWSTONE -> 0xff856329;
                    case TRACK, STOP, JUNCTION -> 0xff72614c;
                    case BOOST, DETECTOR -> 0xffb35c29;
                    case FLETCHING, COMPOSTER, STONECUTTER, JOB, LECTERN, GATE, BREWING, CARTOGRAPHY,
                            BLAST, SMITHING, GRINDSTONE, LOOM, BARREL, SMOKER, CAULDRON -> 0xff955941;
                    case LAVA, FIRE, RED_TORCH, POWER -> 0xff944931;
                    case HOPPER, CHEST, FURNACE, CRAFTER -> 0xff735131;
                    case WIRE, COMPARE, REPEATER, DELAY, SUBTRACT -> 0xff813b45;
                    case AIR -> 0xff21312e;
                    default -> 0xff336359;
                };
                int extent = size <= 3 ? size : size - 1;
                ctx.fill(sx, sy, sx + extent, sy + extent, bg);
                if (step < 0) continue;
                if (step == hover) ctx.drawBorder(sx, sy, extent, extent, WHITE);
                if (size >= 12) {
                    String text = part.tile().glyph();
                    ctx.drawText(textRenderer, text, sx + (extent - textRenderer.getWidth(text)) / 2,
                            sy + (extent - 8) / 2, selected ? INK : WHITE, false);
                }
                if (selected && extent > 3) ctx.drawBorder(sx - 1, sy - 1, extent + 2, extent + 2, GOLD);
            }
        }
    }
}
