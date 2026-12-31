package io.github.smallling.mcguide.projects;

import net.minecraft.block.BlockState;

import java.util.*;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;

/** A small set of drafting primitives. Local +Z is the front. Later details cut the shell. */
final class Draft {
    static final String TILE="deepslate_tiles", CAP="deepslate_tile_slab", MASON="stone_bricks",
            POST="spruce_log", OAK="oak_planks", BOARD="spruce_planks", PAPER="white_terracotta",
            GLASS="glass_pane", LAMP="lantern", FENCE="spruce_fence", LEAF="oak_leaves[persistent=true]",
            PLANK="spruce_slab", STONE="stone_brick_slab", LIGHT="sea_lantern", IVORY="white_concrete",
            COPPER="waxed_oxidized_cut_copper", DARK="polished_blackstone_bricks";
    private final Map<String,BlockState> materials=new HashMap<>();
    final Map<Pos,Task> cells=new LinkedHashMap<>();
    final List<Task> notes=new ArrayList<>();
    private String stage="主体", hint="";

    void phase(String stage,String hint) { this.stage=stage; this.hint=hint; }
    void put(int x,int y,int z,String name) {
        var p=new Pos(x,y,z);
        if(name.equals("redstone_wire")) name="redstone_wire[north=side,south=side,east=side,west=side]";
        cells.put(p,new Task(p,materials.computeIfAbsent(name,WorkshopBlocks::parse),stage+" · Y"+y,"",hint,null));
    }
    void cut(int x,int y,int z) { cells.remove(new Pos(x,y,z)); }
    void clear(int x,int y,int z,int w,int h,int d) {
        for (int j=y;j<=h;j++) for (int k=z;k<=d;k++) for (int i=x;i<=w;i++) cut(i,j,k);
    }
    void fill(int x,int y,int z,int w,int h,int d,String block) {
        for (int j=y;j<=h;j++) for (int k=z;k<=d;k++) for (int i=x;i<=w;i++) put(i,j,k,block);
    }
    void floor(int x,int z,int w,int d,int y,String block) { fill(x,y,z,w,y,d,block); }
    void post(int x,int z,int base,int top,String block) { fill(x,base,z,x,top,z,block); }
    void ring(int x,int z,int w,int d,int y,String block) {
        floor(x,z,w,z,y,block); floor(x,d,w,d,y,block);
        floor(x,z,x,d,y,block); floor(w,z,w,d,y,block);
    }
    void disk(int x,int y,int z,int r,String block) {
        for (int i=-r;i<=r;i++) for (int k=-r;k<=r;k++)
            if (i*i+k*k<=r*r+r/2) put(x+i,y,z+k,block);
    }
    void round(int x,int y,int z,int r,String block) {
        for (int i=-r;i<=r;i++) for (int k=-r;k<=r;k++)
            if (i*i+k*k<=r*r+r/2 && i*i+k*k>(r-1)*(r-1)+(r-1)/2) put(x+i,y,z+k,block);
    }
    void check(int x,int y,int z,String label,String text) {
        notes.add(Task.note(new Pos(x,y,z),"验收",label,text));
    }
    void lamp(int x,int y,int z) { put(x,y,z,LAMP); }
    void hang(int x,int y,int z) { put(x,y,z,"lantern[hanging=true]"); }
    void barrel(int x,int y,int z) { put(x,y,z,"barrel[facing=south]"); }
    void door(int x,int y,int z,String wood) {
        put(x,y,z,wood+"_door[half=lower,facing=north]");
        put(x,y+1,z,wood+"_door[half=upper,facing=north]");
    }
    void bed(int x,int y,int z,String color) {
        put(x,y,z,color+"_bed[part=head,facing=north]");
        put(x,y,z+1,color+"_bed[part=foot,facing=north]");
    }
    void stairs(int x,int y,int z,String material,String facing) {
        put(x,y,z,material+"_stairs[facing="+facing+"]");
    }
    void climb(int x,int z,int from,int to,String backing) {
        for (int y=from;y<=to;y++) {
            put(x,y,z-1,backing);
            put(x,y,z,"ladder[facing=south]");
        }
        cut(x,to+1,z); cut(x,to+2,z);
    }
    void pole(int x,int y,int z) {
        put(x,y,z,MASON);
        post(x,z,y+1,y+2,FENCE);
        lamp(x,y+3,z);
    }
    void planting(int x,int y,int z,String flower) {
        put(x,y,z,"grass_block"); put(x,y+1,z,flower);
    }
    void tree(int x,int y,int z,boolean pink) {
        String leaves=pink?"cherry_leaves[persistent=true]":LEAF;
        disk(x,y+3,z,2,leaves); disk(x,y+4,z,2,leaves); disk(x,y+5,z,1,leaves);
        post(x,z,y,y+4,pink?"cherry_log":"oak_log");
    }

