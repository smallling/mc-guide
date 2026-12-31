package io.github.smallling.mcguide.projects;

import net.minecraft.block.*;
import net.minecraft.block.enums.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.nbt.*;
import net.minecraft.world.EmptyBlockView;
import net.minecraft.util.math.*;

import java.io.IOException;
import java.util.*;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.WorkshopBlocks.*;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;
import static net.minecraft.state.property.Properties.*;

final class DrawingChecks {
    private DrawingChecks() {}
    static void require(boolean ok,String note) { if (!ok) throw new AssertionError("Drawing: "+note); }

    static void run(MinecraftClient mc) {
        var issues=new LinkedHashSet<String>();
        Set<BlockState> states=Collections.newSetFromMap(new IdentityHashMap<>());
        int classic=0, art=0;
        for (Project project:Project.load()) for (boolean xp:new boolean[]{false,true}) {
            if (xp && !project.id().equals("natural")) continue;
            var original=BuildPlan.create(project,xp);
            var plan=WorkshopPlan.classic(project,original);
            require(original.length()==plan.steps.size(),plan.id);
            test(plan,states); classic++;
        }
        for(var design:Architecture.values()) {
            var plan=design.design(Architecture.Shape.DEFAULT);
            test(plan,states); art++;
            supports(plan,issues);
            for(boolean lite:new boolean[]{true,false}) {
                var p=plan.last.keySet().stream().filter(q -> !plan.block(q).air()).findFirst().orElseThrow();
                var root=PlanFiles.encode(plan,plan.name,List.of(new PlanFiles.Note(p,"放在顶面")),lite);
                var result=PlanFiles.decode(lite?"test.litematic":"test.schem",root);
                require(result.notes().size()==1 && result.notes().getFirst().pos().equals(p),"tutorial position");
                require(result.plan().solids==plan.solids,plan.name+" exchange size");
                for(int i:plan.last.values()) if(!plan.at(i).air())
                    require(result.plan().block(plan.at(i).pos()).state()==plan.at(i).state(),plan.id+" exchange state "+i);
            }
        }
        for(var roof:Architecture.Roof.values()) for(int x:new int[]{2,8,16}) for(int z:new int[]{2,7,16}) {
            var plan=Architecture.ROOF.design(new Architecture.Shape(roof,x,z));
            require(plan.box.width()==x*2+1 && plan.box.depth()==z*2+1,"adjustable roof "+roof);
        }
        var projects=Project.load();
        for(var lesson:Lessons.values()) {
            var plan=lesson.design(projects);
            test(plan,states);
            require(plan.circuits>0 && lesson.choices.size()==3 && !lesson.output(true,false,1).isEmpty(),lesson.title);
        }
        for(var base:District.values()) for(int gap:new int[]{0,4,8}) {
            var plan=base.design(projects,gap,true);
            test(plan,states);
            System.out.println("DISTRICT "+base.name()+" gap="+gap+" n="+plan.steps.size()+" "+plan.box.size());
        }
        for(var state:states) {
            require(parse(encode(state))==state,"state codec "+state);
            for(int turn=0;turn<4;turn++) for(boolean mirror:new boolean[]{false,true}) {
                var t=transform(state,mirror,turn);
                var d=arrow(state);
                if (d!=null) {
                    if (mirror && d.getAxis()==Direction.Axis.X) d=d.getOpposite();
                    if (d.getAxis()!=Direction.Axis.Y) for(int k=0;k<turn;k++) d=d.rotateYClockwise();
                    if(arrow(t)!=d) issues.add("wrong arrow "+state+" mirror="+mirror+" turn="+turn+" got "+arrow(t));
                }
                if(transform(t,mirror,mirror?turn:4-turn)!=state)
                    issues.add("not reversible "+state+" mirror="+mirror+" turn="+turn);
            }
            for(var palette:Palette.values()) {
                var paint=palette.apply(state);
                require(arrow(paint)==arrow(state),"palette changed orientation");
                var material=item(paint);
                if(material!=net.minecraft.item.Items.AIR && SupplyHints.get(material).startsWith("打开背包配方书"))
                    issues.add("missing alternate material hint "+material);
            }
        }
        files(mc);
        issues.forEach(issue -> System.out.println("DESIGN ISSUE "+issue));
        require(issues.isEmpty(),issues.size()+" support or transform issues");
        System.out.println("MCGUIDE WORKSHOP drawings="+classic+" architecture="+art+" poses=8 palettes="+Palette.values().length+" roofs=36 formats=2");
    }

