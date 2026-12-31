package io.github.smallling.mcguide.projects;

import net.minecraft.block.BlockRenderType;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.BlockPos;

import java.util.EnumSet;

/** Client-only assertions for the asset-backed preview. No image or level data ships in a mod. */
final class PlanTextures implements AutoCloseable {
    private final String name;
    private final NativeImage model;
    private final Vec3d camera;
    private final int opacity;
    private NativeImage empty, faint, bright;

    private static void require(boolean ok, String why) {
        if (!ok) throw new AssertionError("Textures " + why);
    }

    static void shapes(MinecraftClient mc) {
        var b=new BuildPlan.Builder("shapes");
        b.begin("窗边","核对准星");
        b.put(0,0,0,Tile.PANE);
        b.put(-1,0,0,Tile.POST);
        b.put(0,0,2,Tile.POST);
        b.put(2,0,0,Tile.ROOF,Blueprint.Face.SOUTH);
        b.put(2,0,1,Tile.POST);
        b.check(0,1,0,"检查","通过");
        var mark=BuildMark.at(new Blueprint.Pos(-16,50,31),0,0,false);
        var model=new Projection(b.finish(),mark);
        model.select(ProjectionView.DEFAULT.enabled(true),0);
        var blocks=new ProjectionBlocks(model,mc.world);
        var eye=new Vec3d(-15.85,50.75,29);
        var end=eye.add(0,0,6);
        require(ProjectionAim.first(model,eye,end,null,blocks)==model.cells[0],"connected pane");
        require(ProjectionAim.first(model,eye.add(.7,0,0),end.add(.7,0,0),null,blocks)==model.cells[2],
                "empty side of pane");
        var side=new Vec3d(-15,50.75,31.25);
        require(ProjectionAim.first(model,side,side.add(3,0,0),null,blocks)==null,"stair opening");
        require(ProjectionAim.first(model,side.add(0,-.5,0),side.add(3,-.5,0),null,blocks)==model.cells[3],
                "stair base");
        var post=new BlockPos(-17,50,31);
        var pane=blocks.planned(post.east());
        blocks.pieces.get(1).visible=false;
        require(blocks.getBlockState(post).isAir() && !blocks.planned(post).isAir()
                && blocks.getBlockState(post.east())==pane,"culling must preserve connections");
    }

    static int check(MinecraftClient mc, BuildPlan plan, boolean xp, EnumSet<Tile> tiles) {
        int count=0;
        for (int turns=0;turns<4;turns++) {
            var mark=BuildMark.at(new Blueprint.Pos(-33,40,31),turns,0,xp);
            var drawing=new ProjectionBlocks(new Projection(plan,mark),mc.world);
            for (var part:drawing.pieces) {
                var cell=plan.at(part.cell.step);
                var state=part.state;
                if (state.getRenderType()==BlockRenderType.MODEL) {
                    require(mc.getBlockRenderManager().getModel(state)!=mc.getBakedModelManager().getMissingModel(),
                            "missing model "+state);
                } else {
                    require(state.isOf(Blocks.CHEST) || state.isOf(Blocks.RED_BED) || state.isOf(Blocks.OAK_WALL_SIGN)
                            || !state.getFluidState().isEmpty(),"no model "+state);
                }
                var fit=BuildProbe.compare(drawing,part.pos,state,cell,turns);
                require(fit.state()==BuildProbe.State.FIT,plan.id()+" "+cell.tile()+" "+state+" "+fit);
                tiles.add(cell.tile());
                count++;
            }
        }
        return count;
    }

    PlanTextures(MinecraftClient mc, String name, NativeImage model, int opacity) {
        this.name=name;
        this.model=model;
        this.opacity=opacity;
        this.camera=mc.player.getPos();
    }

    void intensity(MinecraftClient mc, int level) {
        if (level==0) faint=ScreenshotRecorder.takeScreenshot(mc.getFramebuffer());
        else bright=ScreenshotRecorder.takeScreenshot(mc.getFramebuffer());
    }

    void site(MinecraftClient mc) { empty=ScreenshotRecorder.takeScreenshot(mc.getFramebuffer()); }

    // For stable, high-contrast points compare the preview against the actual build
    // blended with the empty site at the chosen opacity. Weather and time are fixed.
    void compare(MinecraftClient mc, ProjectionBlocks blocks) {
        require(camera.squaredDistanceTo(mc.player.getPos())<.0001,"camera moved");
        int states=0;
        for (var part:blocks.pieces) {
            var actual=mc.world.getBlockState(part.pos);
            var tile=blocks.projection.plan.at(part.cell.step).tile();
            require(actual.getBlock()==part.state.getBlock(),name+" "+part.pos+" "+actual+" vs "+part.state);
            if (tile.stairs() || tile==Tile.PANE || tile==Tile.FENCE || tile==Tile.FLUE || tile==Tile.BED
                    || tile==Tile.HEAD || tile==Tile.WOOD_DOOR || tile==Tile.WOOD_TOP || tile==Tile.PENDANT)
                require(actual==part.state,name+" "+tile+" "+part.pos+" "+actual+" vs "+part.state);
            states++;
        }
        try (var real=ScreenshotRecorder.takeScreenshot(mc.getFramebuffer())) {
            int w=model.getWidth(),h=model.getHeight(),samples=0,close=0;
            long error=0;
            for (int y=h/5;y<h*3/4;y+=3) for (int x=w/5;x<w*4/5;x+=3) {
                if (Math.abs(x-w/2)<26 && Math.abs(y-h/2)<70) continue;
                int seen=model.getColor(x,y), site=empty.getColor(x,y), placed=real.getColor(x,y);
                int contrast=0, expected=0, delta=0;
                for (int shift=0;shift<24;shift+=8) {
                    int a=seen>>shift&255, b=site>>shift&255, c=placed>>shift&255;
                    contrast+=Math.abs(a-b);
                    int predicted=(c*opacity+b*(255-opacity)+127)/255;
                    expected+=Math.abs(predicted-b);
                    delta+=Math.abs(a-predicted);
                }
                if (contrast<=36 && expected<=36) continue;
                samples++;
                error+=delta;
                if (delta<=90) close++;
            }
            require(samples>w*h/2000,name+" too few visible samples");
            System.out.println("MCGUIDE OVERLAYS material "+name+" states="+states+" alpha="+opacity
                    +" samples="+samples+" close="+close+" error="+error);
            require(close*10>=samples*9 && error<samples*45L,name+" differs from the completed building");
            if (name.equals("cottage")) {
                require(faint!=null && bright!=null,"opacity captures");
                checkOpacity(real,faint,84);
                checkOpacity(real,bright,235);
            }
        }
    }

    private void checkOpacity(NativeImage built, NativeImage shot, int alpha) {
        int w=built.getWidth(),h=built.getHeight(),count=0;
        long diff=0;
        for (int y=h/5; y<h*3/4; y+=4) for (int x=w/5; x<w*4/5; x+=4) {
            int surface=built.getColor(x,y),base=empty.getColor(x,y),projection=shot.getColor(x,y);
            for (int shift=0;shift<24;shift+=8) {
                int a=surface>>shift&255, b=base>>shift&255;
                if (Math.abs(a-b)<70) continue;
                int predicted=(a*alpha+b*(255-alpha)+127)/255;
                diff+=Math.abs((projection>>shift&255)-predicted);
                count++;
            }
        }
        require(count>1000 && diff<8L*count,"opacity "+alpha+" error "+diff+"/"+count);
    }

    @Override public void close() {
        if (faint!=null) faint.close();
        if (bright!=null) bright.close();
        model.close();
        if (empty!=null) empty.close();
    }
}
