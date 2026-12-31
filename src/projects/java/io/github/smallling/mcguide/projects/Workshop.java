package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.WorldSavePath;
import net.minecraft.world.GameMode;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.WorkshopBook.Config;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;

/** One dimension and one player. Browsing never attaches an overlay or changes a classic site. */
final class Workshop implements AutoCloseable {
    final ProjectsClient owner;
    final WorkshopBook book;
    final PlanFiles files;
    final OutputWatch watch=new OutputWatch();
    final CornerCapture capture=new CornerCapture();
    final TexturePreview preview=new TexturePreview();
    WorkshopRun live, draft;
    private WorkshopPlan selection;
    private BlockHitResult entry;
    private Vec3d entryPosition;

    Workshop(ProjectsClient owner,MinecraftClient mc) {
        this.owner=owner;
        var config=FabricLoader.getInstance().getConfigDir();
        files=new PlanFiles(config.resolve("mcguide-projects").resolve("blueprints"));
        book=owner.workshopBooks.computeIfAbsent(mc.world.getRegistryKey().getValue().toString(),
                key -> new WorkshopBook(mc.getServer()==null?null:SiteBook.file(config,mc.player.getUuid(),
                mc.getServer().getSavePath(WorldSavePath.ROOT),mc.world.getRegistryKey().getValue().toString())));
    }

    void open(Screen parent,boolean detail) {
        var mc=MinecraftClient.getInstance();
        if(mc.currentScreen==null) {
            entry=mc.crosshairTarget instanceof BlockHitResult hit?hit:null;
            entryPosition=mc.player.getPos();
        } else {
            entry=owner.target(mc) instanceof BlockHitResult hit?hit:null;
            entryPosition=mc.player.getPos();
        }
        if(detail && live!=null) draft=live;
        mc.setScreen(new WorkshopScreen(this,parent,detail && draft!=null));
    }

    BlockHitResult hit(MinecraftClient mc) {
        var target=mc.getServer()!=null && entryPosition!=null && mc.player.getPos().squaredDistanceTo(entryPosition)<.01
                ?entry:mc.crosshairTarget;
        return target instanceof BlockHitResult h && h.getType()==HitResult.Type.BLOCK?h:null;
    }

    Pos anchor(MinecraftClient mc,Project project) {
        var hit=hit(mc);
        if(project!=null) return BuildProbe.anchor(mc,project,hit);
        if(hit==null || hit.getSide()!=Direction.UP || !mc.world.isChunkLoaded(hit.getBlockPos())) return null;
        return PlacementCoach.pos(hit.getBlockPos().up());
    }

    void classic(Project project,int site,boolean xp,Pos origin,int turns,int cursor) {
        Config config=Config.of(project.id()).version(xp,site);
        for(int i=0;i<turns;i++) config=config.pose(config.style().rotate());
        try { draft=make(config,origin,cursor,null); }
        catch(IOException ex) { throw new IllegalArgumentException("工程图纸不可用",ex); }
    }

    void select(Config config) throws IOException {
        var next=make(config,null,0,null);
        draft=next;
    }

    void useCapture(boolean partial) throws IOException {
        selection=capture.drawing(partial);
        select(Config.of("capture"));
    }

    void resume(WorkshopBook.Bookmark saved) throws IOException {
        var next=make(saved.config(),saved.origin(),saved.index(),saved);
        if(saved.size()!=next.plan.steps.size() || saved.signature()!=next.signature)
            throw new IllegalArgumentException("图纸已变化 · 请从图库重新载入");
        next.scaffolds.addAll(saved.scaffolds());
        next.accepted=saved.accepted();
        draft=next;
    }

    void change(Config config,Pos origin,int cursor) throws IOException {
        var previous=draft;
        // Editing a pose must not reread a file, change an active construction or
        // attach an exploded drawing to a live placement check.
        boolean same=previous!=null && previous.config.pose(config.style()).equals(config);
        var next=same?new WorkshopRun(this,config,previous.source,previous.project,previous.lesson,origin,cursor,false)
                :make(config,origin,cursor,null);
        if (previous!=null && previous.config.id().equals(config.id())) {
            next.view=previous.view;
            next.auto=previous.auto;
            next.autoSupply=previous.autoSupply;
            next.marked=previous.marked && previous.origin.equals(origin) && next.signature==previous.signature;
            next.playing=previous.playing;
            next.speed=previous.speed;
            next.inputA=previous.inputA;
            next.inputB=previous.inputB;
            next.previousA=previous.previousA;
            next.previousB=previous.previousB;
            next.pushed=previous.pushed;
            next.cycle=previous.cycle;
            next.clock=previous.clock;
            next.channel=previous.channel;
            next.arrows=previous.arrows;
            next.rangesVisible=previous.rangesVisible;
            next.sky=previous.sky;
            next.notes.clear();
            next.notes.addAll(PlanFiles.relocate(previous.notes,previous.source,previous.config.style(),
                    next.source,next.config.style()));
            if(previous.origin.equals(next.origin) && next.signature==previous.signature) {
                next.scaffolds.addAll(previous.scaffolds);
                next.accepted=previous.accepted && next.index==previous.index;
                next.collecting=previous.collecting;
            }
            if(previous.explode>0) next.spread(previous.explode);
            next.sync();
        }
        draft=next;
    }

