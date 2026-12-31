package io.github.smallling.mcguide.projects;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.github.smallling.mcguide.projects.Blueprint.*;
import static io.github.smallling.mcguide.projects.Tile.*;
import static org.junit.jupiter.api.Assertions.*;

final class HomePlanTest {
    private static final List<BuildPlan> HOMES = Project.load().stream().filter(Project::home)
            .map(p -> BuildPlan.create(p, false)).toList();

    private static BuildPlan home(String id) {
        return HOMES.stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
    }

    private static Map<Pos,Tile> finish(BuildPlan plan, int rotation) {
        var blocks=new HashMap<Pos,Tile>();
        for(var c:plan.steps()) {
            if(c.tile()==CHECK) continue;
            var at=c.at().turn(rotation);
            if(c.tile()==AIR) {
                assertFalse(blocks.containsKey(at), "Occupied clearance "+at);
                continue;
            }
            var before=blocks.put(at,c.tile());
            if(c.tile()==FARMLAND) assertSame(DIRT,before);
            else assertNull(before,"Overwritten at "+at);
        }
        return blocks;
    }

    @Test void oneBillForEachBuildAndNoUnintendedReplacements() {
        assertEquals(6,HOMES.size());
        assertEquals(2807,HOMES.stream().mapToInt(BuildPlan::length).sum());
        assertEquals(6,HomePlans.EXTRAS.size());
        for(var p:HOMES) {
            assertFalse(HomePlans.EXTRAS.get(p.id()).isBlank());
            var bill=p.materials(0);
            int doors = p.id().equals("boathouse") ? 0 : 1;
            assertEquals(doors,bill.getOrDefault(WOOD_DOOR.material,0));
            assertEquals(p.id().equals("cottage")?1:0,bill.getOrDefault(BED.material,0));
            assertFalse(bill.containsKey(""));
            for(int r=0;r<4;r++) {
                var blocks=finish(p,r);
                for (var c:p.steps()) {
                    assertFalse((c.title(r)+c.how(r)+c.placement(r)).contains("@"),p.id());
                    var at=c.at().turn(r);
                    if(c.tile()==WOOD_DOOR) assertEquals(WOOD_TOP,blocks.get(at.plus(new Pos(0,1,0))));
                    if(c.tile()==BED) assertEquals(HEAD,blocks.get(at.plus(c.direction(r).offset)));
                    if(c.tile()==PENDANT) assertNotNull(blocks.get(at.plus(new Pos(0,1,0))));
                    if(c.tile()==LADDER) assertNotNull(blocks.get(at.plus(c.direction(r).turn(2).offset)));
                    if(c.tile().stairs()) assertTrue(c.placement(r).contains(c.direction(r).text));
                }
            }
        }
    }

    private static final Set<Tile> PASSABLE = EnumSet.of(AIR,WOOD_DOOR,WOOD_TOP,LADDER);

    // Horizontal, two blocks of headroom, no jumping over workstations or walking on crops.
    private static Set<Pos> walk(Map<Pos,Tile> blocks, Pos from) {
        var queue=new ArrayDeque<Pos>();
        var reached=new HashSet<Pos>();
        queue.add(from);
        while(!queue.isEmpty()) {
            var p=queue.remove();
            if(reached.contains(p)) continue;
            var floor=blocks.get(p.plus(Face.DOWN.offset));
            if (floor==null || floor==WATER || floor==FARMLAND
                    || !PASSABLE.contains(blocks.getOrDefault(p,AIR))
                    || !PASSABLE.contains(blocks.getOrDefault(p.plus(new Pos(0,1,0)),AIR))) continue;
            reached.add(p);
            for(var f:Face.values()) if(f!=Face.DOWN) queue.add(p.plus(f.offset));
        }
        return reached;
    }