    static void test(WorkshopPlan plan,Set<BlockState> states) {
        require(plan.solids>0 && !plan.name.isBlank(),plan.id);
        for(var t:plan.steps) if(!t.check()) states.add(t.state());
        var posed=plan.styled(Style.DEFAULT.reflect().rotate());
        var model=posed.model(ZERO,0);
        require(model.projection().cells.length==plan.last.size(),plan.name+" projection index");
        require(posed.box.width()==plan.box.depth() && posed.box.depth()==plan.box.width(),plan.name+" bounds");
        var supplies=posed.supplies(0,null,Map.of(),i->false);
        require(!supplies.isEmpty(),plan.id+" supplies");
        for(var supply:supplies)
            require(!SupplyHints.get(supply.item()).startsWith("打开背包配方书"),plan.id+" missing hint "+supply.key());
    }

    static void supports(WorkshopPlan plan,Set<String> issues) {
        for(int i:plan.last.values()) {
            var t=plan.at(i);
            var s=t.state();
            if (s.isAir()) continue;
            var p=SiteReader.block(t.pos());
            BlockPos mount=null;
            if (s.getBlock() instanceof LanternBlock) mount=s.get(HANGING)?p.up():p.down();
            if (s.isOf(Blocks.LADDER)) mount=p.offset(facing(s).getOpposite());
            if (s.getBlock() instanceof BedBlock || s.getBlock() instanceof DoorBlock || s.getBlock() instanceof FallingBlock)
                mount=p.down();
            if (mount!=null && mount.getY()>=plan.box.min().y()) {
                var backing=plan.block(new Pos(mount.getX(),mount.getY(),mount.getZ()));
                if (backing==null || backing.air()) issues.add(plan.id+" unsupported "+id(s)+" "+t.pos());
            }
            if (s.getBlock() instanceof BedBlock) {
                var peer=p.offset(s.get(BED_PART)==BedPart.FOOT?facing(s):facing(s).getOpposite());
                var other=plan.block(new Pos(peer.getX(),peer.getY(),peer.getZ()));
                if (other==null || other.state().getBlock()!=s.getBlock() || other.state().get(BED_PART)==s.get(BED_PART))
                    issues.add(plan.id+" mismatched bed "+t.pos());
            }
            if (s.getBlock() instanceof DoorBlock && s.get(DOUBLE_BLOCK_HALF)==DoubleBlockHalf.LOWER) {
                Task other=plan.block(t.pos().plus(new Pos(0,1,0)));
                if (other==null || !other.state().isOf(s.getBlock())) issues.add(plan.id+" missing upper door");
                for(int sign:new int[]{-1,1}) for(int h=0;h<=1;h++) {
                    Task side=plan.block(t.pos().plus(new Pos(0,h,sign)));
                    if(side!=null && side.state().isOpaqueFullCube(EmptyBlockView.INSTANCE,BlockPos.ORIGIN))
                        issues.add(plan.id+" doorway blocked at "+side.pos());
                }
            }
        }
    }

