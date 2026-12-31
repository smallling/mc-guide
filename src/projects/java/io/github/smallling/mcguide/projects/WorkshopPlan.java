package io.github.smallling.mcguide.projects;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FallingBlock;
import net.minecraft.block.FluidBlock;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.Direction;

import java.util.*;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.WorkshopBlocks.*;

/** Editable local drawing. An instruction is either a block (including explicit clearance)
 * or a human checkpoint. Retain the original order for live circuits and temporary work. */
final class WorkshopPlan {
    static final Pos ZERO = new Pos(0, 0, 0);
    static final int MAX_CELLS = BuildPlan.LIMIT - 1;
    static final int MAX_SIDE = 192;
    static final int MAX_VOLUME = 400_000;

    record Task(Pos pos, BlockState state, String section, String label, String tip, BuildPlan.Cell original) {
        boolean check() { return state == null; }
        boolean air() { return !check() && state.isAir(); }
        boolean automatic() { return !check() && generated(state); }
        String title() {
            if (!label.isEmpty()) return label;
            if (air()) return "检查净空";
            String name = state.getBlock().getName().getString();
            var d = arrow(state);
            return (automatic() ? "核对" : "放置") + name + (d == null ? "" : " · " + arrowName(state) + face(d));
        }
        Task move(Pos delta, String prefix) {
            return new Task(pos.plus(delta), state, prefix + section, label, tip, original);
        }
        static Task note(Pos at, String section, String title, String how) {
            return new Task(at, null, section, title, how, null);
        }
    }

    record Bounds(Pos min, Pos max) {
        int width() { return max.x() - min.x() + 1; }
        int depth() { return max.z() - min.z() + 1; }
        int height() { return max.y() - min.y() + 1; }
        String size() { return width() + "×" + depth() + " · 高 " + height(); }
        boolean contains(Pos p) {
            return p.x() >= min.x() && p.x() <= max.x() && p.y() >= min.y() && p.y() <= max.y()
                    && p.z() >= min.z() && p.z() <= max.z();
        }
        Bounds shift(Pos p) { return new Bounds(min.plus(p), max.plus(p)); }
        boolean overlaps(Bounds b, int gap) {
            return min.x()-gap <= b.max.x() && min.z()-gap <= b.max.z() && min.y()-gap <= b.max.y()
                    && max.x()+gap >= b.min.x() && max.z()+gap >= b.min.z() && max.y()+gap >= b.min.y();
        }
        static Bounds of(Pos a, Pos b) {
            return new Bounds(new Pos(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.min(a.z(), b.z())),
                    new Pos(Math.max(a.x(), b.x()), Math.max(a.y(), b.y()), Math.max(a.z(), b.z())));
        }
        void validate() {
            if (!min.valid() || !max.valid() || width() < 1 || depth() < 1 || height() < 1
                    || width() > MAX_SIDE || depth() > MAX_SIDE || height() > MAX_SIDE
                    || (long) width() * depth() * height() > MAX_VOLUME)
                throw new IllegalArgumentException("范围过大，请分段制作");
        }
    }
    enum Repeat {
        NONE("单体"), EAST("横拼"), SOUTH("纵拼"), SPACE("并列留道");
        final String label;
        Repeat(String label) { this.label = label; }
    }
    record Style(int turns, boolean mirror, Palette palette, Repeat repeat, int count, boolean efficient) {
        static final Style DEFAULT = new Style(0, false, Palette.ORIGINAL, Repeat.NONE, 1, true);
        boolean valid() { return turns >= 0 && turns < 4 && palette != null && repeat != null
                && count >= 1 && count <= 8 && (repeat != Repeat.NONE || count == 1); }
        Pos transform(Pos p) { return (mirror ? new Pos(-p.x(), p.y(), p.z()) : p).turn(turns); }
        Pos inverse(Pos p) {
            var raw=p.turn(-turns);
            return mirror?new Pos(-raw.x(),raw.y(),raw.z()):raw;
        }
        Pos delta(Bounds box,int part) {
            return switch (repeat) {
                case NONE -> ZERO;
                case SOUTH -> new Pos(0,0,part*box.depth());
                case EAST -> new Pos(part*box.width(),0,0);
                case SPACE -> new Pos(part*(box.width()+4),0,0);
            };
        }
        Style rotate() { return new Style((turns+1)%4, mirror, palette, repeat, count, efficient); }
        Style reflect() { return new Style(turns, !mirror, palette, repeat, count, efficient); }
        Style paint(Palette v) { return new Style(turns, mirror, v, repeat, count, efficient); }
        Style repeat(Repeat axis, int n) { return new Style(turns, mirror, palette, axis, n, efficient); }
        Style order() { return new Style(turns, mirror, palette, repeat, count, !efficient); }
        String orient(String text) {
            if (mirror) text = text.replace("@西","@~").replace("@东","@西").replace("@~","@东");
            return BuildPlan.rotate(text, turns);
        }
    }
    record Supply(Item item, int need, int carried) {
        int lack() { return Math.max(0, need - carried); }
        String name() { return item.getName().getString(); }
        String key() { return Registries.ITEM.getId(item).getPath(); }
    }

