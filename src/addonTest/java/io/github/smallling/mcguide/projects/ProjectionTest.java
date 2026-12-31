package io.github.smallling.mcguide.projects;

import net.minecraft.util.math.Vec3d;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static io.github.smallling.mcguide.projects.Blueprint.*;
import static io.github.smallling.mcguide.projects.Projection.*;
import static io.github.smallling.mcguide.projects.ProjectionView.*;
import static io.github.smallling.mcguide.projects.Tile.*;
import static org.junit.jupiter.api.Assertions.*;

final class ProjectionTest {
    private final List<Project> catalog=Project.load();
    private static final Pos BASE=new Pos(-25,70,101);
    private static final ProjectionView ALL=ProjectionView.DEFAULT.enabled(true);
    private static final BuildProbe.Reading GAP=new BuildProbe.Reading(BuildProbe.State.EMPTY,"");
    private static final BuildProbe.Reading BAD=new BuildProbe.Reading(BuildProbe.State.ADJUST,"");

    private Project project(String id) { return catalog.stream().filter(p->p.id().equals(id)).findFirst().orElseThrow(); }
    private BuildPlan plan(String id) { return BuildPlan.create(project(id),false); }
    private static Projection model(BuildPlan plan) {
        var m=new Projection(plan,BuildMark.at(BASE,0,0,false));
        m.select(ALL,0);
        return m;
    }

    // Undo the turn on the two opposite corners. Coordinates are exact sixteenths.
    // Checking the neighbors too catches an internal face hidden on the wrong side.
    private static void compareRotation(Cell original, Cell turned, int turns) {
        assertEquals(original.step,turned.step);
        assertEquals(original.parts.size(),turned.parts.size());
        for (int i=0;i<turned.parts.size();i++) {
            var part=turned.parts.get(i);
            for (int n=0;n<turns;n++)
                part=new Part(part.z(),part.y(),1-part.x1(),part.z1(),part.y1(),1-part.x(),part.color(),part.surface());
            assertEquals(original.parts.get(i),part);
        }
        int[] back={5,4,2,3,0,1};
        for (int side=0;side<turned.next.length;side++) {
            int index=side;
            for (int n=0;n<turns;n++) index=back[index];
            Cell a=original.next[index], b=turned.next[side];
            assertEquals(a==null?-1:a.step,b==null?-1:b.step);
        }
    }

    @Test void everyPlanRotatesAboutTheCenterOfItsOriginalCell() {
        int plans=0;
        for (Project project:catalog) for(int xp=0;xp<=(project.id().equals("natural")?1:0);xp++) {
            var plan=BuildPlan.create(project,xp>0);
            var origin=new Pos(29_999_900,82,-29_999_900);
            var original=new Projection(plan,BuildMark.at(origin,0,0,xp>0));
            for (int turn=0;turn<4;turn++) {
                plans++;
                var diagram=turn==0?original:new Projection(plan,BuildMark.at(origin,turn,0,xp>0));
                var expected=new HashMap<Pos,Integer>();
                for (int i=0;i<plan.length();i++) if (plan.at(i).tile()!=CHECK)
                    expected.put(plan.at(i).position(origin,turn),i);
                for (var c:diagram.cells) {
                    var step=plan.at(c.step);
                    assertEquals(expected.remove(c.pos),c.step);
                    if (turn!=0) compareRotation(original.at(origin.plus(step.at())),c,turn);
                    assertEquals(step.tile()==AIR,c.parts.isEmpty(),step.tile().name());
                    var pos=c.offset;
                    for (var part:c.parts) {
                        assertTrue(pos.x()<=part.x() && pos.y()<=part.y() && pos.z()<=part.z());
                        assertTrue(pos.x()+1>=part.x1() && pos.y()+1>=part.y1() && pos.z()+1>=part.z1(),step.tile().name());
                        assertTrue(part.x()<part.x1() && part.y()<part.y1() && part.z()<part.z1());
                    }
                    if (step.tile().stairs()) {
                        var high=c.parts.get(1);
                        assertEquals(step.direction(turn).offset.x(),Math.round((high.x()+high.x1()-2*pos.x()-1)*2));
                        assertEquals(step.direction(turn).offset.z(),Math.round((high.z()+high.z1()-2*pos.z()-1)*2));
                    }
                }
                assertTrue(expected.isEmpty());
            }
        }
        assertEquals(144,plans);
    }

