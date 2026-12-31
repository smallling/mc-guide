package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import io.github.smallling.mcguide.client.GuideUi;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.util.*;

import static io.github.smallling.mcguide.client.GuideUi.*;
import static io.github.smallling.mcguide.projects.WorkshopRun.Mode;
import static io.github.smallling.mcguide.projects.WorkshopScreen.Page.*;

/** A compact six-tab desk. The smallest supported vanilla GUI is 320 by 240.
 * Data-heavy views use real pages rather than clipped text or scrolling behind a modal. */
final class WorkshopScreen extends Screen {
    enum Page {
        HOME("主页"), CLASSIC("工程库"), GROUPS("建筑风格"), HOMES("建筑库"), BASES("基地规划"),
        COURSES("红石学院"), TOPICS("课题"), LESSON("实验"), QUIZ("排错挑战"),
        FILES("本地图纸"), IMPORT("载入"), EXPORT("保存分享"), NOTES("步骤注释"), HISTORY("施工记录"),
        PLAN("图纸"), MAP("剖面图"), POSITION("位置微调"), STYLE("材质与拼接"), ROOF("屋顶参数"), ZONES("基地分区"),
        VIEW("投影"), BUILD("施工"), DETAIL("操作细节"), STEPS("跳转步骤"), TOOLS("施工助手"), PROBLEM("排障"),
        REPORT("场地分析"), ISSUES("定位差异"), WATCH("产量监测"), TARGET("监测设置"), PORTAL("双端验门"),
        BILL("备料"), SUPPLY("补给"), HELP("操作说明");
        final String label;
        Page(String label) { this.label=label; }
    }
    @FunctionalInterface interface Action { void run() throws IOException; }
    @FunctionalInterface interface Entry { void run(int i) throws IOException; }
    record Label(String text,int x,int y,int width,int color) {}
    final Workshop work;
    final Screen parent;
    final WorkshopLibrary library;
    final WorkshopPanels panels;
    int x,y,w,h,part;
    Page page;
    private final List<Label> labels=new ArrayList<>();
    private String message="";
    private boolean warning,restricted;
    private int pages=1;
    private TextFieldWidget edit;
    private WorkshopSketch sketch;
    private final ArrayDeque<Page> history=new ArrayDeque<>();

    WorkshopScreen(Workshop work,Screen parent,boolean detail) {
        super(Text.literal("MC Guide · 工程工坊"));
        this.work=work; this.parent=parent;
        this.library=new WorkshopLibrary(this); this.panels=new WorkshopPanels(this);
        this.page=detail?switch(work.draft.mode) {
            case BUILD,CLEANUP -> BUILD;
            case DIAGNOSE -> PROBLEM;
            case GATHER -> SUPPLY;
            case PREVIEW -> VIEW;
        }:parent instanceof BuildScreen && work.draft!=null?PLAN:HOME;
    }

    @Override protected void init() {
        restricted=client.hasReducedDebugInfo();
        w=Math.min(width-12,492); h=Math.min(height-12,314);
        x=(width-w)/2; y=(height-h)/2;
        separatePreview(page);
        refresh();
    }
    WorkshopRun run() { return work.draft; }
    net.minecraft.client.MinecraftClient game() { return client; }
    int foot() { return h-27; }
    int line(int row) { return 52+row*Math.min(27,(h-101)/6); }
    int rowHeight() { return Math.min(21,(h-101)/6-2); }
    int low(int row) { return h-42-row*21; }
    int span() { return w-20; }

    private void safe(Action action) {
        message=""; warning=false;
        try { action.run(); }
        catch(IOException | IllegalArgumentException | IllegalStateException ex) {
            message=ex.getMessage()==null?"操作未完成，请检查设置":PlanFiles.clean(ex.getMessage(),140);
            warning=true;
        } catch (RuntimeException | LinkageError e) {
            message="此页暂不可用，请返回重试"; warning=true;
            System.getLogger("mcguide_projects").log(System.Logger.Level.WARNING,"Workshop page error",e);
        }
    }
    void info(String text) { message=text; warning=false; }
    void status(String text) { if(message.isEmpty()) info(text); }
    private void release() {
        if(sketch!=null) { sketch.close(); sketch=null; }
    }
    @Override public void removed() { release(); }
    @Override public void tick() {
        if (client.world==null || client.player==null || !client.player.isAlive() || work.owner.workshop!=work)
            client.setScreen(null);
        else if(restricted!=client.hasReducedDebugInfo()) {
            restricted=client.hasReducedDebugInfo();
            message="";
            refresh();
        }
    }
    @Override public void close() {
        if (!history.isEmpty()) { back(); return; }
        client.setScreen(work.owner.workshop==work?parent:null);
    }
    void back() {
        if(history.isEmpty()) { if(page!=HOME) goRoot(HOME); else client.setScreen(parent); return; }
        navigate(history.pop());
    }
    void goRoot(Page next) { history.clear(); navigate(next); }
    void go(Page next) {
        if(history.contains(next)) {
            // A "return to" button must not build a PLAN → STYLE → PLAN loop.
            while(!history.isEmpty() && history.pop()!=next) { }
        } else if(next!=page) {
            if(history.size()>=16) history.removeLast();
            history.push(page);
        }
        navigate(next);
    }
    private void separatePreview(Page next) {
        // Only an explicit apply may replace the active projection, including its light cache.
        if((next==VIEW || next==LESSON) && run()!=null && run()==work.live) {
            var current=run();
            try { work.change(current.config,current.origin,current.index); }
            catch(IOException e) { throw new IllegalArgumentException("无法载入预览",e); }
        }
    }
    private void navigate(Page next) {
        separatePreview(next);
        page=next; part=0; message=""; warning=false;
        if(next==MAP && run()!=null) panels.cut=run().plan.box.max().y();
        refresh();
    }
    void attach(Mode mode) { work.attach(mode); }
    void note(String value) { info(value); refresh(); }

