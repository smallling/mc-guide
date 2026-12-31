package io.github.smallling.mcguide.projects;

import org.junit.jupiter.api.Test;
import static io.github.smallling.mcguide.projects.Lessons.*;
import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static org.junit.jupiter.api.Assertions.*;

final class DemoFrameTest {
    private static DemoFrame manual(Lessons l,boolean a,boolean b,double now) {
        return new DemoFrame(l,a,b,false,false,false,false,now);
    }

    @Test void onlyChangesProduceAnObserverPulse() {
        assertFalse(manual(OBSERVE,false,false,2).pulse());
        assertTrue(manual(OBSERVE,true,false,2).pulse());
        assertFalse(manual(OBSERVE,true,false,42).pulse());
        var off=new DemoFrame(OBSERVE,false,false,true,false,false,false,6);
        assertTrue(off.pulse());
        assertTrue(off.lamp(new Pos(2,1,0)));
        assertTrue(off.result().contains("脉冲"));
    }

    @Test void ordinaryPistonLeavesItsLoadWhileTheStickyRowRetracts() {
        var ordinary=new Pos(2,1,0);
        var sticky=new Pos(2,1,2);
        assertEquals(0,manual(PUSH,false,false,35).slide(ordinary,false));
        assertEquals(1,manual(PUSH,true,false,35).slide(ordinary,false));
        var released=new DemoFrame(PUSH,false,false,true,false,false,true,17);
        assertEquals(0,released.slide(ordinary,true));
        assertEquals(1,released.slide(ordinary,false));
        assertEquals(0,released.slide(sticky,false));
        assertEquals(0.5,new DemoFrame(PUSH,false,false,true,false,false,true,4).slide(sticky,false));
    }

    @Test void stopAtTheBarrierAndStayThereUntilManuallyReset() {
        assertEquals(240,manual(FLY,true,false,265).flight());
        assertTrue(manual(FLY,true,false,800).result().contains("停车"));
        assertEquals(0,manual(FLY,false,false,800).flight());
    }

    @Test void filterAndCrafterRoutesAreGatedByTheChosenInputs() {
        Pos feed=new Pos(0,3,0),filter=new Pos(0,2,0),overflow=new Pos(0,3,1);
        Pos craft=new Pos(1,1,0),chest=new Pos(2,1,0);
        for(boolean a:new boolean[]{false,true}) for(boolean b:new boolean[]{false,true}) {
            var sorter=manual(SORT,a,b,0);
            assertEquals(a && !b,sorter.cargo(feed,filter));
            assertEquals(a && b,sorter.cargo(feed,overflow));
            assertEquals(a && !b?3:2,sorter.dust(new Pos(2,2,0)));
            assertEquals(a && b,manual(CRAFT,a,b,0).cargo(craft,chest));
            assertEquals(a && b?1:0,manual(CRAFT,a,b,0).dust(new Pos(1,1,10)));
            var adder=manual(ADD,a,b,0);
            assertEquals(a && b,adder.lamp(new Pos(0,1,-6)));
            assertEquals(a!=b,adder.lamp(new Pos(0,1,3)));
            assertEquals(a && b?15:0,adder.dust(new Pos(7,1,0)));
        }
    }
}