    // Room floor with boldly framed bays. Windows skip both corner posts and the sill.
    void room(int cx,int cz,int y,int rx,int rz,int h,String wall,String timber,String floor,boolean glass) {
        phase("地面","先做外框，留足门外落脚面。");
        floor(cx-rx,cz-rz,cx+rx,cz+rz,y,floor);
        phase("墙柱","柱子竖放，窗边保留完整承重边。");
        for (int j=1;j<=h;j++) {
            ring(cx-rx,cz-rz,cx+rx,cz+rz,y+j,j==h?timber:wall);
            for (int side:new int[]{-1,1}) {
                for (int end:new int[]{-1,1}) put(cx+side*rx,y+j,cz+end*rz,timber);
                if (j<2 || j==h) continue;
                String pane=glass?"glass":GLASS;
                for (int i=-rx+1;i<rx;i++) if (Math.abs(i)%3!=0) put(cx+i,y+j,cz+side*rz,pane);
                for (int i=-rz+1;i<rz;i++) if (Math.abs(i)%3!=0) put(cx+side*rx,y+j,cz+i,pane);
            }
        }
    }

    void living(int cx,int cz,int y,int rx,int rz) {
        phase("起居","从后往前布置。床侧至少留一条走道，炉口朝室内。");
        bed(cx-rx+1,y+1,cz-rz+1,"red");
        barrel(cx+rx-1,y+1,cz-rz+1);
        lamp(cx+rx-1,y+2,cz-rz+1);
        put(cx+rx-1,y+1,cz+rz-1,"crafting_table");
        put(cx+rx-2,y+1,cz+rz-1,"furnace[facing=north]");
    }

    void gable(int x,int y,int z,int rx,int rz,String roof,String trim,String wall) {
        phase("双坡屋面","楼梯高边向脊线，从两侧檐口逐排收拢。封山墙后检查漏光。");
        for (int i=0;i<rx;i++) {
            int j=y+i;
            for (int side:new int[]{-1,1}) {
                floor(x-rx+i+1,z+side*(rz-1),x+rx-i-1,z+side*(rz-1),j,wall);
                for (int k=-rz;k<=rz;k++) stairs(x+side*(rx-i),j,z+k,Math.abs(k)==rz?trim:roof,
                        side<0?"east":"west");
            }
        }
        floor(x,z-rz,x,z+rz,y+rx,trim+"_slab");
        if (rx>=4) for (int side:new int[]{-1,1}) put(x,y+1,z+side*(rz-1),"glass");
    }

    void hip(int x,int y,int z,int rx,int rz,boolean curve,String roof) {
        phase(curve?"飞檐与屋脊":"四坡屋面","铺一圈，向内收一格。四角最后点缀，屋脊以台阶收边。");
        int rise=Math.min(rx,rz);
        for (int i=0;i<rise;i++) {
            int a=rx-i,b=rz-i,h=y+(curve?(i+1)/2:i);
            for (int sign:new int[]{-1,1}) {
                for (int u=-a;u<=a;u++)
                    stairs(x+u,h,z+sign*b,roof,sign<0?"south":"north");
                for (int v=1-b;v<b;v++)
                    stairs(x+sign*a,h,z+v,roof,sign<0?"east":"west");
                if (curve && i==0) for (int end:new int[]{-1,1}) {
                    put(x+sign*a,h,z+end*b,WorkshopBlocks.Palette.full(roof));
                    put(x+sign*a,h+1,z+end*b,roof+"_slab");
                }
            }
        }
        int top=y+(curve?(rise+1)/2:rise);
        floor(x-rx+rise,z-rz+rise,x+rx-rise,z+rz-rise,top,roof+"_slab");
        if (curve && rx>rz) for (int side:new int[]{-1,1})
            put(x+side*(rx-rz),top,z,WorkshopBlocks.Palette.full(roof));
    }

    void parapet(int x,int y,int z,int rx,int rz,String wall) {
        ring(x-rx,z-rz,x+rx,z+rz,y,wall);
        for (int side:new int[]{-1,1}) {
            for (int i=-rx;i<=rx;i+=2) put(x+i,y+1,z+side*rz,wall);
            for (int i=-rz;i<=rz;i+=2) put(x+side*rx,y+1,z+i,wall);
        }
    }
    WorkshopPlan finish(String id,String name,String note,boolean sorted) {
        List<Task> tasks=new ArrayList<>(cells.values());
        tasks.addAll(notes);
        return new WorkshopPlan(id,name,note,tasks,sorted);
    }
}
