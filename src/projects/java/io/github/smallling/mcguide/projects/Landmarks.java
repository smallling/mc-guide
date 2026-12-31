package io.github.smallling.mcguide.projects;

import static io.github.smallling.mcguide.projects.Architecture.*;
import static io.github.smallling.mcguide.projects.Draft.*;

final class Landmarks {
    private static final int[] SIDES={-1,1};
    private Landmarks() {}

    static void medieval(Draft b,Architecture art) {
        switch (art) {
            case KEEP -> {
                b.room(0,0,0,5,4,6,MASON,"polished_andesite",MASON,false);
                b.floor(-5,-4,5,4,6,MASON);
                b.parapet(0,7,0,5,4,MASON);
                b.living(0,0,0,4,4);
                b.clear(-1,1,4,1,4,4);
                b.floor(-1,5,1,7,0,MASON);
                b.climb(0,-3,1,6,MASON);
                for(int s:SIDES) {
                    int x=s*6;
                    b.room(x,3,0,2,2,9,MASON,"cracked_stone_bricks",MASON,false);
                    b.floor(x-2,1,x+2,5,9,MASON);
                    b.parapet(x,10,3,2,2,MASON);
                    b.clear(s*4,1,2,s*4,3,2);
                    b.cut(s*5,1,2); b.cut(s*5,2,2);
                    b.climb(x,2,1,9,MASON);
                    b.barrel(x,1,4); b.lamp(x,2,4);
                    b.post(s*2,4,1,4,"chiseled_stone_bricks");
                    b.post(s*3,5,1,2,MASON); b.lamp(s*3,3,5);
                    b.post(x,6,5,8,"red_wool");
                    b.post(x,5,12,14,FENCE);
                    b.floor(x-1,5,x+1,5,15,"red_wool");
                }
                b.check(0,1,4,"检查门洞与登城梯","门内中央留三格路，左右各有一处塔梯，第三处沿后墙上平台。");
            }
            case INN -> {
                b.room(0,0,0,5,4,4,MASON,POST,BOARD,false);
                b.room(0,0,4,5,4,4,PAPER,POST,OAK,false);
                b.door(0,1,4,"spruce");
                b.gable(0,8,0,6,5,"spruce","deepslate_tile",PAPER);
                for (int s:SIDES) {
                    b.post(s*3,4,1,7,POST);
                    b.post(s*2,6,1,3,FENCE);
                    b.stairs(s*3,1,0,"spruce","north");
                    b.stairs(s*3,1,2,"spruce","south");
                    b.put(s*3,1,1,"spruce_slab[type=top]");
                    b.lamp(s*3,2,1);
                    b.bed(s*4,5,-3,"blue"); b.bed(s*4,5,1,"red");
                    b.barrel(s*4,5,0); b.lamp(s*4,6,0);
                }
                b.floor(-3,5,3,6,0,MASON);
                b.floor(-2,5,2,6,4,BOARD);
                b.hang(0,3,6);
                b.fill(-4,1,-1,1,1,-1,"dark_oak_slab[type=top]");
                b.fill(-4,1,-3,-2,2,-3,"barrel[facing=south]");
                b.put(-1,1,-3,"smoker[facing=south]");
                b.climb(3,-3,1,4,POST);
                b.post(-3,-3,8,13,"bricks");
                b.put(-3,14,-3,"brick_wall");
                b.check(0,1,4,"确认客房动线","沿@东侧绕过吧台，后墙梯上楼，依次检查四张床能否使用。");
            }
            case SMITH -> {
                b.room(0,-2,0,4,3,4,MASON,"polished_basalt",MASON,false);
                b.gable(0,4,-2,5,4,"deepslate_tile","stone_brick",MASON);
                b.clear(-1,1,1,1,3,1);
                b.floor(-4,2,4,6,0,MASON);
                b.floor(-4,3,4,6,4,TILE);
                for(int s:SIDES) {
                    b.post(4*s,6,1,3,MASON);
                    b.hang(s*3,3,5); b.barrel(s*3,1,-4);
                }
                b.put(-2,1,4,"anvil"); b.put(2,1,3,"smithing_table");
                b.put(2,1,4,"water_cauldron[level=3]");
                b.put(-2,1,3,"grindstone[face=floor]");
                b.fill(-1,1,-4,1,1,-4,"blast_furnace[facing=south]");
                b.post(0,-4,2,10,"bricks");
                b.put(0,11,-4,"brick_wall");
                b.lamp(-3,2,-4);
            }
            case WALL -> {
                b.phase("外城","把未开垛口的平直侧朝城内。连续拼接前先核对接缝。");
                b.fill(0,0,-1,11,4,1,MASON);
                b.fill(0,5,-2,11,5,2,"stone_bricks");
                for(int x=0;x<12;x++) {
                    b.put(x,6,-2,MASON); b.put(x,6,2,"stone_brick_wall");
                    if(x%2==0) b.put(x,7,-2,MASON);
                    if(x%6==0) {
                        b.post(x,-2,0,6,"polished_andesite");
                        b.lamp(x,8,-2);
                    }
                }
                b.cut(3,6,2); b.cut(3,5,2); b.climb(3,2,1,5,MASON);
                b.put(3,0,2,MASON);
                b.check(3,6,2,"守住梯口","上城后侧移到步道，接缝齐平后再拆临时防坠护栏。");
            }
            default -> throw new IllegalArgumentException();
        }
    }

