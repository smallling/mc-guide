package io.github.smallling.mcguide.projects;

import static io.github.smallling.mcguide.projects.Architecture.*;
import static io.github.smallling.mcguide.projects.Draft.*;

final class Courtyards {
    private static final int[] BOTH={-1,1};
    private static final String RED="stripped_mangrove_log", VERMILION="red_terracotta", JADE="dark_prismarine";
    private Courtyards() {}

    static void build(Draft b,Architecture art) {
        switch (art) {
            case SHRINE -> {
                b.room(0,-2,1,4,3,4,PAPER,RED,BOARD,false);
                b.hip(0,5,-2,6,5,true,"deepslate_tile");
                b.floor(-5,-6,5,2,0,MASON); b.floor(-5,-6,5,2,1,BOARD);
                b.door(0,2,1,"mangrove");
                b.floor(-1,4,1,10,0,MASON);
                for(int i=-1;i<=1;i++) b.stairs(i,1,3,"stone_brick","north");
                for(int s:BOTH) {
                    b.post(3*s,2,2,4,RED); b.put(2*s,5,2,RED); b.hang(2*s,4,2);
                    b.post(2*s,8,0,5,RED);
                    b.put(2*s,0,8,DARK); b.put(2*s,1,8,DARK);
                    b.pole(3*s,0,5);
                    b.barrel(3*s,2,-4); b.lamp(3*s,3,-4);
                    b.tree(7*s,1,4,true);
                    b.put(7*s,0,4,"grass_block");
                }
                b.floor(-3,8,3,8,4,"mangrove_planks");
                b.floor(-4,8,4,8,6,"mangrove_planks");
                b.floor(-4,8,4,8,7,CAP); b.put(0,5,8,"chiseled_stone_bricks");
                b.put(0,2,-3,"bell");
                b.check(0,1,9,"沿参道看门廊","站在鸟居外沿，门、石阶与正厅应共用中轴。");
            }
            case ZEN -> {
                b.floor(-6,-4,6,4,0,"smooth_stone");
                b.floor(-6,-4,6,4,1,"gravel");
                b.ring(-6,-4,6,4,1,MASON);
                for(int i=-5;i<=5;i+=2) b.floor(i,-3,i,3,1,"white_concrete_powder");
                int[][] rocks={{-3,-1,2},{-2,0,1},{2,1,1},{3,0,3},{-4,2,1}};
                for(int[] p:rocks) b.post(p[0],p[1],2,1+p[2],"andesite");
                for(int i=-2;i<=3;i++) b.put(i%2,2,i,STONE);
                b.fill(-6,2,-4,6,4,-4,PAPER);
                for (int x=-6;x<=6;x+=3) b.post(x,-4,2,5,POST);
                b.clear(-2,3,-4,2,4,-4);
                b.floor(-6,-4,6,-4,5,TILE);
                b.tree(0,1,-6,true);
                b.floor(-2,4,2,6,1,BOARD);
                b.stairs(-1,2,5,"spruce","west"); b.stairs(1,2,5,"spruce","east");
                b.put(0,2,5,"spruce_slab[type=top]"); b.lamp(0,3,5);
            }
            case SPRING -> {
                b.floor(-6,-5,6,5,0,"smooth_basalt");
                b.floor(-6,-5,6,5,1,BOARD);
                b.ring(-6,-5,6,5,2,FENCE); b.cut(0,2,5);
                for (int s:BOTH) {
                    int x=3*s;
                    b.floor(x-2,-2,x+2,3,1,"andesite");
                    b.floor(x-1,-1,x+1,2,1,"water");
                    b.post(x,-4,2,4,POST);
                    b.barrel(x-s,2,-4); b.hang(x,4,-3);
                    b.put(x,0,0,LIGHT);
                    b.post(6*s,0,2,4,"bamboo_block");
                    b.lamp(6*s,5,0);
                }
                b.floor(-5,-5,5,-3,5,BOARD);
                b.hip(0,6,-4,6,2,true,"deepslate_tile");
                b.check(0,2,4,"逐池注水","用水桶补满两池；暖色灯是装饰，水不会加热。沿中央木廊从任一侧出池。");
            }
            case GOJU,PAGODA -> tower(b,art==GOJU);
            case COURT -> {
                b.floor(-10,-9,10,9,0,MASON);
                b.ring(-10,-9,10,9,1,PAPER); b.ring(-10,-9,10,9,2,PAPER);
                b.ring(-10,-9,10,9,3,TILE);
                b.room(0,-6,0,5,3,4,PAPER,RED,BOARD,false);
                b.hip(0,4,-6,6,4,true,"deepslate_tile");
                b.door(0,1,-3,"dark_oak");
                b.living(0,-6,0,5,3);
                for (int s:BOTH) {
                    int x=s*8;
                    b.room(x,1,0,2,4,4,PAPER,POST,BOARD,false);
                    b.hip(x,4,1,3,5,true,"deepslate_tile");
                    b.clear(s*6,1,1,s*6,2,1);
                    if(s<0) {
                        b.bed(x,1,-2,"yellow"); b.barrel(x,1,4); b.lamp(x,2,4);
                    } else {
                        b.fill(9,1,-2,9,1,0,"smoker[facing=west]");
                        b.fill(9,1,2,9,2,4,"barrel[facing=west]");
                        b.put(8,0,1,LIGHT);
                    }
                    b.floor(3*s-1,0,3*s+1,2,0,"grass_block");
                    b.tree(3*s,1,1,s<0);
                    b.post(2*s,9,1,3,RED); b.put(2*s,4,8,RED); b.hang(2*s,3,8);
                }
                b.fill(-5,1,7,5,3,7,PAPER);
                b.clear(-1,1,7,1,3,9);
                b.hip(0,4,8,6,2,true,"deepslate_tile");
                b.floor(-1,-2,1,9,0,"polished_andesite");
                b.check(0,1,9,"从中门巡院","向前进正房，@西厢作客房，@东厢看炉灶和木桶。院墙与屋顶相接处检查漏光。");
            }
            case CANAL -> {
                b.floor(-7,-6,7,6,0,MASON);
                b.floor(-7,-6,7,6,1,"grass_block");
                b.floor(-6,-2,6,2,1,"water");
                b.floor(-1,-3,1,3,2,BOARD);
                for(int s:BOTH) {
                    for(int x=-1;x<=1;x++) b.stairs(x,2,4*s,"spruce",s<0?"south":"north");
                    b.floor(s,-2,s,2,3,FENCE);
                    b.tree(s*5,2,4,true); b.put(s*4,2,-1,"lily_pad");
                    b.pole(s*2,2,-4);
                }
                b.fill(-7,2,6,7,6,6,IVORY);
                b.floor(-7,6,7,6,7,TILE);
                for(int x=-2;x<=2;x++) for(int h=-2;h<=2;h++) {
                    int r=x*x+h*h;
                    if(r<=5) b.cut(x,4+h,6);
                    else b.put(x,4+h,6,DARK);
                }
                b.floor(-3,-6,3,-4,1,BOARD);
                b.hip(0,6,-5,4,2,true,"dark_prismarine");
                for(int s:BOTH) b.post(s*3,-5,2,5,RED);
                b.put(0,2,-5,"crafting_table");
                b.check(0,2,5,"穿门过桥","桥面不封两端，护栏在两侧。先围合水岸，通水后核查踏步。");
            }
            case GAZEBO -> {
                b.disk(0,0,0,5,MASON);
                b.disk(0,1,0,4,BOARD);
                for(int s:BOTH) {
                    b.post(4*s,0,2,5,RED);
                    for(int k:BOTH) {
                        b.post(2*s,k*3,2,5,RED);
                        b.stairs(2*s,2,k,"spruce",s<0?"west":"east");
                    }
                    b.stairs(0,1,s*5,"stone_brick",s<0?"south":"north");
                }
                b.put(0,2,0,"spruce_slab[type=top]"); b.lamp(0,3,0);
                b.phase("六角攒尖顶","在梁上铺出完整六边形，向上逐层内收，金顶最后装。");
                for(int i=-5;i<=5;i++) for(int z=-4;z<=4;z++) {
                    // Hexagonal distance partitions the roof without gaps along the diagonals.
                    int ring=Math.max((5*Math.abs(z)+3)/4,(3*Math.abs(i)+2*Math.abs(z)+2)/3);
                    if(ring>5) continue;
                    int y=6+(5-ring)/2;
                    b.put(i,y,z,(ring&1)==1?JADE:"dark_prismarine_slab");
                }
                for(int side:BOTH) {
                    b.put(5*side,7,0,"dark_prismarine_slab");
                    for(int end:BOTH) b.put(2*side,7,end*4,"dark_prismarine_slab");
                }
                b.post(0,0,8,11,JADE); b.put(0,12,0,"gold_block");
            }
            default -> throw new IllegalArgumentException();
        }
    }