    private WorkshopRun make(Config cfg,Pos at,int cursor,WorkshopBook.Bookmark mark) throws IOException {
        if(!cfg.valid()) throw new IllegalArgumentException("无效工坊参数");
        String id=cfg.id();
        WorkshopPlan source;
        Project project=null;
        Lessons lesson=null;
        List<PlanFiles.Note> notes=List.of();
        if(id.startsWith("art:")) source=Architecture.valueOf(key(id)).design(cfg.shape());
        else if(id.startsWith("base:")) source=District.valueOf(key(id)).design(owner.catalog,cfg.gap(),cfg.reserve());
        else if(id.startsWith("lesson:")) {
            lesson=Lessons.valueOf(key(id));
            source=lesson.design(owner.catalog);
        } else if(id.startsWith("file:")) {
            var file=files.read(id.substring(5));
            source=file.plan(); notes=file.notes();
        } else if(id.equals("capture") && selection!=null) source=selection;
        else {
            project=owner.catalog.stream().filter(p->p.id().equals(id)).findFirst().orElseThrow();
            source=WorkshopPlan.classic(project,BuildPlan.create(project,cfg.xp(),owner.book.get(project,cfg.slot())));
        }
        var mc=MinecraftClient.getInstance();
        boolean marked=at!=null;
        if(at==null) at=anchor(mc,project);
        if(at==null) at=PlacementCoach.pos(mc.player.getBlockPos().offset(mc.player.getHorizontalFacing(),7));
        // An initial suggested position is a trial. Only an explicit start saves it.
        var next=new WorkshopRun(this,cfg,source,project,lesson,at,cursor,marked);
        next.notes.addAll(mark==null?PlanFiles.relocate(notes,source,Style.DEFAULT,source,cfg.style()):mark.notes());
        return next;
    }
    private static String key(String id) { return id.substring(id.indexOf(':')+1).toUpperCase(Locale.ROOT); }

    void attach(WorkshopRun.Mode mode) {
        if(draft==null) throw new IllegalStateException("请先选择图纸");
        var mc=MinecraftClient.getInstance();
        if(mc.player==null || mc.world==null || !mc.player.isAlive() || mc.interactionManager==null ||
                mc.interactionManager.getCurrentGameMode()!=GameMode.SURVIVAL) throw new IllegalArgumentException("请回到生存模式");
        var next=draft;
        next.prepare(mc,mode);
        if(!GuideClient.track(next)) throw new IllegalStateException("暂时无法接管提示 · 请先恢复生存指引");
        live=next;
        if(mode==WorkshopRun.Mode.BUILD || mode==WorkshopRun.Mode.GATHER || mode==WorkshopRun.Mode.CLEANUP) {
            next.marked=true;
            next.store();
        }
        mc.setScreen(null);
    }

    void used(BlockHitResult hit) {
        watch.used(hit);
        if(live!=null) live.audit.panelTarget(hit);
    }

    void tick(MinecraftClient mc,boolean open,boolean toggle,int delta,boolean next) {
        if(mc.world==null || mc.player==null) return;
        if(mc.hasReducedDebugInfo() && (capture.a!=null || capture.b!=null)) capture.clear();
        if(mc.interactionManager==null || mc.interactionManager.getCurrentGameMode()!=GameMode.SURVIVAL || !mc.player.isAlive()) {
            watch.stop(); capture.clear(); return;
        }
        watch.tick(mc);
        if(live!=null) live.audit.panel(mc);
        if(mc.currentScreen==null) capture.tick(mc);
        if(live!=null && GuideClient.showing(live)) {
            if(toggle || delta!=0) live.shortcut(mc,toggle,delta);
            if(next) live.confirm(mc);
            if(live!=null) live.tick(mc);
        }
        if(open && mc.currentScreen==null) open(null,false);
    }

    void stop() {
        if(live!=null) GuideClient.stop(live);
        preview.close();
    }
    @Override public void close() { stop(); watch.stop(); capture.clear(); }
}
