package io.github.smallling.mcguide.projects;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static io.github.smallling.mcguide.projects.Blueprint.*;

/** A build order, not a snapshot. Temporary blocks can be removed or replaced by later actions. */
record BuildPlan(String id, String anchor, List<Cell> steps, Pos min, Pos max) {
    static final int REVISION = 1;
    static final int LIMIT = 8192;

    record Section(String title, String instruction) {}

    record Cell(Pos at, Tile tile, Face facing, String action, String tip, Section section) {
        Cell {
            Objects.requireNonNull(at);
            Objects.requireNonNull(tile);
            Objects.requireNonNull(section);
            if (action.isBlank() || !at.valid() || tile.directional() && facing == null)
                throw new IllegalArgumentException("Incomplete build step " + tile + " " + at);
        }
        Face direction(int turns) { return facing == null ? null : facing.turn(turns); }
        Pos position(Pos origin, int turns) { return origin.plus(at.turn(turns)); }
        String title(int turns) {
            String label = rotate(action, turns);
            if (facing == null) return label;
            return label + " · " + tile.arrow() + direction(turns).text;
        }
        String how(int turns) {
            return rotate(tip.isEmpty() ? section.instruction : tip, turns);
        }
        String placement(int turns) {
            var side = direction(turns);
            if (side == null) return "";
            return switch (tile) {
                case HOPPER -> side == Face.DOWN ? "潜行点下方容器的顶面" :
                        "潜行点" + side.text + "边目标的" + side.turn(2).text + "面";
                case COMPARE, SUBTRACT -> "面向" + side.text + "放，单火把端向前";
                case REPEATER -> "面向" + side.text + "放，箭头指向" + side.text;
                case DELAY -> "面向" + side.text + "放，再右击三次到四档";
                case TRACK, BOOST, STOP, DETECTOR -> "面向" + side.text + "点地面，铺成"
                        + side.text + side.turn(2).text + "直线";
                case JUNCTION -> "接好三臂再放，弯轨应连" + side.text + "侧和一条支线";
                case GATE -> "面向" + side.text + "放，关闭后再引入村民";
                case LECTERN -> "站在" + side.text + "侧，面向工位放空讲台";
                case OBSERVER -> "面向" + side.text + "放，红点朝向自己";
                case PISTON, STICKY, DISPENSER, DROPPER, CRAFTER ->
                        "站在" + side.text + "侧，平视向" + side.turn(2).text + "放";
                case CHEST, FURNACE -> "站在" + side.text + "侧放，正面对着你";
                case FIRE, BUTTON, SIGN -> "点击支撑块的" + side.text + "面";
                case BED, DOOR_LEFT, DOOR_RIGHT, WOOD_DOOR -> "面向" + side.text + "放在地面上";
                case ROOF, EAVE, STOOP -> "面向" + side.text + "，点顶面或侧面下半部，高边在前";
                case LADDER -> "点背板的" + side.text + "面，另一侧留出攀爬空间";
                default -> "";
            };
        }
    }

    BuildPlan {
        steps = List.copyOf(steps);
        if (steps.isEmpty() || steps.size() > LIMIT || steps.getLast().tile != Tile.CHECK || anchor.isBlank())
            throw new IllegalArgumentException("Bad build plan " + id);
    }

    static BuildPlan create(Project project, boolean xp) {
        return create(project, xp, null);
    }

    static BuildPlan create(Project project, boolean xp, Progress site) {
        var builder = new Builder(project.id());
        if (project.iron()) IronPlans.build(builder, project.id().equals("panic"));
        else if (project.spawner()) MobPlans.spawner(builder);
        else if (project.spawn()) MobPlans.deck(builder, project.id().equals("creeper"), xp);
        else if (project.transport()) TransitPlans.build(builder, project.id());
        else if (project.village()) VillagePlans.build(builder, project.id(), site);
        else if (project.home()) HomePlans.build(builder, project.id());
        else Mechanisms.build(builder, project.id());
        return builder.finish();
    }

    // Only tagged cardinal directions rotate. Ordinary Chinese text is left intact.
    static String rotate(String text, int turns) {
        if (text.indexOf('@') < 0) return text;
        for (Face side : List.of(Face.NORTH, Face.EAST, Face.SOUTH, Face.WEST))
            text = text.replace("@" + side.text, side.turn(turns).text);
        return text;
    }

    int length() { return steps.size(); }
    Cell at(int index) { return steps.get(index); }
    int clamp(int index) { return Math.clamp(index, 0, length() - 1); }