    private static void tower(Draft b,boolean shrine) {
        int n=shrine?5:7;
        for(int floor=0;floor<n;floor++) {
            int y=floor*5, r=Math.max(2,(shrine?5:4)-floor/2);
            b.phase("第 "+(floor+1)+" 重","四边对齐中心线。沿塔心预留爬梯井，檐角收在本层之外。");
            if (shrine) {
                b.room(0,0,y,r,r,4,PAPER,RED,BOARD,false);
                b.hip(0,y+4,0,r+2,r+2,true,"deepslate_tile");
                if (floor<n-1) {
                    int next=Math.max(2,5-(floor+1)/2);
                    b.clear(-next,y+4,-next,next,y+7,next);
                }
                for (int s:BOTH) b.hang(s*r, y+3, r+2);
            } else {
                b.disk(0,y,0,r,MASON);
                for(int j=1;j<=3;j++) {
                    b.round(0,y+j,0,r,VERMILION);
                    for(int s:BOTH) {
                        b.put(s*r,y+j,0,j==2?LIGHT:PAPER);
                        b.put(0,y+j,s*r,j==2?LIGHT:PAPER);
                    }
                }
                b.disk(0,y+4,0,r+1,JADE);
                b.round(0,y+4,0,r+2,"dark_prismarine_slab");
            }
            b.put(1,y+1,0,"barrel[facing=west]");
            if (shrine) b.lamp(1,y+2,0);
        }
        int top=5*n;
        b.door(0,1,shrine?5:4,"mangrove");
        b.climb(0,-1,1,top-5,POST);
        if (!shrine) {
            b.disk(0,top,0,2,JADE);
            b.disk(0,top+1,0,1,JADE);
        }
        b.post(0,0,top+2,top+4,DARK); b.put(0,top+5,0,"gold_block");
        b.put(0,top+6,0,"lightning_rod");
        b.check(0,1,-1,"每层停靠后再上梯","从塔心上下，先在地面检查一整层的封边。塔刹最后装，雷雨天避免登顶。");
    }
}
