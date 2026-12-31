package io.github.smallling.mcguide.projects;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.WorkshopBook.*;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;
import static org.junit.jupiter.api.Assertions.*;

final class WorkshopStateTest {
    private static void sample(RateMeter clock,long at,int n) {
        clock.advance(at,true);
        clock.record(n);
    }

    @Test void pausesAndUnobservedTailsStayOutOfTheDenominator() {
        var meter=new RateMeter();
        sample(meter,0,13);
        assertEquals(0,meter.net());
        assertFalse(meter.ready());
        sample(meter,5_000,16);
        meter.freeze(400_000);
        for(int i=1;i<=5;i++) sample(meter,400_000+5_000L*i,19);
        assertEquals(0,meter.gaps());
        assertEquals(30_000,meter.sampled());
        assertEquals(720.0,meter.rate());
        assertEquals(120,meter.percent(600));
        assertEquals(-1,meter.percent(0));
        for(long t=430_000;t<=490_000;t+=5_000) meter.advance(t,true);
        assertEquals(720.0,meter.rate()); // still measured over the first 30 seconds
        assertEquals(95_000,meter.elapsed());
        assertEquals("1分35秒",RateMeter.duration(meter.elapsed()));
        meter.advance(495_000,false);
        meter.advance(500_000,false);
        assertTrue(meter.interrupted());
        sample(meter,501_000,300);
        assertEquals(1,meter.gaps());
        assertEquals(0,meter.removed());
        assertEquals(6,meter.added());
        assertEquals(30_000,meter.elapsed());
        sample(meter,506_000,291);
        assertEquals(-3,meter.net());
        assertEquals(9,meter.removed());
    }

    @Test void staleFramesAndClockReversalStartNewSegments() {
        var meter=new RateMeter();
        meter.advance(0,false);
        sample(meter,50,0);
        sample(meter,5_051,87);
        sample(meter,1_000,21);
        assertEquals(2,meter.gaps());
        assertEquals(0,meter.added());
        assertEquals(0,meter.sampled());
        assertFalse(meter.ready());
        for(int i=1;i<=6;i++) sample(meter,1_000+5_000L*i,21);
        assertTrue(meter.ready());
        assertEquals(0,meter.rate());
        assertThrows(IllegalArgumentException.class,()->meter.record(-1));
        assertThrows(IllegalArgumentException.class,()->meter.record(10_000));
    }

    @Test void transformsAreInvertibleForAllPosesAndSpacings() {
        var box=new Bounds(new Pos(-3,-1,-3),new Pos(2,5,4));
        for(Repeat axis:Repeat.values()) for(int i=0;i<4;i++) for(boolean reflect:new boolean[]{false,true}) {
            Style style=new Style(i,reflect,WorkshopBlocks.Palette.SPRING,axis,axis==Repeat.NONE?1:8,true);
            assertTrue(style.valid());
            Set<Pos> unique=new HashSet<>();
            for(int copy=0;copy<style.count();copy++) for(int x=-3;x<=2;x++) for(int z=-3;z<=4;z++) {
                var p=new Pos(x,1,z).plus(style.delta(box,copy));
                var q=style.transform(p);
                assertEquals(p,style.inverse(q));
                assertTrue(unique.add(q));
            }
        }
    }

    private Bookmark mark(int x,int index) {
        return new Bookmark(Config.of("art:inn"),new Pos(x,76,1),index,32,99L,"图纸",
                List.of(new Pos(x+1,76,1)),List.of(new PlanFiles.Note(new Pos(0,1,0),"上层灯笼")),index==31);
    }

    @Test void bookmarksAreBoundedSeparateAndSurviveReload(@TempDir Path dir) throws Exception {
        var file=dir.resolve("sites.json");
        var book=new WorkshopBook(file);
        book.repaired.add("ADD");
        book.practiced.add("WIRE");
        for(int i=0;i<20;i++) book.mark(mark(i,1));
        book.mark(mark(17,15));
        book.mark(mark(0,32)); // out-of-range
        var saved=new WorkshopBook(file);
        assertEquals(16,saved.recent.size());
        assertEquals(mark(17,15),saved.recent.getFirst());
        assertEquals(16,saved.recent.stream().map(Bookmark::origin).distinct().count());
        assertEquals(Set.of("ADD"),saved.repaired);
        assertEquals(Set.of("WIRE"),saved.practiced);
        assertFalse(Files.exists(file));
        assertTrue(new WorkshopBook(null).recent.isEmpty());
        var path=dir.resolve("workshop/sites.json");
        assertFalse(Files.readString(path).contains("Inventory"));
        Files.writeString(path,"{broken");
        var fallback=new WorkshopBook(file);
        assertTrue(fallback.recent.isEmpty());
        fallback.mark(mark(2,5));
        assertEquals("{broken",Files.readString(path));
        assertTrue(fallback.status().contains("临时"));
    }
}