    final String id, name, note;
    final List<Task> steps;
    final Map<Pos, Integer> last;
    final Bounds box;
    final int circuits, solids;
    final boolean reorderable;
    final List<Zone> zones;
    record Zone(String name, Bounds bounds, boolean reserved) {}

    WorkshopPlan(String id, String name, String note, List<Task> tasks, boolean reorderable) {
        this(id, name, note, tasks, reorderable, List.of());
    }

    WorkshopPlan(String id, String name, String note, List<Task> tasks, boolean reorderable, List<Zone> zones) {
        if (tasks.isEmpty() || tasks.size() > MAX_CELLS)
            throw new IllegalArgumentException("每份施工图需 1–" + MAX_CELLS + " 步，请拆分");
        this.id = id;
        this.name = name;
        this.note = note;
        this.steps = List.copyOf(tasks);
        this.reorderable = reorderable;
        this.zones = List.copyOf(zones);
        Map<Pos,Integer> end = new LinkedHashMap<>();
        int x0=Integer.MAX_VALUE, y0=x0, z0=x0, x1=Integer.MIN_VALUE, y1=x1, z1=x1;
        for (int i=0; i<steps.size(); i++) {
            Task t=steps.get(i);
            Pos p=t.pos;
            if (!t.check()) end.put(p,i);
            x0=Math.min(x0,p.x()); y0=Math.min(y0,p.y()); z0=Math.min(z0,p.z());
            x1=Math.max(x1,p.x()); y1=Math.max(y1,p.y()); z1=Math.max(z1,p.z());
        }
        box = new Bounds(new Pos(x0,y0,z0), new Pos(x1,y1,z1));
        box.validate();
        last = Collections.unmodifiableMap(end);
        int c=0, n=0;
        for (int i : end.values()) {
            if (steps.get(i).air()) continue;
            n++;
            if (circuit(steps.get(i).state)) c++;
        }
        if (n == 0) throw new IllegalArgumentException("范围内没有可建造方块");
        circuits = c;
        solids = n;
    }

    static WorkshopPlan classic(Project project, BuildPlan plan) {
        List<Task> steps = new ArrayList<>();
        for (var c : plan.steps()) {
            BlockState s = c.tile() == Tile.CHECK ? null : ProjectionBlocks.state(c, 0);
            String tip = c.tip().isEmpty() ? c.section().instruction() : c.tip();
            steps.add(new Task(c.at(), s, c.section().title(), c.action(), tip, c));
        }
        return new WorkshopPlan(project.id(), project.name(), plan.anchor(), steps, false);
    }

    Task at(int index) { return steps.get(index); }
    Task block(Pos p) { var i=last.get(p); return i == null ? null : at(i); }
    int clamp(int index) { return Math.clamp(index, 0, steps.size()-1); }
    int section(int cursor, int direction) {
        int i = cursor;
        if (direction < 0) {
            while (i > 0 && at(i-1).section.equals(at(i).section)) i--;
            if (i > 0) i--;
            while (i > 0 && at(i-1).section.equals(at(i).section)) i--;
        } else while (i+1 < steps.size() && at(i).section.equals(at(cursor).section)) i++;
        return i;
    }