    @Test void layerSwitchesDoNotAlterTheBookmarkAndSupportNegativeFloors() {
        var p=plan("natural");
        var m=model(p);
        int high=0,low=0;
        for (int i=0;i<p.length();i++) {
            if(p.at(i).at().y()>p.at(high).at().y()) high=i;
            if(p.at(i).at().y()<p.at(low).at().y()) low=i;
        }
        assertTrue(p.max().y()>p.min().y());
        assertEquals(p.min().y(),ALL.shift(p,low,-1).layer());
        assertEquals(p.max().y(),ALL.shift(p,high,1).layer());
        var follow=ALL.mode(Mode.FOLLOW,-3);
        m.select(follow,low);
        assertFalse(m.includes(p.max().y()));
        m.select(follow,high);
        assertFalse(m.includes(p.min().y()));
        assertTrue(m.includes(p.max().y()));
        var below=ALL.mode(Mode.BELOW,p.max().y()).shift(p,0,-1);
        m.select(below,low);
        assertTrue(m.includes(p.min().y()));
        assertFalse(m.includes(p.max().y()));
        var basement=plan("spawner");
        assertTrue(basement.min().y()<0);
        assertTrue(ALL.mode(Mode.SINGLE,-1).includes(-1,-1));
    }

    @Test void deduplicateRemovedScaffoldsAndDoNotRejectIntermediates() {
        var b=new BuildPlan.Builder("sample");
        b.begin("占位","拆完才检查");
        b.put(0,0,0,STONE);
        b.put(1,0,0,DIRT);
        b.put(0,0,0,AIR);
        b.put(1,0,0,FARMLAND);
        b.check(0,0,0,"检查","留空");
        var m=model(b.finish());
        assertEquals(2,m.cells.length);
        assertTrue(m.cells[0].parts.isEmpty());
        m.sample(-25,70,101,0,(i,pos)->BAD);
        assertEquals(Ink.HIDE,m.ink(m.cells[0]));
        assertEquals(Ink.PLAN,m.ink(m.cells[1]));
        m.invalidate();
        m.sample(-25,70,101,4,(i,pos)->BAD);
        assertEquals(Ink.ERROR,m.ink(m.cells[0]));
        assertEquals(Ink.ERROR,m.ink(m.cells[1]));
        m.invalidate();
        m.sample(-25,70,101,4,(i,pos)->BuildProbe.MATCH);
        assertEquals(Ink.HIDE,m.ink(m.cells[1]));
    }

    @Test void onlyVisibleRecognizedStatesCanEnterTheDifferenceFilters() {
        var p=plan("cottage");
        var m=model(p);
        var readings=List.of(GAP,BAD,BuildProbe.PENDING,BuildProbe.MATCH,BuildProbe.UNKNOWN);
        m.sample(-25,70,101,0,(i,pos)->readings.get(i%5));
        for (Filter filter:Filter.values()) {
            m.select(ALL.filter(filter),0);
            assertEquals(filter==Filter.ERRORS?Ink.HIDE:Ink.MISSING,m.ink(m.cells[0]));
            assertEquals(Ink.ERROR,m.ink(m.cells[1]));
            for(int j:new int[]{2,4})
                assertEquals(filter==Filter.PLAN?Ink.PLAN:Ink.HIDE,m.ink(m.cells[j]));
            assertEquals(Ink.HIDE,m.ink(m.cells[3]));
        }
        assertTrue(m.matched(3));
        assertEquals(1,m.counts(ALL,0).firstError());
        m.sample(35,70,101,0,(i,pos)->fail("out of range"));
        assertFalse(m.matched(3));
        assertEquals(0,m.counts(ALL,0).wrong());
        assertEquals(Ink.HIDE,m.ink(m.cells[1]));
    }

    @Test void samplingIsBoundedAndCoversNearbyTargetsEvenForLargePlans() {
        for(var project:catalog) {
            var plan=BuildPlan.create(project,false);
            var m=model(plan);
            for(int level:List.of(plan.min().y(), (plan.max().y()+plan.min().y())/2, plan.max().y())) {
                var expected = new HashSet<Integer>();
                double y=BASE.y()+level+.5;
                for(var c:m.cells) if(c.distanceSquared(-25,y,101)<=100) expected.add(c.step);
                m.invalidate();
                for(int t=0;t<40;t++) {
                    int checked=m.sample(-25,y,101,0,(i,pos)->{
                        assertTrue(pos.distance(-25,y,101,.5)<=10);
                        expected.remove(i);
                        return GAP;
                    });
                    assertTrue(checked<=PROBES);
                }
                assertEquals(0,expected.size(),"unvisited "+plan.id());
            }
        }
    }

