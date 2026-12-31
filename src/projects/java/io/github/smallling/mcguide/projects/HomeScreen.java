package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.List;

import static io.github.smallling.mcguide.client.GuideUi.*;

/** A local preview. Orbiting or choosing a cell never moves a saved site or activates guidance. */
final class HomeScreen extends Screen {
    private final ProjectsClient owner;
    private final Screen parent;
    private final Project project;
    private final int slot;
    private final BuildPlan plan;
    private final List<int[]> boxes;
    private int x,y,w,h,angle,layer;
    private boolean overhead;
    private HomeDrawing frame;
    private Identifier texture;

    HomeScreen(ProjectsClient owner, Screen parent, Project project, int slot) {
        super(Text.literal("建筑预览 · "+project.name()));
        this.owner=owner; this.parent=parent; this.project=project; this.slot=slot;
        plan=BuildPlan.create(project,false);
        boxes=PlanModel.build(plan);
        layer=plan.max().y();
    }

    @Override protected void init() {
        w=Math.min(width-12,546); h=Math.min(height-12,372);
        x=(width-w)/2; y=(height-h)/2;
        refresh();
    }

    @Override public void close() { client.setScreen(owner.book==null?null:parent); }
    @Override public void tick() {
        if (client.world==null || client.player==null || !client.player.isAlive() || owner.book==null)
            client.setScreen(null);
    }

    @Override public boolean keyPressed(int key,int code,int mods) {
        if (owner.key.matchesKey(key,code) || GuideClient.isDetailsKey(key,code)) {
            client.setScreen(null);
            return true;
        }
        return super.keyPressed(key,code,mods);
    }

    private Button add(int left,int top,int width,String text,boolean on,Runnable run) {
        return addDrawableChild(new Button(x+left,y+top,width,18,text,on,run));
    }
    private void refresh() {
        clearChildren();
        setFocused(null);
        add(w-86,6,38,"返回",false,this::close);
        add(w-44,6,34,"关闭",false,()->client.setScreen(null));
        int q=(w-16)/5;
        add(10,29,q-4,"转视角",false,()->{ angle=(angle+1)%4; refresh(); });
        add(10+q,29,q-4,"看室内",overhead,()->{ layer=2; overhead=true; refresh(); });
        add(10+2*q,29,q-4,"降低一层",false,()->{ layer--; refresh(); }).active=layer>0;
        add(10+3*q,29,q-4,"升高一层",false,()->{ layer++; refresh(); }).active=layer<plan.max().y();
        add(10+4*q,29,q-4,"完整外观",!overhead && layer==plan.max().y(),()->{
            layer=plan.max().y(); overhead=false; refresh();
        });
        add(10,h-28,(w-24)/2,"材料清单",false,()->open(-1,true));
        add(14+(w-24)/2,h-28,(w-24)/2,"逐格建造",true,()->open(-1,false));
        redraw();
    }
    private void open(int step,boolean materials) {
        var screen=parent instanceof BuildScreen previous?previous:new BuildScreen(owner,project,slot);
        screen.preview(step,materials);
        client.setScreen(screen);
    }

    // Draw once per view change, never from the per-tick HUD or render callbacks.
    private void redraw() {
        release();
        frame=new HomeDrawing(boxes,2*(w-24),2*(h-112),angle,layer,overhead);
        var image=new NativeImage(frame.w,frame.h,false);
        for (int j=0;j<frame.h;j++) for (int i=0;i<frame.w;i++) {
            int rgb=frame.pixels[j*frame.w+i];
            image.setColor(i,j,(rgb&0xff00ff00) | (rgb&255)<<16 | (rgb>>16&255));
        }
        texture=client.getTextureManager().registerDynamicTexture("mcguide_home",new NativeImageBackedTexture(image));
    }
    private void release() {
        if (texture!=null) client.getTextureManager().destroyTexture(texture);
        texture=null;
    }
    @Override public void removed() { release(); }

    private int hit(double mx,double my) {
        return frame==null?-1:frame.step((int)Math.floor((mx-x-12)*2),(int)Math.floor((my-y-55)*2));
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        int i=hit(mx,my);
        if (button==0 && i>=0) {
            open(i,false);
            return true;
        }
        return super.mouseClicked(mx,my,button);
    }
    @Override public void renderBackground(DrawContext c,int mx,int my,float delta) {
        c.fill(0,0,width,height,0x9404100e);
        c.fill(x,y,x+w,y+h,INK);
        c.drawBorder(x,y,w,h,LINE);
        c.fill(x,y,x+w,y+2,GREEN);
        compass(c,x+11,y+10,GREEN);
        c.drawText(textRenderer,fit(textRenderer,project.name()+"  ·  "+plan.size(0),w-117),x+27,y+11,GREEN,false);
        c.fill(x+10,y+52,x+w-10,y+h-54,0xff193c36);
        if (texture==null) return;
        var matrices=c.getMatrices();
        matrices.push();
        matrices.scale(.5f,.5f,1f);
        c.drawTexture(texture,(x+12)*2,(y+55)*2,0f,0f,frame.w,frame.h,frame.w,frame.h);
        matrices.pop();
        c.drawText(textRenderer,"Y 0–"+layer,x+16,y+59,WHITE,false);
        c.drawText(textRenderer,"视角 "+(angle+1)+"/4",x+16,y+72,MUTED,false);
        int i=hit(mx,my);
        int turns=owner.book==null?0:turns();
        String text=i<0?"点击方块查看对应步骤，转视角不改变工地朝向。":
                "第 "+(i+1)+" 步  ·  "+plan.at(i).title(turns)+"  ·  "+plan.at(i).at().turn(turns).display();
        c.drawText(textRenderer,fit(textRenderer,text,w-24),x+12,y+h-45,i<0?MUTED:GOLD,false);
    }
    private int turns() {
        if (parent instanceof BuildScreen build) return build.previewTurns();
        var mark=owner.book.get(project,slot).construction;
        return mark==null?0:mark.turns();
    }
}