    WorkshopPlan styled(Style style) {
        if (!style.valid()) throw new IllegalArgumentException("图纸设置无效");
        if ((long)steps.size() * style.count > MAX_CELLS) throw new IllegalArgumentException("超过步数上限，请减少拼接数量");
        List<Task> list=new ArrayList<>();
        List<Zone> areas=new ArrayList<>();
        List<Task> ordered = reorderable ? order(steps, style.efficient) : steps;
        for (int k=0; k<style.count; k++) {
            Pos delta = style.delta(box,k);
            String prefix = style.count > 1 ? (k+1)+"段 · " : "";
            for (Task task : ordered) {
                Pos p = style.transform(task.pos.plus(delta));
                String action=style.orient(task.label);
                String tip=style.orient(task.tip);
                var old = task.original;
                BlockState state=null;
                if (!task.check()) {
                    // Leave fire barriers, functional surfaces, levers and machine logic intact.
                    BlockState painted=style.palette.apply(task.state);
                    if (painted.getBlock()!=task.state.getBlock()) {
                        action="";
                        tip="按当前配色选材 · "+WorkshopProbe.placement(WorkshopBlocks.transform(painted,style.mirror,style.turns));
                        old=null;
                    }
                    state=WorkshopBlocks.transform(painted,style.mirror,style.turns);
                }
                if (old!=null) {
                    var dir=old.facing();
                    if (style.mirror && (dir==Blueprint.Face.WEST || dir==Blueprint.Face.EAST)) dir=dir.turn(2);
                    Tile tile=old.tile();
                    if (style.mirror && tile==Tile.DOOR_LEFT) tile=Tile.DOOR_RIGHT;
                    else if (style.mirror && tile==Tile.DOOR_RIGHT) tile=Tile.DOOR_LEFT;
                    old=new BuildPlan.Cell(p,tile,dir==null ? null : dir.turn(style.turns),action,tip,old.section());
                    action=old.title(0);
                }
                list.add(new Task(p,state,prefix + style.orient(task.section),action,tip,old));
            }
            for (Zone zone:zones) {
                Bounds b=zone.bounds.shift(delta);
                areas.add(new Zone(prefix+zone.name,Bounds.of(style.transform(b.min),style.transform(b.max)),zone.reserved));
            }
        }
        return new WorkshopPlan(id,name,style.orient(note),list,false,areas);
    }

    // Optimise only independent template cells. Never sort an authored sequence with
    // test runs, removals, livestock, temporary water barriers or a shutdown procedure.
    static List<Task> order(List<Task> tasks, boolean efficient) {
        List<Task> list = new ArrayList<>(tasks);
        Comparator<Task> order = Comparator.comparingInt(WorkshopPlan::phase)
                .thenComparingInt(t -> t.pos.y());
        if (efficient) order=order.thenComparing(t -> t.check() ? "" : WorkshopBlocks.id(t.state))
                .thenComparingInt(t -> t.pos.z())
                .thenComparingInt(t -> (t.pos.z() & 1)==0 ? t.pos.x() : -t.pos.x());
        else order=order.thenComparingInt(t -> t.pos.z()).thenComparingInt(t -> t.pos.x());
        list.sort(order);
        return list;
    }

    private static int phase(Task t) {
        if (t.check()) return 10;
        if (t.air()) return 0;
        BlockState s=t.state;
        if (s.getBlock() instanceof FluidBlock) return 7;
        // A powered rail can sit directly on a redstone block. A lily pad needs the water first.
        if (s.getBlock() instanceof net.minecraft.block.AbstractRailBlock || s.isOf(Blocks.LILY_PAD)) return 9;
        if (s.isOf(Blocks.REDSTONE_BLOCK) || s.isOf(Blocks.REDSTONE_TORCH) || s.isOf(Blocks.REDSTONE_WALL_TORCH)
                || s.isOf(Blocks.OBSERVER)) return 8;
        if (s.isOf(Blocks.REDSTONE_WIRE) || s.isOf(Blocks.REPEATER) || s.isOf(Blocks.COMPARATOR)) return 6;
        if (generated(s)) return 5;
        if (s.contains(net.minecraft.state.property.Properties.BED_PART) || s.getBlock() instanceof net.minecraft.block.DoorBlock)
            return 4;
        if (s.isOf(Blocks.HOPPER)) return 3;
        if (s.isOf(Blocks.LADDER) || s.isOf(Blocks.LANTERN) || s.isOf(Blocks.TORCH)
                || s.isOf(Blocks.WALL_TORCH) || s.isOf(Blocks.SOUL_LANTERN)
                || s.getBlock() instanceof FallingBlock || s.isOf(Blocks.LEVER) || s.getBlock() instanceof net.minecraft.block.ButtonBlock)
            return 2;
        return 1;
    }