    int section(int index, int direction) {
        var current = at(index).section;
        if (direction > 0) {
            while (index < length() && at(index).section == current) index++;
            return index == length() ? -1 : index;
        }
        while (index > 0 && at(index - 1).section == current) index--;
        if (index == 0) return -1;
        index--;
        while (index > 0 && at(index - 1).section == at(index).section) index--;
        return index;
    }

    String size(int turns) {
        int width = max.x() - min.x() + 1, depth = max.z() - min.z() + 1;
        return (turns % 2 == 0 ? width + "×" + depth : depth + "×" + width)
                + " 格 · 高 " + (max.y() - min.y() + 1);
    }

    boolean fits(Pos anchor, int turns, int bottomY, int topY) {
        return anchor != null && anchor.y() + min.y() >= bottomY && anchor.y() + max.y() < topY
                && anchor.plus(min.turn(turns)).valid() && anchor.plus(max.turn(turns)).valid();
    }

    String extras() {
        if (TransitPlans.EXTRAS.containsKey(id)) return TransitPlans.EXTRAS.get(id);
        if (VillagePlans.EXTRAS.containsKey(id)) return VillagePlans.EXTRAS.get(id);
        if (HomePlans.EXTRAS.containsKey(id)) return HomePlans.EXTRAS.get(id);
        return switch (id) {
            case "natural" -> "另备 16 个装水的桶、临时照明、护栏和脚手架。";
            case "creeper" -> "另备 11 个装水的桶、临时照明、护栏和脚手架。窄道水冲版不用猫。";
            case "spawner" -> "需要现有普通刷怪笼、照明、工具和水桶。已有完整石墙可直接利用。";
            case "panic" -> "另备 3 名成年村民、1 只命名成年僵尸、遮阳运输通道和防火措施。";
            case "social" -> "另备 5 名成年村民、运输通道和防火措施。";
            case "clock" -> "先用 4 个可堆叠物品计时。两侧拉杆同时通电才完全停机。";
            case "smelter" -> "试烧另备 1 块粗铁和 1 份煤。";
            case "cane" -> "另备 1 辆漏斗矿车。可再用 2 根甘蔗手动模拟长高。";
            case "wheat" -> "另备 1 把锄头和发射器用的 1 桶水。水收回后手动补种。";
            case "dropper" -> "另备 3 个测试物。手动试投的 1 件可以取回再用。";
            case "sorter" -> "另备 41 铁锭、4 个改名木棍、铁砧，以及铁锭和圆石各 1 件试分流。";
            case "alarm" -> "用 27 件不堆叠的工具或整箱可堆叠物品做满箱试验。";
            case "crafter" -> "每次压块要 9 个铁锭。先手动，再自动，合计 18 个。";
            default -> "按放置次数列出，已铺好的地面和拆下回收的部件可复用。";
        };
    }

    /** Counts placement operations, never claims to know what is behind walls or in chests. */
    Map<String, Integer> materials(int from) {
        var result = new LinkedHashMap<String, Integer>();
        for (int i = from; i < length(); i++) {
            String material = at(i).tile.material;
            if (!material.isEmpty()) result.merge(material, 1, Integer::sum);
        }
        return result;
    }

    static final class Builder {
        private final String id;
        private static final List<Face> SIDES = List.of(Face.NORTH, Face.EAST, Face.SOUTH, Face.WEST);
        private final Map<Pos, Tile> placed = new HashMap<>();
        private final List<Cell> cells = new ArrayList<>();
        private Section section;
        private String anchor = "对准地面上表面，上一格是原点。";
        private int x0, x1, y0, y1, z0, z1;

        Builder(String id) { this.id = id; }
        void origin(String hint) { anchor = hint; }
        void begin(String name, String how) {
            if (name.isBlank() || how.isBlank()) throw new IllegalArgumentException(name);
            section = new Section(name, how);
        }
        void put(int x, int y, int z, Tile tile) { put(x, y, z, tile, null); }
        void put(int x, int y, int z, Tile tile, Face facing) {
            add(x, y, z, tile, facing, tile.action, "");
        }
        void put(int x, int y, int z, Tile tile, Face facing, String tip) {
            add(x, y, z, tile, facing, tile.action, tip);
        }
        void check(int x, int y, int z, String action, String how) {
            add(x, y, z, Tile.CHECK, null, action, how);
        }
        void add(int x, int y, int z, Tile tile, Face facing, String action, String how) {
            x0 = Math.min(x0, x); x1 = Math.max(x1, x);
            y0 = Math.min(y0, y); y1 = Math.max(y1, y);
            z0 = Math.min(z0, z); z1 = Math.max(z1, z);
            var pos = new Pos(x, y, z);
            if (tile == Tile.STONE || tile == Tile.WALL || tile == Tile.GLASS || tile == Tile.TINTED
                    || tile == Tile.DIRT || tile == Tile.CHEST || tile == Tile.OBSIDIAN
                    || tile == Tile.BLUE_ICE || tile == Tile.GLOWSTONE || tile.facingBlock()) {
                how = contact(pos) + (how.isEmpty() ? section.instruction : how);
            } else if (tile.stairs() || tile.trim()) {
                how = ledge(pos, tile) + (how.isEmpty() ? section.instruction : how);
            }
            cells.add(new Cell(pos, tile, facing, action, how, section));
            if (tile == Tile.AIR) placed.remove(pos);
            else if (tile != Tile.CHECK) placed.put(pos, tile);
        }