    @Test void livePortalAndSpillwayOnlyRelaxTheirOwnEndStateClearances() {
        var flow=new BuildProbe.Reading(BuildProbe.State.ADJUST,"排水",BuildProbe.Detail.FLOW);
        var lit=new BuildProbe.Reading(BuildProbe.State.BLOCKED,"门洞",BuildProbe.Detail.PORTAL);
        assertTrue(flow.problem());
        assertTrue(lit.problem());
        for (String id:List.of("spawner","portal_hub")) {
            var p=plan(id);
            boolean water=id.equals("spawner");
            for (int turn=0;turn<4;turn++) {
                var m=new Projection(p,BuildMark.at(BASE,turn,0,false));
                m.select(ALL,0);
                int last=p.length()-1;
                var accepted=water?flow:lit;
                long relaxed=Arrays.stream(m.cells).filter(c->c.allowed==accepted.detail()).count();
                assertEquals(water?63:6,relaxed);
                for (var result:List.of(accepted,water?lit:flow,BAD)) {
                    m.invalidate();
                    for (int t=0;t<40;t++) m.sample(-24.5,70.5,101.5,last,(i,pos)->result);
                    for(var cell:m.cells) if (cell.air && cell.distanceSquared(-24.5,70.5,101.5)<=100) {
                        boolean valid=cell.allowed==accepted.detail() && result==accepted;
                        assertEquals(valid?Ink.HIDE:Ink.ERROR,m.ink(cell),id+" "+cell.offset);
                        assertEquals(valid,m.matched(cell.step));
                    }
                }
            }
        }
    }

    @Test void visibleSoilCreditsOneDirtBeforeAndAfterHoeingUntilOutsideSurveyRange() {
        var b=new BuildPlan.Builder("plot");
        b.begin("种植","耕地");
        b.put(0,0,0,DIRT);
        b.put(0,0,0,FARMLAND);
        b.check(0,1,0,"播种","检查耕地");
        var p=b.finish();
        var m=model(p);
        var soil=new BuildProbe.Reading(BuildProbe.State.ADJUST,"耕地",BuildProbe.Detail.TILL);
        for(var result:List.of(soil,BuildProbe.MATCH)) {
            m.invalidate();
            m.sample(-15,70.5,101.5,0,(i,pos)->result);
            assertTrue(m.matched(0));
            assertEquals(result==BuildProbe.MATCH,m.matched(1));
            assertEquals(0,PackList.calculate(p,0,null,m,Map.of()).getFirst().shortfall());
            m.sample(-14,70.5,101.5,0,(i,pos)->fail("no probe beyond ten blocks"));
            assertFalse(m.matched(0));
            assertFalse(m.matched(1));
            assertEquals(1,PackList.calculate(p,0,null,m,Map.of()).getFirst().shortfall());
        }
    }

    @Test void aTemporaryMoveNeverCommitsOrAdvancesAMarkedSite(@TempDir Path dir) throws Exception {
        var book=new SiteBook(dir.resolve("sites.json"),catalog);
        var state=book.get(project("cottage"),0);
        var p=plan("cottage");
        var original=BuildMark.at(BASE,0,3,false);
        state.construction=original;
        book.save();
        String before=Files.readString(dir.resolve("sites.json"));
        var run=BuildRun.trial(p,original,ALL.filter(Filter.ERRORS));
        run.moveTrial(BASE.plus(new Pos(-1,1,0)),1);
        assertEquals(Filter.PLAN,run.view().filter());
        assertEquals(1,run.mark().turns());
        assertEquals(3,run.mark().index());
        assertEquals(run.mark().origin(),run.projection.origin);
        run.inspect(i->fail("no auto-advance in preview"),true);
        run.save();
        assertEquals(original,run.trialStart);
        assertEquals(original,state.construction);
        assertEquals(before,Files.readString(dir.resolve("sites.json")));
        assertThrows(IllegalStateException.class,()->new BuildRun(p,state,book).moveTrial(BASE,0));
    }