    Button button(int left,int top,int size,int height,String label,boolean on,Action action) {
        var shown=fit(textRenderer,label,size-7);
        var b=addDrawableChild(new Button(x+left,y+top,size,height,shown,on,()->safe(action)));
        if (!shown.equals(label)) b.setTooltip(Tooltip.of(Text.literal(label)));
        return b;
    }
    Button row(int columns,int col,int top,String label,boolean on,Action action) {
        int unit=(w-16)/columns;
        return button(10+col*unit,top,unit-4,Math.min(18,rowHeight()),label,on,action);
    }
    Button cell(int columns,int col,int n,String label,boolean on,Action action) {
        return row(columns,col,line(n),label,on,action);
    }
    Button bottom(int columns,int col,String label,boolean on,Action action) {
        return row(columns,col,foot(),label,on,action);
    }
    void label(String text,int top,int color) { label(text,12,top,w-24,color); }
    void label(String text,int left,int top,int size,int color) {
        if (size>0 && !text.isEmpty()) labels.add(new Label(text,left,top,size,color));
    }
    void wrap(String value,int left,int top,int size,int bottom,int color) {
        String text=value.strip();
        for(int pos=top;!text.isEmpty() && pos+9<=bottom;pos+=12) {
            int end=GuideUi.wrapEnd(text,textRenderer.trimToWidth(text,size).length());
            if(end<=0) break;
            label(pos+21>bottom?text:text.substring(0,end),left,pos,size,color);
            text=text.substring(end).stripLeading();
        }
    }
    void paragraph(String text,int first,int last,int color) { wrap(text,12,line(first)+3,w-24,line(last)-2,color); }
    void reading(String title,List<String> lines) {
        label(title,55,GREEN);
        var rows=new ArrayList<String>();
        for(String value:lines) {
            String line=value.strip();
            while(!line.isBlank()) {
                int count=GuideUi.wrapEnd(line,textRenderer.trimToWidth(line,w-24).length());
                if(count<1) break;
                rows.add(line.substring(0,count));
                line=line.substring(count).stripLeading();
            }
        }
        int per=Math.max(1,(h-113)/12);
        pages=Math.max(1,(rows.size()+per-1)/per);
        part=Math.clamp(part,0,pages-1);
        for(int i=0;i<per && part*per+i<rows.size();i++)
            label(rows.get(part*per+i),70+12*i,WHITE);
        navigation("返回施工",this::back);
    }
    void edit(int top,int length,String initial) {
        edit=addDrawableChild(new TextFieldWidget(textRenderer,x+12,y+top,w-24,17,Text.literal(page.label)));
        edit.setMaxLength(length); edit.setText(initial); setFocused(edit);
    }
    String input() { return edit==null?"":edit.getText(); }
    void sketch(int left,int top,int width,int height,int angle,int cut,boolean above) {
        if(run()==null || width<12 || height<12) return;
        sketch=new WorkshopSketch(client,run(),x+left,y+top,width,height,angle,cut,above);
    }