        // Use only earlier steps as possible click targets. Never use a future neighbour, a
        // removed scaffold, water, redstone dust or an entity as a solid face.
        private String contact(Pos at) {
            var below = placed.get(at.plus(Face.DOWN.offset));
            if (fullBlock(below)) return "点下方方块的顶面。";
            for (Face side : SIDES) {
                if (fullBlock(placed.get(at.plus(side.offset))))
                    return "点@" + side.text + "侧方块的@" + side.turn(2).text + "面。";
            }
            if (fullBlock(placed.get(new Pos(at.x(), at.y() + 1, at.z())))) return "点上方方块的底面。";
            if (below == Tile.HOPPER || below == Tile.CHEST) return "潜行点下方容器顶沿。";
            if (below == Tile.DISPENSER || below == Tile.DROPPER || below == Tile.FURNACE || below == Tile.CRAFTER)
                return "潜行点下方容器顶面。";
            if (below == Tile.TOP_SLAB) return "点下方台阶顶面。";
            for (Face side : SIDES) {
                var neighbour = placed.get(at.plus(side.offset));
                if (neighbour == Tile.HOPPER || neighbour == Tile.CHEST)
                    return "潜行点@" + side.text + "侧容器的@" + side.turn(2).text + "面。";
            }
            if (below == null) {
                if (at.y() == 0) return "点下方地基顶面。";
                return "若悬空，先在下方垫块。点顶面放好后只拆垫块。";
            }
            // E.g. the rail and the water source under the cane farm. Keep them intact.
            for (Face side : SIDES) {
                var next = at.plus(side.offset);
                if (!placed.containsKey(next) && fullBlock(placed.get(next.plus(Face.DOWN.offset))))
                    return "在@" + side.text + "侧相邻格临时垫块，点它的@" + side.turn(2).text + "面，放好拆垫块。";
            }
            return "保留下方部件，借侧面临时垫块放好后拆回。";
        }

        // Start a projecting eave on a prop, then extend from the low edge of the previous step.
        private String ledge(Pos at, Tile tile) {
            var below = placed.get(at.plus(Face.DOWN.offset));
            if (fullBlock(below) || at.y() == 0) return contact(at);
            for (Face side : SIDES) {
                var t = placed.get(at.plus(side.offset));
                if (t == tile || fullBlock(t))
                    return "点@" + side.text + "侧" + (t == tile ? "相邻构件" : "方块")
                            + "的@" + side.turn(2).text + "面下半部。";
            }
            if (below != null) return "点下方构件顶面。";
            return "若悬空，先在下方垫块。点顶面放好后只拆垫块。";
        }

        private static boolean fullBlock(Tile tile) {
            if (tile == null) return false;
            if (tile.facingBlock() || tile == Tile.POST || tile == Tile.HAY) return true;
            return switch (tile) {
                case STONE, WALL, GLASS, TINTED, DIRT, LIGHT, OBSERVER, POWER, PISTON, STICKY,
                        OBSIDIAN, BLUE_ICE, GLOWSTONE -> true;
                default -> false;
            };
        }

        /** Alternate the traversal of parallel rows so the next block is usually adjacent. */
        void floor(int x0, int x1, int y, int z0, int z1, Tile tile) {
            for (int z = z0; z <= z1; z++)
                for (int i = x0; i <= x1; i++) put(((z - z0) & 1) == 0 ? i : x0 + x1 - i, y, z, tile);
        }
        void rim(int x0, int x1, int y, int z0, int z1, Tile tile) {
            for (int x = x0; x < x1; x++) put(x, y, z0, tile);
            for (int z = z0; z < z1; z++) put(x1, y, z, tile);
            for (int x = x1; x > x0; x--) put(x, y, z1, tile);
            for (int z = z1; z > z0; z--) put(x0, y, z, tile);
        }

        BuildPlan finish() {
            return new BuildPlan(id, anchor, cells, new Pos(x0, y0, z0), new Pos(x1, y1, z1));
        }
    }
}
