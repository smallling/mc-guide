package io.github.smallling.mcguide.projects;

import static io.github.smallling.mcguide.projects.Architecture.*;
import static io.github.smallling.mcguide.projects.Draft.*;

final class Frontiers {
    private static final int[] BOTH={-1,1};
    private Frontiers() {}

    static void build(Draft b,Architecture art) {
        switch (art) {
            case MAGE -> {
                for(int y=0;y<=12;y++) {
                    int r=y<3 || y>9?4:3;
                    if (y==0 || y==5 || y==10) b.disk(0,y,0,r,BOARD);
                    b.round(0,y,0,r,y%5==0?"amethyst_block":MASON);
                    if (y%5==2) for(int s:BOTH) {
                        b.put(s*r,y,0,"purple_stained_glass");
                        b.put(0,y,s*r,"purple_stained_glass");
                    }
                }
                b.door(0,1,4,"dark_oak");
                b.put(0,1,0,"enchanting_table");
                for(int s:BOTH) b.fill(2*s,1,-2,2*s,2,2,"bookshelf");
                b.put(2,6,0,"brewing_stand"); b.barrel(2,6,1); b.lamp(2,7,1);
                b.bed(-2,11,0,"purple");
                b.climb(0,-2,1,10,MASON);
                b.disk(0,13,0,5,DARK);
                for (int y=0;y<8;y++) b.disk(y/3,14+y,0,Math.max(1,4-y/2),
                        y==3?"amethyst_block":"purple_concrete");
                b.put(2,22,0,"end_rod");
                for(int s:BOTH) {
                    b.put(5*s,12,0,"chain");
                    b.put(5*s,11,0,"amethyst_block");
                    b.put(5*s,10,0,"end_rod[facing=down]");
                }
                b.check(0,1,0,"试读附魔等级","查看附魔台第三行。确保书架和附魔台之间完全留空，缺光用嵌地灯。");
            }
            case TREE -> {
                b.post(0,-2,0,14,"oak_log");
                for(int s:BOTH) for(int i=1;i<=4;i++) b.put(s*i,i+1,-2,"oak_log[axis=x]");
                b.floor(-5,-5,5,5,6,BOARD); b.ring(-5,-5,5,5,7,FENCE);
                b.room(0,0,6,3,3,4,OAK,POST,BOARD,false);
                b.door(0,7,3,"oak"); b.living(0,0,6,3,3);
                b.gable(0,10,0,4,4,"spruce","dark_oak",OAK);
                for(int s:BOTH) {
                    b.post(s*5,3,7,11,"oak_log"); b.disk(s*5,12,3,3,LEAF); b.disk(s*5,13,3,2,LEAF);
                    b.put(s*4,6,3,"shroomlight");
                }
                b.disk(0,15,-2,4,LEAF); b.disk(0,16,-2,3,LEAF); b.disk(0,17,-2,1,LEAF);
                b.climb(0,-1,1,6,"oak_log");
                b.put(0,0,-1,MASON);
                b.check(0,1,-1,"从地面试爬","到木屋后侧移离开梯井，检查环廊四边。避免在树冠点火。");
            }
            case SKY -> {
                for(int i=0;i<6;i++) b.disk(0,i,0,1+i,i==5?"grass_block":i==4?"dirt":"stone");
                b.room(-1,-1,5,3,2,4,PAPER,POST,BOARD,false);
                b.gable(-1,9,-1,4,3,"spruce","dark_oak",PAPER);
                b.door(-1,6,1,"spruce");
                b.bed(-3,6,-2,"cyan"); b.barrel(1,6,-2); b.lamp(1,7,-2);
                b.tree(4,6,0,true);
                b.round(0,6,0,6,FENCE);
                b.cut(0,6,6); b.put(0,5,6,"water");
                for(int i=-3;i<=3;i++) b.planting(i,5,4,i%2==0?"cornflower":"poppy");
                b.check(0,5,6,"地面接水确认","让水柱落入预备池。先走临时梯下地，确认水流与落点后再用水梯。");
            }
            case MINE -> {
                b.phase("矿道","底部先探查熔岩。封住头顶沙砾，每隔四格支一架，轨道最后接。");
                b.floor(-3,0,3,11,0,"cobbled_deepslate");
                for(int z=0;z<12;z++) {
                    for(int s:BOTH) {
                        b.post(s*3,z,1,3,z%4==0?POST:"tuff");
                        b.put(2*s,4,z,z%4==0?BOARD:MASON);
                        if(z%4==0) b.hang(2*s,3,z);
                    }
                    b.floor(-1,z,1,z,5,z%4==0?POST:MASON);
                    b.put(0,1,z,z==6?"powered_rail[shape=north_south]":"rail[shape=north_south]");
                    if(z==6) b.put(0,0,z,"redstone_block");
                    b.fill(-1,1,z,-1,2,z,"air");
                    b.fill(1,1,z,1,2,z,"air");
                    b.post(0,z,2,4,"air");
                }
                b.barrel(-2,1,1);
                b.check(0,1,6,"确认供电和头部净空","动力轨常亮，两头接线或临时封挡。空车通行再乘车。");
            }
            case VAULT -> {
                for(int y:new int[]{0,5}) {
                    b.room(0,0,y,5,5,5,TILE,"polished_basalt",MASON,true);
                    for(int s:BOTH) {
                        b.fill(4*s,y+1,-4,4*s,y+2,2,"barrel[facing="+(s<0?"east":"west")+"]");
                        b.floor(2*s,-3,2*s,3,y,LIGHT);
                    }
                }
                b.living(0,0,5,4,4);
                b.floor(-5,-5,5,5,10,TILE); b.floor(-2,-4,2,-2,10,"glass");
                b.ring(-2,-5,2,-2,11,"iron_bars"); b.cut(0,11,-2);
                b.climb(0,-4,1,10,"polished_basalt");
                b.put(0,1,0,"crafting_table");
                b.check(0,10,-4,"从天井撤离","沿后墙爬到地面，梯口两侧建护栏。封顶前逐层走一圈。");
            }
            case DUNGEON -> {
                b.floor(-6,-5,6,5,0,"cracked_stone_bricks");
                for(int j=1;j<=5;j++) b.ring(-6,-5,6,5,j,j==1?"mossy_stone_bricks":MASON);
                b.clear(-1,1,5,1,3,5);
                b.floor(-6,-5,6,5,6,TILE);
                b.phase("地牢拱门","门洞留三格宽，火光放两侧。入内前先确认照明，再开铁栏旁的门。");
                b.floor(-3,5,3,6,0,MASON);
                for(int side:BOTH) {
                    b.post(2*side,6,1,4,"chiseled_stone_bricks");
                    b.put(side,4,6,"stone_brick_stairs[half=top,facing="+(side<0?"west":"east")+"]");
                    b.post(5*side,6,1,4,"mossy_stone_bricks");
                    for(int i=3;i<=4;i++) b.post(i*side,5,2,3,"iron_bars");
                    b.put(5*side,5,6,"soul_lantern");
                }
                b.floor(-2,6,2,6,5,DARK);
                b.put(0,5,6,LIGHT);
                for(int s:BOTH) {
                    b.fill(2*s,1,-4,2*s,4,4,"iron_bars");
                    b.cut(2*s,1,0); b.cut(2*s,2,0);
                    b.put(2*s,1,0,"dark_oak_fence_gate[facing=east]");
                    b.put(4*s,6,0,LIGHT); b.barrel(5*s,1,-4);
                    for(int z=-4;z<=4;z+=4) b.post(s*3,z,1,5,"chiseled_stone_bricks");
                    b.floor(2*s,-4,2*s,4,5,DARK);
                }
                for(int z=-3;z<=3;z+=3) b.hang(0,5,z);
            }
            case GROTTO -> {
                b.floor(-6,-4,6,5,0,MASON);
                for(int y=1;y<=7;y++) {
                    int r=6-Math.max(0,y-3);
                    for(int s:BOTH) for(int z=-4;z<=4;z++)
                        b.put(s*r,y,z,(y+z)%3==0?"mossy_cobblestone":"andesite");
                    b.floor(-r,-4,r,-4,y,"stone");
                }
                b.floor(-2,-4,2,4,8,"stone");
                b.room(0,0,0,3,3,4,BOARD,POST,OAK,false);
                b.living(0,0,0,3,3); b.door(0,1,3,"spruce");
                b.floor(-3,-3,3,3,4,OAK);
                for(int s:BOTH) {
                    b.post(s*3,4,1,3,LEAF); b.put(s*3,4,4,"glowstone");
                    b.planting(s*4,0,4,"poppy");
                }
                b.floor(4,-2,4,2,0,"farmland[moisture=7]");
                b.floor(4,-2,4,2,1,"wheat"); b.put(5,0,0,"water");
                b.put(5,-1,0,MASON);
                b.put(4,4,0,"glowstone");
            }
            case DOME -> {
                b.phase("耐压舱","先做海床平台，逐圈封壳。带水肺和回程方块，排水前不能摘头盔。");
                b.disk(0,0,0,6,"prismarine_bricks");
                for(int y=1;y<=6;y++) {
                    int r=6-Math.max(0,y-3);
                    b.round(0,y,0,r,y==1||y==4?"prismarine":"light_blue_stained_glass");
                    if (y>3) b.round(0,y-1,0,r,"light_blue_stained_glass");
                }
                b.disk(0,7,0,3,"glass"); b.put(0,7,0,LIGHT);
                for(int s:BOTH) {
                    b.put(3*s,0,0,LIGHT); b.put(0,0,s*3,LIGHT);
                    b.fill(s*4,1,-2,s*4,2,0,"barrel[facing="+(s<0?"east":"west")+"]");
                }
                b.bed(-2,1,-3,"light_blue"); b.put(2,1,-3,"crafting_table");
                b.fill(-1,0,6,1,3,9,"prismarine_bricks");
                b.clear(0,1,6,0,2,9);
                b.door(0,1,6,"warped"); b.door(0,1,9,"warped");
                b.check(0,2,8,"双门逐道验水","先关外门排水，再开内门检查。发现渗漏立即撤回备用气室；不要把投影当作空气。");
            }
            case PORT -> {
                b.floor(-3,-6,3,6,3,BOARD);
                for (int s:BOTH) for (int z=-6;z<=6;z+=4) {
                    b.post(3*s,z,0,4,POST); b.lamp(3*s,5,z);
                }
                b.room(0,-3,3,2,2,3,OAK,POST,BOARD,false);
                b.gable(0,6,-3,3,3,"spruce","deepslate_tile",OAK);
                b.door(0,4,-1,"spruce");
                b.barrel(-1,4,-4); b.put(1,4,-4,"smoker[facing=south]");
                b.floor(-7,1,7,2,3,BOARD);
                for(int s:BOTH) b.post(s*7,1,0,4,POST);
                b.check(0,4,4,"确认上下船落脚点","水面应紧贴甲板下方。侧向靠岸试上下船，泊位留两格净宽。");
            }
            case SLOOP -> {
                b.phase("龙骨与船壳","水线设在相对高度 2，先搭船坞或临时平台，封完船底再排水。");
                b.floor(0,-7,0,7,0,POST);
                for(int z=-8;z<=8;z++) {
                    int w=Math.min(3,9-Math.abs(z));
                    b.floor(1-w,z,w-1,z,1,"dark_oak_planks");
                    b.floor(-w,z,w,z,2,BOARD);
                    b.floor(-w,z,w,z,3,OAK);
                    for(int s:BOTH) b.put(s*w,4,z,Math.abs(z)%4==2?POST:FENCE);
                }
                b.room(0,-5,3,2,2,3,BOARD,POST,OAK,false); b.door(0,4,-3,"spruce");
                b.floor(-2,-7,2,-3,6,"dark_oak_slab");
                b.bed(-1,4,-6,"blue"); b.barrel(1,4,-6);
                b.post(0,0,4,15,POST);
                b.fill(-4,13,0,4,13,0,"spruce_log[axis=x]");
                for(int y=6;y<=12;y++) {
                    int k=y==6||y==12?0:y==7||y==11?1:2;
                    for(int x=-3;x<=3;x++) if(x!=0 || k!=0)
                        b.put(x,y,k,y==8||y==11?"cyan_wool":"white_wool");
                }
                b.floor(0,-2,0,-1,15,"red_wool");
                b.cut(-3,4,1); b.cut(3,4,1);
                for(int side:BOTH) {
                    b.barrel(side,4,6);
                    b.put(2*side,4,7,POST);
                    b.put(2*side,5,7,PLANK);
                    b.put(3*side,4,3,"oak_fence_gate[facing=east]");
                    b.put(3*side,3,3,POST);
                    b.put(3*side,4,1,"dark_oak_fence_gate[facing=east]");
                }
                b.post(0,8,4,5,POST); b.lamp(0,6,8);
                b.check(0,4,1,"沿舷侧检查船舱","桅杆两侧可通行。船舱睡前先查照明，船只本体不能驾驶。");
            }
            default -> throw new IllegalArgumentException();
        }
    }
}