    void list(int count,int columns,int first,int rows,java.util.function.IntFunction<String> text, Entry choose) {
        int per=rows*columns;
        pages=Math.max(1,(count+per-1)/per);
        part=Math.clamp(part,0,pages-1);
        for(int n=0;n<per && part*per+n<count;n++) {
            int i=part*per+n;
            cell(columns,n%columns,first+n/columns,text.apply(i),false,()->choose.run(i));
        }
    }
    void navigation(String middle,Action action) {
        bottom(3,0,"上页",false,()->{ part--; refresh(); }).active=part>0;
        bottom(3,1,middle,false,action);
        bottom(3,2,"下页",false,()->{ part++; refresh(); }).active=part+1<pages;
        status("第 "+(part+1)+" / "+pages+" 页");
    }
    private void tabs() {
        Page active=switch(page) {
            case PLAN,MAP,POSITION,STYLE,ROOF,ZONES,NOTES,EXPORT -> PLAN;
            case BUILD,DETAIL,STEPS,TOOLS -> BUILD;
            case PROBLEM,ISSUES,REPORT,WATCH,TARGET,PORTAL -> PROBLEM;
            case BILL,SUPPLY -> BILL;
            case VIEW -> VIEW;
            default -> HOME;
        };
        Page[] pages={HOME,PLAN,VIEW,BUILD,PROBLEM,BILL};
        for(int i=0;i<pages.length;i++) {
            Page to=pages[i];
            row(6,i,28,to.label,to==active,()->goRoot(to)).active=to==HOME || run()!=null;
        }
    }
    void refresh() {
        release();
        if(run()!=null) {
            if((page==QUIZ || page==LESSON) && run().lesson==null
                    || page==ROOF && !run().plan.id.equals(Architecture.ROOF.id())
                    || page==ZONES && run().plan.zones.isEmpty()) page=PLAN;
            if(page==SUPPLY && run().collecting==null) page=BILL;
        }
        edit=null;
        clearChildren(); setFocused(null);
        labels.clear(); pages=1;
        button(w-46,6,36,16,"关闭",false,()->client.setScreen(null));
        button(w-86,6,36,16,"返回",false,this::back);
        button(w-126,6,36,16,"帮助",false,()->go(HELP));
        if(work.live!=null) button(w-166,6,36,16,"暂停",false,()->{work.stop();note("已暂停，回到生存主线");});
        tabs();
        switch(page) {
            case HOME,CLASSIC,GROUPS,HOMES,BASES,COURSES,TOPICS,LESSON,QUIZ,FILES,IMPORT,EXPORT,NOTES,HISTORY,HELP ->
                    library.build(page);
            default -> panels.build(page);
        }
    }

    @Override public boolean keyPressed(int key,int code,int mods) {
        if(edit!=null && edit.isFocused() && key!=GLFW.GLFW_KEY_ESCAPE) return super.keyPressed(key,code,mods);
        if (work.owner.workshopKey.matchesKey(key,code) || GuideClient.isDetailsKey(key,code)) {
            client.setScreen(null); return true;
        }
        if(pages>1 && (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT)) {
            part=Math.clamp(part+(key==GLFW.GLFW_KEY_LEFT?-1:1),0,pages-1);
            message=""; refresh(); return true;
        }
        return super.keyPressed(key,code,mods);
    }

    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical) {
        if(pages<=1) return super.mouseScrolled(mx,my,horizontal,vertical);
        part=Math.clamp(part-(int)Math.signum(vertical),0,pages-1);
        message=""; refresh(); return true;
    }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(sketch!=null && button==0) {
            int i=sketch.step(mx,my);
            if(i>=0) {
                safe(()->{panels.jump(i); go(BUILD);});
                return true;
            }
        }
        return super.mouseClicked(mx,my,button);
    }

    @Override public void renderBackground(DrawContext ctx,int mx,int my,float delta) {
        ctx.fill(0,0,width,height,0x8b05100e);
        ctx.fill(x+3,y+4,x+w+3,y+h+4,0x60000000);
        ctx.fill(x,y,x+w,y+h,INK);
        ctx.drawBorder(x,y,w,h,LINE);
        ctx.fill(x,y,x+w,y+2,GREEN);
        compass(ctx,x+11,y+10,GREEN);
        String title="工程工坊  /  "+page.label;
        int limit=work.live==null?w-158:w-198;
        ctx.drawText(textRenderer,fit(textRenderer,title,limit),x+27,y+10,GREEN,false);
        ctx.fill(x+11,y+48,x+w-11,y+49,LINE);
        if(sketch!=null) sketch.render(ctx);
        for(var l:labels) {
            var shown=fit(textRenderer,l.text,l.width);
            ctx.drawText(textRenderer,shown,x+l.x,y+l.y,l.color,false);
            if(!l.text.equals(shown) && mx>=x+l.x && mx<x+l.x+l.width && my>=y+l.y && my<y+l.y+10)
                setTooltip(Text.literal(l.text));
        }
        String note=message;
        boolean bad=warning;
        if(sketch!=null && run()!=null) {
            int i=sketch.step(mx,my);
            if(i>=0) { note="第 "+(i+1)+" 步 · "+run().plan.at(i).title()+" · 点击定位"; bad=false; }
        }
        if(!note.isBlank()) ctx.drawText(textRenderer,fit(textRenderer,note,w-24),x+12,y+h-40,bad?RED:badColor(note),false);
    }
    private int badColor(String note) { return note.contains("仅本次")?GOLD:MUTED; }
}
