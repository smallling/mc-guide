package io.github.smallling.mcguide.projects;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.github.smallling.mcguide.projects.Blueprint.*;
import static io.github.smallling.mcguide.projects.Tile.*;

/**
 * Small diagram primitives derived from final, non-air steps. Sixteenth-block coordinates
 * retain stair direction, headroom, entries and window depth. No texture or world access.
 * The game and offline drawing use the same cuboids, including the source step of each.
 */
final class HomeModel {
    static final int PLAIN=0, WOOD=1, LOG=2, ROCK=3, WINDOW=4, LIT=5, GREEN=6, FABRIC=7, POOL=8;
    private final List<int[]> boxes = new ArrayList<>();
    private final Map<Pos, Tile> tiles = new HashMap<>();
    private int index, facing;
    private Pos at;

    static List<int[]> build(BuildPlan plan) {
        var result = new HomeModel();
        for (var cell : plan.steps()) {
            if (cell.tile()==CHECK) continue;
            if (cell.tile()==AIR) result.tiles.remove(cell.at());
            else result.tiles.put(cell.at(),cell.tile());
        }
        for (int i=0;i<plan.length();i++) {
            var cell=plan.at(i);
            if (result.tiles.get(cell.at())!=cell.tile()) continue;
            result.index=i;
            result.at=cell.at();
            result.facing=cell.facing()==null?0:cell.facing().ordinal();
            result.detail(cell.tile());
        }
        return List.copyOf(result.boxes);
    }

    // step, x, y, z, width, height, depth, sRGB, surface. Local +Z is the labelled face.
    private void box(int x,int y,int z,int w,int h,int d,int color,int surface) {
        for (int i=0;i<facing;i++) {
            int u=x, v=w;
            x=16-z-d; z=u; w=d; d=v;
        }
        boxes.add(new int[]{index,16*at.x()+x,16*at.y()+y,16*at.z()+z,w,h,d,color,surface});
    }
    private void box(int x,int y,int z,int w,int h,int d,int color) { box(x,y,z,w,h,d,color,PLAIN); }
    private void cube(int color,int surface) { box(0,0,0,16,16,16,color,surface); }

    private void fence(boolean glass) {
        int color=glass?0x8bcbc9:0x845235, type=glass?WINDOW:WOOD;
        box(6,0,6,4,16,4,color,type);
        for (int i=0;i<4;i++) {
            Tile other = tiles.get(at.plus(Face.values()[i].offset));
            if (other==null || other==LAMP || other==PENDANT || other==POPPY || other==YELLOW) continue;
            facing=i;
            if (glass) box(7,0,9,2,16,7,color,type);
            else for (int y:new int[]{6,12}) box(7,y,10,2,3,6,color,type);
        }
    }