    List<Supply> supplies(int cursor, Integer layer, Map<String,Integer> bag, java.util.function.IntPredicate fit) {
        Map<Item,Integer> total=new LinkedHashMap<>();
        Set<Pos> tilled=new HashSet<>();
        for(Task t:steps) if(!t.check() && t.state.isOf(Blocks.DIRT)) tilled.add(t.pos);
        for (int i=cursor; i<steps.size(); i++) {
            Task t=at(i);
            if (t.check() || t.air() || layer!=null && layer!=t.pos.y() || fit.test(i)) continue;
            if(t.state.isOf(Blocks.FARMLAND) && tilled.contains(t.pos)) continue;
            Item item=item(t.state);
            if (item!=Items.AIR) total.merge(item,units(t.state),Integer::sum);
            if(t.state.isOf(Blocks.LAVA_CAULDRON)) total.merge(Items.LAVA_BUCKET,1,Integer::sum);
            if(t.state.isOf(Blocks.POWDER_SNOW_CAULDRON)) total.merge(Items.POWDER_SNOW_BUCKET,1,Integer::sum);
            if (t.state.isOf(Blocks.WATER_CAULDRON) || t.state.contains(net.minecraft.state.property.Properties.WATERLOGGED)
                    && t.state.get(net.minecraft.state.property.Properties.WATERLOGGED))
                total.merge(Items.WATER_BUCKET,1,Integer::sum);
        }
        return total.entrySet().stream().map(e -> new Supply(e.getKey(), e.getValue(),
                bag.getOrDefault(Registries.ITEM.getId(e.getKey()).getPath(),0)))
                .sorted(Comparator.comparingInt(Supply::lack).reversed().thenComparing(Supply::key)).toList();
    }

    /** A render-only model. A separated layer must never become a placement position. */
    record Model(Projection projection, Map<Integer,BlockState> states, int scale, int base) {
        int y(int real) { return base+(real-base)*scale; }
        Pos lift(Pos actual) { return new Pos(actual.x(), y(actual.y()), actual.z()); }
    }
    Model model(Pos origin, int gap) {
        int min=box.min.y(), scale=gap+1;
        int high=min+(box.height()-1)*scale;
        Bounds display = new Bounds(box.min,new Pos(box.max.x(),high,box.max.z()));
        display.validate();
        List<BuildPlan.Cell> cells=new ArrayList<>();
        Map<Integer,BlockState> states=new HashMap<>();
        var section=new BuildPlan.Section("工坊", name);
        for (int i=0; i<steps.size(); i++) {
            Task t=at(i);
            Pos pos=new Pos(t.pos.x(),min+(t.pos.y()-min)*scale,t.pos.z());
            Tile shape=t.check()?Tile.CHECK:t.air()?Tile.AIR:t.original!=null?t.original.tile():Tile.STONE;
            if (!t.check()) states.put(i,t.state);
            if (t.original!=null && !t.check()) {
                cells.add(new BuildPlan.Cell(pos,shape,t.original.facing(),t.title(),t.tip,section));
            } else cells.add(new BuildPlan.Cell(pos,shape,null,"工坊","",section));
        }
        if (cells.getLast().tile()!=Tile.CHECK)
            cells.add(new BuildPlan.Cell(box.min,Tile.CHECK,null,"验收","",section));
        BuildPlan plan=new BuildPlan(id,name,cells,display.min,display.max);
        return new Model(new Projection(plan,BuildMark.at(origin,0,0,false)),Map.copyOf(states),scale,min);
    }
}