    @Test void inventoryUsesItemsAndReservesSpecificStacksBeforeFlexibleOnes() {
        var b=new BuildPlan.Builder("stock");
        b.begin("备料","检查");
        for(var tile:List.of(WALL,STONE,MASONRY,COBBLE,ROOF,JOB,BARREL,BED,HEAD,WOOD_DOOR,WOOD_TOP,
                WIRE,WATER,LAVA,SIGN,FIRE,WHEAT,TOP_SLAB,TRAPDOOR,CARPET,GLASS,DIRT)) {
            b.put(0,0,0,tile,tile.directional()?Face.NORTH:null);
        }
        b.check(0,0,0,"试验","结束");
        var plan=b.finish();
        var bag=new LinkedHashMap<String,Integer>();
        for(String item:"stone_bricks cobblestone spruce_stairs barrel redstone water_bucket lava_bucket black_bed spruce_door birch_sign redstone_torch wheat_seeds brick_slab cherry_trapdoor cyan_carpet blue_stained_glass grass_block".split(" "))
            bag.put(item,1);
        var list=PackList.calculate(plan,0,null,null,bag);
        assertEquals(plan.materials(0).size(),list.size());
        for(var row:list) {
            assertEquals(plan.materials(0).get(row.tile().material),row.placements());
            if (row.tile()==JOB || row.tile()==STONE || row.tile()==WALL)
                assertEquals(row.need(),row.shortfall());
            else assertEquals(0,row.shortfall(),row.toString());
        }
        assertFalse(PackList.accepts(TRAPDOOR,"iron_trapdoor"));
        assertFalse(PackList.accepts(SLAB,"oak_slab"));
        assertFalse(PackList.accepts(WALL,"sand"));
        assertFalse(PackList.accepts(SIGN,"acacia_hanging_sign"));
        assertFalse(PackList.accepts(GLASS,"tinted_glass"));
        assertFalse(PackList.accepts(POST,"spruce_wood"));
        assertEquals(1,bag.get("barrel"));
    }

    @Test void billSubtractsConfirmedCellsOnceAndOnlyInsideTheChosenStepRange() {
        var plan=plan("cottage");
        var m=model(plan);
        m.sample(-25,70,101,0,(i,pos)->i==0?BuildProbe.MATCH:BuildProbe.PENDING);
        var bag=Map.of("cobblestone",19);
        var all=PackList.calculate(plan,0,null,m,bag);
        assertTrue(all.contains(new PackList.Row(COBBLE,25,1,19)));
        assertTrue(PackList.calculate(plan,1,null,m,bag).contains(new PackList.Row(COBBLE,24,0,19)));
        var floor=PackList.calculate(plan,0,0,m,bag);
        assertEquals(1,floor.stream().mapToInt(PackList.Row::matched).sum());
        assertFalse(floor.stream().anyMatch(r->r.tile()==ROOF));
        assertTrue(PackList.calculate(plan,plan.length()-1,null,m,bag).isEmpty());
        assertEquals(68,all.stream().filter(r->r.tile()==ROOF).findFirst().orElseThrow().shortfall());
    }

    @Test void crosshairPassesThroughTheEmptyUpperHalfOfAStairButStopsAtRealObstructions() {
        var b=new BuildPlan.Builder("pick");
        b.begin("屋檐","检查");
        b.put(0,0,0,ROOF,Face.SOUTH);
        b.put(1,0,0,POST);
        b.check(0,1,0,"手动","检查");
        var m=model(b.finish());
        var eye=new Vec3d(-27,70.75,101.25);
        var stop=eye.add(5,0,0);
        assertSame(m.cells[1],ProjectionAim.first(m,eye,stop,null));
        assertSame(m.cells[0],ProjectionAim.first(m,eye.add(0,-.5,0),stop.add(0,-.5,0),null));
        assertSame(m.cells[0],ProjectionAim.first(m,eye.add(0,0,.5),stop.add(0,0,.5),null));
        assertNull(ProjectionAim.first(m,eye,eye.add(2.8,0,0),null));
        m.select(ALL.mode(Mode.SINGLE,1),0);
        assertNull(ProjectionAim.first(m,eye,stop,null));
    }

    @Test void previewOpacityIsSelectableAndIndependentOfCuts() {
        for (boolean trial : new boolean[]{false,true}) {
            int last=0;
            for(int i=0;i<3;i++) {
                var view=ALL.intensity(i);
                int opacity=view.opacity(trial);
                assertTrue(opacity>last && opacity<255);
                assertEquals(opacity,view.mode(Mode.SINGLE,-1).filter(Filter.DIFFERENCES).opacity(trial));
                last=opacity;
            }
        }
        assertTrue(ALL.opacity(true)>ALL.opacity(false));
        var simple=ALL.simple(true).enabled(false).intensity(2).labels(false)
                .filter(Filter.ERRORS).shift(plan("cottage"),0,1);
        assertTrue(simple.simple());
        assertFalse(simple.simple(false).simple());
        assertEquals(1,simple.layer());
    }