    private void detail(Tile t) {
        switch (t) {
            case OAK -> cube(0xd6a265,WOOD);
            case FIR -> cube(0x935b33,WOOD);
            case PALE -> cube(0xe9d497,WOOD);
            case POST -> cube(0x684027,LOG);
            case BEAM -> cube(0x562f21,LOG);
            case COBBLE -> cube(0x8d8b82,ROCK);
            case MASONRY -> cube(0xa6a7a1,ROCK);
            case BRICK -> cube(0xc56347,ROCK);
            case FLUE -> box(4,0,4,8,16,8,0xba5e45,ROCK);
            case SHALE -> cube(0x454c59,ROCK);
            case TEAL -> cube(0x288b81,WOOD);
            case IVORY -> cube(0xf8f1de,PLAIN);
            case OXIDE -> cube(0xb0472c,PLAIN);
            case SAIL -> cube(0xfff4d5,FABRIC);
            case STRIPE -> cube(0x138798,FABRIC);
            case LEAVES -> cube(0x75a64b,GREEN);
            case DIRT -> {
                box(0,0,0,16,13,16,0x885638,PLAIN);
                box(0,13,0,16,3,16,0x70a94b,GREEN);
            }
            case FARMLAND -> box(0,0,0,16,15,16,0x754024,WOOD);
            case WATER -> box(0,0,0,16,14,16,0x2cb0c2,POOL);
            case GLASS -> cube(0x8ed5df,WINDOW);
            case PANE -> fence(true);
            case FENCE -> fence(false);
            case ROOF, EAVE, STOOP -> {
                int color=t==ROOF?0x945835:t==EAVE?0x424954:0x98958d, style=t==ROOF?WOOD:ROCK;
                box(0,0,0,16,8,16,color,style);
                box(0,8,8,16,8,8,color,style);
            }
            case CAP, RIDGE -> box(0,0,0,16,8,16,t==CAP?0x545966:0x995f37,t==CAP?ROCK:WOOD);
            case HAY -> {
                cube(0xefbb39,LOG);
                for (int y : new int[]{3,12}) box(0,y,0,16,2,16,0xb54d28);
            }
            case WOOD_DOOR, WOOD_TOP -> {
                box(0,0,0,16,16,3,0xa36a3f,LOG);
                box(0,6,0,16,2,4,0x56443b);
                if (t==WOOD_DOOR) box(2,12,0,3,3,5,0xffbd44);
            }
            case LADDER -> {
                for (int x:new int[]{2,12}) box(x,0,0,2,16,2,0x976330);
                for (int y=2;y<16;y+=4) box(2,y,1,12,2,2,0xcf904b);
            }
            case PENDANT, LAMP -> {
                int b=t==PENDANT?4:0;
                box(4,b,4,8,2,8,0x403337);
                box(5,b+2,5,6,6,6,0xffcb59,LIT);
                box(4,b+8,4,8,2,8,0x583433);
                box(7,b+10,7,2,t==PENDANT?2:3,2,0x433331);
            }
            case GLOWSTONE -> cube(0xffce5b,LIT);
            case HEARTH -> {
                box(0,0,0,16,7,16,0x68472b,WOOD);
                box(3,7,3,10,5,10,0xff8922,LIT);
            }
            case POPPY, YELLOW -> {
                box(7,0,7,2,8,2,0x5e8531);
                box(4,4,7,4,2,2,0x73ad3c);
                box(5,8,5,6,4,6,t==POPPY?0xec3524:0xffbd33);
            }
            case WHEAT -> {
                for (int x:new int[]{3,10}) for (int z:new int[]{3,10}) {
                    int h=3+Math.floorMod(x+z+index,4);
                    box(x,0,z,3,h,3,0x7fa448,GREEN);
                    box(x,h,z,3,4,3,0xedbe3d,LOG);
                }
            }
            case BOOKS -> {
                cube(0xa76437,WOOD);
                int[] spines={0xb84137,0x205b54,0xd9a943,0x405775,0x527647};
                for (int i=0;i<4;i++) {
                    facing=i;
                    for (int k=0;k<5;k++) for (int y:new int[]{2,9})
                        box(1+k*3,y,15,2,5,1,spines[(k+index+y)%5]);
                }
            }
            case MAGIC -> {
                box(0,0,0,16,10,16,0x271e38);
                box(0,10,0,16,2,16,0xb22731);
                box(2,12,4,12,3,8,0xffcd76);
            }
            case ANVIL, GRINDSTONE -> {
                box(2,0,2,12,3,12,0x43454b);
                box(5,3,5,6,7,6,0x685245);
                box(2,10,0,12,6,16,t==ANVIL?0x454753:0xc3bdae);
            }
            case BED, HEAD -> {
                box(0,0,0,16,4,16,0x8b5735);
                box(0,4,0,16,5,16,0xc82c22);
                if (t==HEAD) box(0,9,9,16,1,7,0xffead3);
            }
            case CHEST -> {
                box(1,0,1,14,14,14,0xba6824,WOOD);
                box(1,8,1,14,2,14,0x4b3328);
                box(7,7,14,2,5,2,0xffd367);
            }
            case BARREL -> {
                cube(0xb47e4c,LOG);
                for (int y:new int[]{3,12}) box(0,y,0,16,2,16,0x594537);
            }
            case FURNACE, SMOKER -> {
                cube(t==FURNACE?0x949089:0x73675a,ROCK);
                box(2,3,15,12,7,1,0x312724);
            }
            case COMPOSTER -> {
                cube(0xa97442,WOOD);
                box(2,15,2,12,1,12,0x492c1d);
            }
            case TABLE, SMITHING, STONECUTTER -> {
                cube(t==SMITHING?0x513637:0xad6836,WOOD);
                box(0,13,0,16,3,16,t==TABLE?0xe78e43:0x696166,ROCK);
            }
            default -> throw new IllegalArgumentException("No diagram for " + t);
        }
    }
}