    static void files(MinecraftClient mc) {
        try {
            var files=new PlanFiles(mc.runDirectory.toPath().resolve("exchange-tests"));
            var sample=Architecture.INN.design(Architecture.Shape.DEFAULT);
            var p=sample.last.keySet().iterator().next();
            var note=new PlanFiles.Note(p,"核对梁底");
            var first=Style.DEFAULT.reflect().rotate().repeat(Repeat.SPACE,2);
            var copy=PlanFiles.relocate(List.of(note),sample,Style.DEFAULT,sample,first);
            require(copy.size()==2 && copy.getFirst().pos().equals(first.transform(p)),"transform note");
            var secondStyle=first.rotate().reflect().repeat(Repeat.SOUTH,2);
            var change=new PlanFiles.Note(copy.getLast().pos(),"第二座");
            var revised=PlanFiles.relocate(List.of(copy.getFirst(),change),sample,first,sample,secondStyle);
            require(revised.getLast().text().equals("第二座") &&
                    revised.getLast().pos().equals(secondStyle.transform(p.plus(secondStyle.delta(sample.box,1)))),"copy note");
            require(PlanFiles.relocate(revised,sample,secondStyle,sample,Style.DEFAULT).equals(List.of(note)),"single note");
            var kitchen=Architecture.KITCHEN.design(Architecture.Shape.DEFAULT);
            var materials=kitchen.supplies(0,null,Map.of(),i->false);
            require(materials.stream().anyMatch(m->m.key().equals("water_bucket") && m.need()==1),"cauldron water");
            require(materials.stream().anyMatch(m->m.key().equals("cauldron") && m.need()==1),"cauldron body");
            var wheat=Project.load().stream().filter(proj->proj.id().equals("wheat")).findFirst().orElseThrow();
            var farm=WorkshopPlan.classic(wheat,BuildPlan.create(wheat,false));
            require(farm.supplies(0,null,Map.of(),i->false).stream()
                    .anyMatch(m->m.key().equals("dirt") && m.need()==4),"do not double count hoed dirt");
            for(boolean lite:new boolean[]{true,false}) {
                var plan=sample.styled(secondStyle);
                String file=files.write(plan,"mirrored",revised,lite);
                require(files.read(file).notes().equals(revised),"transformed note exchange");
            }
            for(boolean lite:new boolean[]{true,false}) {
                var file=files.write(sample,"test",List.of(),lite);
                require(files.list().contains(file) && files.read(file).plan().solids==sample.solids,"disk exchange");
                require(!files.write(sample,"test",List.of(),lite).equals(file),"existing file overwritten");
            }
            try { files.read("../escape.schem"); throw new AssertionError("accepted traversal"); }
            catch(IOException expected) {}
            NbtCompound root=PlanFiles.encode(sample,"test",List.of(),false).getCompound("Schematic");
            var blocks=root.getCompound("Blocks");
            root.putInt("Version",2); root.put("Palette",blocks.getCompound("Palette"));
            root.putByteArray("BlockData",blocks.getByteArray("Data")); root.remove("Blocks");
            require(PlanFiles.decode("v2.schem",root).plan().solids==sample.solids,"Sponge v2");
            root.putByteArray("BlockData",new byte[]{(byte)128});
            try { PlanFiles.decode("bad.schem",root); throw new AssertionError("accepted malformed varint"); }
            catch(IllegalArgumentException expected) {}
            var structure=PlanFiles.encode(sample,"test",List.of(),true);
            var regions=structure.getCompound("Regions");
            var r=regions.getCompound("Build");
            var size=r.getCompound("Size"); var pos=r.getCompound("Position");
            pos.putInt("x",pos.getInt("x")+size.getInt("x")-1);
            size.putInt("x",-size.getInt("x"));
            var second=r.copy();
            second.getCompound("Position").putInt("x",pos.getInt("x")+22);
            regions.put("second",second);
            var pair=PlanFiles.decode("pair.litematic",structure).plan();
            require(pair.solids==sample.solids*2 && pair.box.min().x()==sample.box.min().x(),"signed regions");
        } catch(IOException ex) { throw new AssertionError("file exchange",ex); }
    }
}