    static void city(Draft b,Architecture art) {
        switch (art) {
            case VILLA,FLATS -> {
                int n=art==VILLA?2:4;
                for (int j=0;j<n;j++) {
                    int x=art==VILLA?j*2:0, y=4*j;
                    b.room(x,0,y,5,4,4,"light_blue_stained_glass",IVORY,"smooth_quartz",true);
                    b.ring(x-5,-4,x+5,4,y,IVORY);
                    b.living(x,0,y,5,4);
                    int wing=j%2==0?-1:1;
                    b.fill(x+wing*3,y+1,4,x+wing*3,y+3,4,"stripped_oak_log");
                    b.floor(x-5,5,x+5,6,y,IVORY);
                    b.floor(x-4,6,x+4,6,y+1,"light_blue_stained_glass_pane");
                    b.floor(x-4,5,x-2,5,y+1,LEAF);
                    b.door(x,y+1,4,"birch");
                    for(int s:SIDES) b.put(x+5*s,y,5,LIGHT);
                }
                b.clear(-1,1,6,1,1,6);
                int x=art==VILLA?2:0;
                b.floor(x-5,-4,x+5,4,n*4,IVORY);
                b.ring(x-5,-4,x+5,4,n*4+1,"glass_pane");
                b.climb(0,-3,1,n*4,IVORY);
                b.floor(x+2,-2,x+4,-2,n*4+1,LEAF);
                b.fill(x-4,n*4+1,1,x-2,n*4+1,1,"quartz_slab[type=top]");
                if (art==VILLA) {
                    b.tree(-5,1,8,true);
                    b.floor(-7,7,7,10,0,"grass_block");
                    b.floor(-1,7,1,10,0,"smooth_quartz");
                    b.fill(6,1,4,6,3,4,IVORY);
                }
                b.check(0,1,4,"核对共用后梯","门外留出直路，逐层检查后墙梯口和露台护栏。");
            }
            case POOL -> {
                b.floor(-7,-5,7,5,0,"cyan_terracotta");
                b.fill(-6,1,-4,6,2,4,"water");
                for(int y=1;y<=2;y++) b.ring(-7,-5,7,5,y,IVORY);
                b.floor(-6,-4,-3,4,1,"prismarine");
                for (int i:new int[]{-5,0,5}) for(int s:SIDES) b.put(i,i<0?1:0,3*s,LIGHT);
                b.floor(-7,6,7,9,2,"smooth_quartz");
                for(int s:SIDES) {
                    b.post(6*s,8,3,5,"quartz_pillar");
                    b.fill(3*s,3,6,3*s,3,7,"spruce_slab");
                    b.stairs(3*s,3,8,"spruce","south");
                }
                for(int i=-6;i<=6;i++) b.floor(i,7,i,9,6,(i&1)==0?"cyan_wool":"white_wool");
                b.fill(-7,3,-2,-7,5,2,"quartz_block");
                b.put(-6,5,0,"stone_button[face=wall,facing=east]");
                b.put(-7,3,4,"barrel[facing=up]");
                b.check(-5,3,4,"从浅水端测试","插入梯子或踏步供上岸；跳水前检查水深，浅处不要高跳。");
            }
            case MALL -> {
                b.room(0,0,0,7,6,5,"glass",IVORY,"smooth_quartz",true);
                b.clear(-2,1,6,2,4,6);
                b.floor(-7,-6,7,6,5,IVORY);
                for(int i=0;i<3;i++) b.floor(-2+i,-6,2-i,6,5+i,"light_blue_stained_glass");
                for(int s:SIDES) {
                    b.floor(3*s,-5,3*s,5,5,LIGHT);
                    for(int z: new int[]{-3,3}) {
                        b.fill(s*3,1,z-1,s*3,1,z+1,s*z>0?"cyan_concrete":"yellow_concrete");
                        b.fill(s*6,1,z-1,s*6,2,z+1,"barrel[facing="+(s<0?"east":"west")+"]");
                        b.put(5*s,1,z-1,z<0?"smoker":"crafting_table");
                        b.hang(3*s,4,z);
                    }
                }
                b.floor(-1,-5,1,5,1,"light_gray_carpet");
            }
            case FACTORY -> {
                b.room(0,0,0,7,5,5,"bricks",DARK,"polished_andesite",false);
                b.clear(-1,1,5,1,4,5);
                for(int k=-6;k<=4;k+=5) {
                    for(int i=0;i<4;i++) {
                        b.floor(k+i,-5,k+i,5,5+i,COPPER);
                        for(int s:SIDES) b.post(k+i,5*s,5,5+i,"bricks");
                    }
                    b.fill(k+4,5,-5,k+4,8,5,"glass");
                }
                for(int s:SIDES) {
                    b.post(5*s,-4,1,12,"bricks");
                    b.put(5*s,10,-4,"white_concrete");
                    b.put(5*s,13,-4,"brick_wall");
                }
                b.fill(-6,1,-2,-6,1,4,"furnace[facing=east]");
                b.fill(6,1,-2,6,2,4,"barrel[facing=west]");
                b.floor(-1,-4,1,4,0,"yellow_terracotta");
                for(int i=-3;i<=3;i+=3) b.put(0,0,i,LIGHT);
            }
            case CLOCK -> {
                b.room(0,0,0,3,3,12,"bricks",DARK,MASON,false);
                b.door(0,1,3,"dark_oak");
                b.floor(-3,-3,3,3,12,COPPER);
                b.hip(0,16,0,4,4,false,"deepslate_tile");
                b.ring(-3,-3,3,3,13,"iron_bars");
                for(int i:SIDES) for(int k:SIDES) b.post(i*3,k*3,13,15,COPPER);
                b.climb(0,-2,1,12,DARK);
                b.put(2,1,0,"bell");
                for(int i=-3;i<=3;i++) for(int j=-3;j<=3;j++) {
                    int r=i*i+j*j;
                    if (r<=10) b.put(i,8+j,4,r>=8?"waxed_cut_copper":r==0?LIGHT:IVORY);
                }
                for(int i=0;i<3;i++) b.put(0,8+i,5,DARK);
                b.put(1,8,5,DARK);
                b.check(2,1,0,"试敲报时钟","钟面固定显示三点。右键敲底层钟；交易区附近敲钟会影响村民。");
            }
            case SHOP -> {
                b.room(0,0,0,5,4,5,"bricks","waxed_cut_copper",MASON,false);
                b.gable(0,5,0,6,5,"deepslate_tile","stone_brick","bricks");
                b.clear(-1,1,4,1,3,4);
                for(int x=-2;x<=2;x++) for(int y=-2;y<=2;y++)
                    if (x*x+y*y<=5 && x*x+y*y>0) b.put(x,y+6,5,
                            Math.abs(x)==2 || Math.abs(y)==2 ? COPPER:"waxed_cut_copper");
                b.put(0,6,5,LIGHT);
                b.fill(-4,1,-3,-4,2,1,"barrel[facing=east]");
                b.fill(-4,3,-3,4,3,-3,COPPER);
                b.put(4,1,-3,"blast_furnace[facing=west]");
                b.put(4,2,-3,COPPER);
                b.put(4,1,-1,"stonecutter"); b.put(4,1,1,"anvil"); b.put(4,1,2,"smithing_table");
                b.put(0,1,0,"crafting_table"); b.put(0,0,2,LIGHT);
            }
            default -> throw new IllegalArgumentException();
        }
    }
}