    @Test void betaEightSitesUpgradeToTexturesAndKeepTheirBookmark(@TempDir Path dir) throws Exception {
        var file=dir.resolve("beta8.json");
        var book=new SiteBook(file,catalog);
        var project=project("cottage");
        var chosen=ALL.mode(Mode.BELOW,3).intensity(0).labels(false);
        var bookmark=BuildMark.at(BASE,3,51,false);
        book.get(project,1).construction=bookmark;
        book.get(project,1).view(chosen);
        book.save();
        String json=Files.readString(file);
        assertTrue(json.contains(",\"simple\":false"));
        Files.writeString(file,json.replace(",\"simple\":false",""));
        var updated=new SiteBook(file,catalog);
        assertEquals(chosen,updated.get(project,1).view());
        assertEquals(bookmark,updated.get(project,1).construction);
        updated.get(project,1).view(chosen.simple(true));
        updated.save();
        assertEquals(chosen.simple(true),new SiteBook(file,catalog).get(project,1).view());
        assertFalse(updated.get(project,0).view().simple());
    }

    @Test void oldAndNewSiteFilesStayIsolatedAndOnlyStoreSettings(@TempDir Path dir) throws Exception {
        var file=dir.resolve("sites.json");
        var before=new SiteBook(file,catalog);
        var p=project("cottage");
        before.get(p,1).construction=BuildMark.at(BASE,1,12,false);
        before.save();
        assertFalse(Files.readString(file).contains("view"));
        var current=new SiteBook(file,catalog);
        var state=current.get(p,1);
        assertEquals(ProjectionView.DEFAULT,state.view());
        var run=new BuildRun(plan("cottage"),state,current);
        assertNull(run.projection);
        var chosen=ALL.mode(Mode.SINGLE,4).filter(Filter.DIFFERENCES).intensity(2);
        run.view(chosen);
        run.projection.sample(-25,70,101,12,(i,pos)->BAD);
        current.save();
        assertFalse(Files.readString(file).contains("sampled"));
        var restored=new SiteBook(file,catalog);
        assertEquals(chosen,restored.get(p,1).view());
        assertEquals(12,restored.get(p,1).construction.index());
        assertEquals(ProjectionView.DEFAULT,restored.get(p,0).view());
        assertEquals(ProjectionView.DEFAULT,restored.get(project("library"),1).view());
        assertFalse(chosen.intensity(3).valid());
        assertFalse(chosen.mode(null,0).valid());
        assertFalse(chosen.mode(Mode.SINGLE,99999).valid());
    }

    @Test void theRoofShadesTheRoomAndLampsLightNearbyFaces() {
        var light = new ProjectionLight(new Pos(6,13,-9),new Pos(2,11,-13),true);
        for (int x=2; x<=6; x++) for (int z=-13; z<=-9; z++)
            light.source(x,13,z,0,15,0);
        light.source(3,11,-11,15,0,0);
        light.source(4,11,-11,0,15,0);
        light.calculate();
        assertEquals(15,light.level(true,4,14,-11));
        assertEquals(15,light.level(true,1,12,-11));
        assertEquals(12,light.level(true,4,12,-11));
        assertEquals(14,light.level(false,3,12,-11));
        assertEquals(0,light.level(false,4,11,-11));
        assertEquals(11,light.level(false,5,11,-11));
        assertEquals(0,light.level(false,8,11,-11));
        assertEquals(15,light.level(true,8,11,-11));
    }

    @Test void aTreadReceivesLightAboveAndShadesTheSpaceBelow() {
        var pos = new Pos(4,70,1);
        var light = new ProjectionLight(pos,pos,true);
        light.source(4,70,1,0,0,1);
        light.calculate();
        assertEquals(15,light.level(true,4,70,1));
        assertEquals(14,light.level(true,4,69,1));
    }

    @Test void skylightIsIndependentFromEmissiveBlocks() {
        var here = new Pos(-8,-45,13);
        var dark = new ProjectionLight(here,here,false);
        dark.source(-8,-45,13,12,15,0);
        dark.calculate();
        assertEquals(0,dark.level(true,-8,-44,13));
        assertEquals(0,dark.level(true,-8,70,13));
        assertEquals(11,dark.level(false,-8,-44,13));
        assertEquals(11,dark.level(false,-8,-46,13));
    }
}
