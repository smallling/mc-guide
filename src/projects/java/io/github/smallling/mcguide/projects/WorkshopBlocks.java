package io.github.smallling.mcguide.projects;

import net.minecraft.block.*;
import net.minecraft.block.enums.*;
import net.minecraft.command.argument.BlockArgumentParser;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Property;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;

import java.util.*;

import static net.minecraft.state.property.Properties.*;

/** Vanilla block states only. No placement packets, block entity data or commands. */
final class WorkshopBlocks {
    private WorkshopBlocks() {}

    private static final BlockRotation[] TURNS = {BlockRotation.NONE, BlockRotation.CLOCKWISE_90,
            BlockRotation.CLOCKWISE_180, BlockRotation.COUNTERCLOCKWISE_90};

    static String id(BlockState state) { return Registries.BLOCK.getId(state.getBlock()).getPath(); }
    static String encode(BlockState state) { return BlockArgumentParser.stringifyBlockState(state); }

    static BlockState parse(String description) {
        if (description == null || description.length() > 512 || description.isEmpty())
            throw new IllegalArgumentException("方块描述缺失或过长");
        int i = description.indexOf('[');
        String name = i < 0 ? description : description.substring(0, i);
        Identifier key = Identifier.tryParse(name);
        if (key == null || !key.getNamespace().equals("minecraft") || !Registries.BLOCK.containsId(key))
            throw new IllegalArgumentException("不支持的方块 " + name);
        Block block = Registries.BLOCK.get(key);
        BlockState state = block.getDefaultState();
        if (i < 0) return state;
        if (!description.endsWith("]") || i + 2 >= description.length())
            throw new IllegalArgumentException("方块属性格式有误");
        Set<String> seen = new HashSet<>();
        for (String entry : description.substring(i + 1, description.length() - 1).split(",", -1)) {
            int equal = entry.indexOf('=');
            String field = equal > 0 ? entry.substring(0, equal) : "";
            var property = block.getStateManager().getProperty(field);
            if (property == null || !seen.add(field)) throw new IllegalArgumentException(name + " 的属性有误");
            state = with(state, property, entry.substring(equal + 1));
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState s, Property<T> p, String value) {
        return s.with(p, p.parse(value).orElseThrow(() -> new IllegalArgumentException("无效属性 " + p.getName())));
    }

    static String face(Direction side) {
        return switch (side) {
            case UP -> "上"; case DOWN -> "下"; case EAST -> "东"; case WEST -> "西";
            case NORTH -> "北"; case SOUTH -> "南";
        };
    }

    static Direction facing(BlockState s) {
        if (s.contains(FACING)) return s.get(FACING);
        if (s.contains(HORIZONTAL_FACING)) return s.get(HORIZONTAL_FACING);
        if (s.contains(HopperBlock.FACING)) return s.get(HopperBlock.FACING);
        return s.contains(ORIENTATION) ? s.get(ORIENTATION).getFacing() : null;
    }

    static Direction arrow(BlockState s) {
        Direction d = facing(s);
        if (s.getBlock() instanceof AbstractRedstoneGateBlock) return d.getOpposite();
        if (s.getBlock() instanceof HopperBlock || s.getBlock() instanceof PistonBlock ||
                s.isOf(Blocks.OBSERVER) || s.getBlock() instanceof DispenserBlock || s.isOf(Blocks.CRAFTER)) return d;
        return null;
    }

    static String arrowName(BlockState s) {
        if (s.isOf(Blocks.OBSERVER)) return "侦测面";
        if (s.getBlock() instanceof PistonBlock) return "推出";
        if (s.isOf(Blocks.HOPPER)) return "出口";
        return "输出";
    }

    static boolean circuit(BlockState s) {
        return s.emitsRedstonePower() || arrow(s) != null || s.isOf(Blocks.REDSTONE_LAMP)
                || s.isOf(Blocks.NOTE_BLOCK) || s.isOf(Blocks.TARGET) || s.getBlock() instanceof PoweredRailBlock;
    }

    static boolean generated(BlockState s) {
        return s.contains(BED_PART) && s.get(BED_PART) == BedPart.HEAD
                || s.contains(DOUBLE_BLOCK_HALF) && s.get(DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
                || s.isOf(Blocks.PISTON_HEAD) || s.isOf(Blocks.NETHER_PORTAL)
                || s.getBlock() instanceof FluidBlock && !s.getFluidState().isStill();
    }

    static Item item(BlockState s) {
        if (s == null || s.isAir() || generated(s)) return Items.AIR;
        if(s.isOf(Blocks.WATER_CAULDRON) || s.isOf(Blocks.LAVA_CAULDRON)
                || s.isOf(Blocks.POWDER_SNOW_CAULDRON)) return Items.CAULDRON;
        if(s.isOf(Blocks.POWDER_SNOW)) return Items.POWDER_SNOW_BUCKET;
        if(s.isOf(Blocks.WALL_TORCH)) return Items.TORCH;
        if(s.isOf(Blocks.REDSTONE_WALL_TORCH)) return Items.REDSTONE_TORCH;
        if(s.isOf(Blocks.SOUL_WALL_TORCH)) return Items.SOUL_TORCH;
        if (s.isOf(Blocks.WATER)) return Items.WATER_BUCKET;
        if (s.isOf(Blocks.LAVA)) return Items.LAVA_BUCKET;
        if (s.isOf(Blocks.FARMLAND) || s.isOf(Blocks.DIRT_PATH)) return Items.DIRT;
        if (s.isOf(Blocks.REDSTONE_WIRE)) return Items.REDSTONE;
        if (s.isOf(Blocks.WHEAT)) return Items.WHEAT_SEEDS;
        if (s.isOf(Blocks.COCOA)) return Items.COCOA_BEANS;
        if (s.isOf(Blocks.CARROTS)) return Items.CARROT;
        if (s.isOf(Blocks.POTATOES)) return Items.POTATO;
        if (s.isOf(Blocks.BEETROOTS)) return Items.BEETROOT_SEEDS;
        if (s.isOf(Blocks.TRIPWIRE)) return Items.STRING;
        if (s.isOf(Blocks.BUBBLE_COLUMN)) return Items.WATER_BUCKET;
        return s.getBlock().asItem();
    }

    static int units(BlockState s) {
        if (s.contains(SLAB_TYPE) && s.get(SLAB_TYPE) == SlabType.DOUBLE) return 2;
        if (s.contains(FLOWER_AMOUNT)) return s.get(FLOWER_AMOUNT);
        if (s.contains(CANDLES)) return s.get(CANDLES);
        if (s.contains(PICKLES)) return s.get(PICKLES);
        if (s.contains(LAYERS)) return s.get(LAYERS);
        if (s.contains(EGGS)) return s.get(EGGS);
        return 1;
    }

    static BlockState transform(BlockState state, boolean reflect, int turns) {
        if (reflect) {
            BlockState m = state.mirror(BlockMirror.FRONT_BACK);
            // Mirror across the local x=0 plane. Handedness changes even for north-facing
            // stairs and doors. Vanilla's placement mirroring can leave shape unchanged.
            if (m.contains(STAIR_SHAPE)) m = m.with(STAIR_SHAPE, switch (state.get(STAIR_SHAPE)) {
                case INNER_LEFT -> StairShape.INNER_RIGHT;
                case INNER_RIGHT -> StairShape.INNER_LEFT;
                case OUTER_LEFT -> StairShape.OUTER_RIGHT;
                case OUTER_RIGHT -> StairShape.OUTER_LEFT;
                case STRAIGHT -> StairShape.STRAIGHT;
            });
            if (m.contains(DOOR_HINGE)) m = m.with(DOOR_HINGE,
                    state.get(DOOR_HINGE) == DoorHinge.LEFT ? DoorHinge.RIGHT : DoorHinge.LEFT);
            if (m.contains(CHEST_TYPE)) m = m.with(CHEST_TYPE, switch (state.get(CHEST_TYPE)) {
                case LEFT -> ChestType.RIGHT; case RIGHT -> ChestType.LEFT; case SINGLE -> ChestType.SINGLE;
            });
            // Several vanilla blocks (including anvils) inherit a no-op mirror.
            // A local x reflection must still flip the east/west facing property.
            var facing = facing(state);
            if (facing != null && facing.getAxis() == Direction.Axis.X) {
                var opposite = facing.getOpposite();
                if (state.contains(HORIZONTAL_FACING)) m = m.with(HORIZONTAL_FACING, opposite);
                else if (state.contains(FACING)) m = m.with(FACING, opposite);
                else if (state.contains(HopperBlock.FACING)) m = m.with(HopperBlock.FACING, opposite);
            }
            state = m;
        }
        return state.rotate(TURNS[Math.floorMod(turns, 4)]);
    }

    enum Palette {
        ORIGINAL("原材质", "", "", ""),
        NORTH("松木石堡", "spruce", "stone_brick", "deepslate_tile"),
        SPRING("樱木白庭", "cherry", "quartz", "dark_prismarine"),
        DESERT("暖砂金秋", "acacia", "sandstone", "brick"),
        TIDE("潮汐青瓦", "warped", "prismarine_brick", "prismarine"),
        NIGHT("暗木深岩", "dark_oak", "deepslate_brick", "polished_blackstone_brick");

        final String label, wood, stone, roof;
        private final Map<BlockState, BlockState> cache = new IdentityHashMap<>();

        Palette(String label, String wood, String stone, String roof) {
            this.label = label;
            this.wood = wood;
            this.stone = stone;
            this.roof = roof;
        }

        private static final List<String> WOODS = List.of("spruce","birch","oak","dark_oak","acacia","cherry",
                "jungle","mangrove","warped","crimson");
        private static final Set<String> WOOD_PARTS = Set.of("planks","slab","stairs","fence","fence_gate",
                "log","wood","stem","hyphae","door","trapdoor");
        static String full(String material) {
            return switch (material) {
                case "sandstone", "prismarine", "dark_prismarine" -> material;
                case "quartz" -> "quartz_block";
                default -> material + "s";
            };
        }
        BlockState apply(BlockState state) {
            if (this == ORIGINAL) return state;
            return cache.computeIfAbsent(state, this::substitute);
        }
        private BlockState substitute(BlockState state) {
            String name = id(state);
            for (String v : WOODS) if (name.startsWith(v + "_")) {
                String part = name.substring(v.length() + 1);
                if (!WOOD_PARTS.contains(part)) continue;
                if (part.equals("log") || part.equals("stem")) part = wood.equals("warped") ? "stem" : "log";
                if (part.equals("wood") || part.equals("hyphae")) part = wood.equals("warped") ? "hyphae" : "wood";
                return swap(state, wood + "_" + part);
            }
            return switch (name) {
                case "stone", "cobblestone", "stone_bricks" -> swap(state, full(stone));
                case "stone_slab","stone_brick_slab","cobblestone_slab" -> swap(state, stone + "_slab");
                case "stone_stairs","stone_brick_stairs","cobblestone_stairs" -> swap(state, stone + "_stairs");
                case "deepslate_tiles" -> swap(state, full(roof));
                case "deepslate_tile_stairs" -> swap(state, roof + "_stairs");
                case "deepslate_tile_slab" -> swap(state, roof + "_slab");
                default -> state;
            };
        }
        private BlockState swap(BlockState s, String replacement) {
            var target = parse(replacement);
            for (var property : s.getProperties()) {
                if (!target.contains(property)) return s;
                target = copy(s, target, property);
            }
            return target;
        }
        private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> p) {
            return to.with(p, from.get(p));
        }
    }
}