    @Test void bothSidesOfEveryAisleAreAccessibleFromTheDoor() {
        for(int r=0;r<4;r++) {
            for (var p:HOMES) {
                var blocks=finish(p,r);
                var path=walk(blocks,new Pos(0,1,0));
                assertFalse(path.isEmpty(),p.id());
                switch (p.id()) {
                    case "cottage" -> {
                        for (int x:new int[]{-1,1}) for(int z=-1;z>=-3;z--) assertTrue(path.contains(new Pos(x,1,z).turn(r)));
                        assertNull(blocks.get(new Pos(-2,2,-4).turn(r)));
                    }
                    case "glasshouse" -> {
                        for (int x:new int[]{-1,1}) for(int z=-1;z>=-7;z--) assertTrue(path.contains(new Pos(x,1,z).turn(r)));
                    }
                    case "windmill" -> {
                        for (int x:new int[]{-2,2}) for(int z=-1;z>=-6;z--) assertTrue(path.contains(new Pos(x,1,z).turn(r)));
                    }
                    case "boathouse" -> {
                        for(int x:new int[]{-3,3}) for(int z=2;z<=10;z++) assertTrue(path.contains(new Pos(x,1,z).turn(r)));
                    }
                    case "library" -> {
                        for(int x=-3;x<=3;x++) for(int z=-3;z<=3;z++) {
                            var at=new Pos(x,1,z-4).turn(r);
                            if(Math.max(Math.abs(x),Math.abs(z))==3) assertTrue(path.contains(at),"Outer aisle "+at);
                        }
                        assertTrue(path.contains(new Pos(0,1,-3).turn(r)));
                    }
                    case "lighthouse" -> {
                        for(int z=0;z>=-6;z--) assertTrue(path.contains(new Pos(0,1,z).turn(r)));
                        var deck=walk(blocks,new Pos(1,15,-6).turn(r));
                        for(var pt:List.of(new Pos(-1,15,-6),new Pos(0,15,0),new Pos(3,15,-4),
                                new Pos(-3,15,-4),new Pos(0,15,-8)))
                            assertTrue(deck.contains(pt.turn(r)),"Deck "+pt);
                    }
                    default -> fail(p.id());
                }
            }
        }
    }

    @Test void lightRoomDeckHasNoUnprotectedOutsideDrop() {
        var b=finish(home("lighthouse"),0);
        var fence=new HashSet<Pos>();
        b.forEach((at,t)->{ if(t==FENCE && at.y()==15) fence.add(at); });
        for (var p:fence) {
            int adjacent=0;
            for (var f:Face.values()) if (f!=Face.DOWN && fence.contains(p.plus(f.offset))) adjacent++;
            assertEquals(2,adjacent,"Disconnected guard rail "+p);
        }
        for (var p:b.keySet()) {
            if(p.y()!=14 || b.get(p)==LADDER) continue;
            for(var f:Face.values()) if(f!=Face.DOWN && !b.containsKey(p.plus(f.offset)))
                assertTrue(fence.contains(p.plus(new Pos(0,1,0))),"Edge "+p);
        }
    }

    @Test void waterAndPowerAreKeptClear() {
        var b=finish(home("boathouse"),0);
        for(int x=-2;x<=2;x++) for(int z=3;z<=10;z++) for(int y=0;y<=2;y++)
            assertNull(b.get(new Pos(x,y,z)));
        var library=finish(home("library"),0);
        int shelves=0;
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
            var t=library.get(new Pos(x,1,z-4));
            if(x==0 && z==0) assertSame(MAGIC,t);
            else if(Math.max(Math.abs(x),Math.abs(z))==2 && !(x==0 && z==2)) {
                assertSame(BOOKS,t); shelves++;
            } else assertNull(t);
        }
        assertEquals(15,shelves);
        var garden=finish(home("glasshouse"),0);
        assertSame(WATER,garden.get(new Pos(0,0,-4)));
        int crops=0;
        for (var pos:garden.keySet()) if (garden.get(pos)==WHEAT) {
            assertTrue(Math.max(Math.abs(pos.x()),Math.abs(pos.z()+4))<=4);
            assertSame(FARMLAND,garden.get(pos.plus(Face.DOWN.offset)));
            crops++;
        }
        assertEquals(24,crops);
    }

    @Test void previewContainsOnlyFinalStepsAndPicksWhicheverCellsAreVisible() {
        for (var p:HOMES) {
            var blocks=finish(p,0);
            var model=HomeModel.build(p);
            var shown=new HashSet<Pos>();
            for(var box:model) {
                var c=p.at(box[0]);
                assertEquals(blocks.get(c.at()),c.tile());
                shown.add(c.at());
                int[] pos={c.at().x(),c.at().y(),c.at().z()};
                for(int j=0;j<3;j++) {
                    assertTrue(box[4+j]>0);
                    assertTrue(box[1+j]>=16*pos[j] && box[1+j]+box[4+j]<=16*(pos[j]+1),
                            "Out of block "+c);
                }
            }
            assertEquals(blocks.keySet(),shown);
            for(int angle=0;angle<4;angle++) for(int limit:new int[]{0,2,p.max().y()}) {
                var frame=new HomeDrawing(model,280,122,angle,limit,limit==2);
                assertEquals(-1,frame.step(-1,12));
                assertEquals(-1,frame.step(280,12));
                var picked=new HashSet<Integer>();
                for(int x=0;x<frame.w;x++) for(int y=0;y<frame.h;y++) {
                    int i=frame.step(x,y);
                    if(i<0) continue;
                    assertTrue(p.at(i).at().y()<=limit);
                    assertTrue((frame.pixels[y*frame.w+x]>>>24)>0);
                    picked.add(i);
                }
                assertTrue(picked.size()>15,"Blank drawing "+p.id());
            }
        }
    }
}
