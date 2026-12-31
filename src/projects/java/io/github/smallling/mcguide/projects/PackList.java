package io.github.smallling.mcguide.projects;

import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.github.smallling.mcguide.projects.Tile.*;

/** A packing estimate. Reserve exact materials before allowing alternatives to use the same stacks. */
final class PackList {
    private PackList() {}

    record Row(Tile tile, int placements, int matched, int carried) {
        int need() { return placements - matched; }
        int shortfall() { return Math.max(0, need() - carried); }
    }

    // Interchangeable structural material is deliberately conservative. Never budget expensive
    // redstone components, storage blocks, falling blocks, or burnable blocks for fireproof walls.
    private static final Set<String> STONES = Set.of("stone", "cobblestone", "stone_bricks", "smooth_stone",
            "deepslate", "cobbled_deepslate", "deepslate_bricks", "deepslate_tiles", "polished_deepslate",
            "andesite", "polished_andesite", "diorite", "polished_diorite", "granite", "polished_granite",
            "basalt", "polished_basalt", "smooth_basalt", "blackstone", "polished_blackstone", "netherrack",
            "nether_bricks", "bricks", "tuff", "tuff_bricks", "sandstone", "red_sandstone", "end_stone");
    private static final Set<String> WOODS = Set.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak",
            "cherry", "mangrove", "bamboo", "crimson", "warped");

    static Map<String,Integer> read(PlayerInventory bag) {
        var items = new LinkedHashMap<String,Integer>();
        for (ItemStack stack : bag.main) add(items,stack);
        for (ItemStack stack : bag.offHand) add(items,stack);
        return items;
    }

    private static void add(Map<String,Integer> items, ItemStack stack) {
        if (stack.isEmpty()) return;
        var id=Registries.ITEM.getId(stack.getItem());
        if (id.getNamespace().equals("minecraft")) items.merge(id.getPath(),stack.getCount(),Integer::sum);
    }

    private static boolean wood(String id, String tail) {
        return id.endsWith(tail) && WOODS.contains(id.substring(0,id.length()-tail.length()));
    }

    static boolean accepts(Tile tile, String item) {
        return switch (tile) {
            case WATER -> item.equals("water_bucket");
            case LAVA -> item.equals("lava_bucket");
            case WHEAT -> item.equals("wheat_seeds");
            case WIRE -> item.equals("redstone");
            case FIRE, RED_TORCH -> item.equals("redstone_torch");
            case STONE, WALL -> STONES.contains(item) || item.endsWith("_concrete");
            case SLAB, TOP_SLAB -> item.endsWith("_slab") && !wood(item,"_slab")
                    && !item.equals("bamboo_mosaic_slab");
            case CARPET -> item.endsWith("_carpet") && !item.equals("moss_carpet");
            case BED -> item.endsWith("_bed");
            case SIGN -> wood(item,"_sign");
            case TRAPDOOR -> wood(item,"_trapdoor");
            case GLASS -> item.equals("glass") || item.endsWith("_stained_glass");
            case DIRT -> item.equals("dirt") || item.equals("grass_block");
            case JOB -> TradeGuide.byBlock(item)!=null;
            default -> !tile.material.isEmpty() && item.equals(tile.block);
        };
    }

    private static boolean flexible(Tile tile) {
        return tile==STONE || tile==WALL || tile==JOB;
    }

    static List<Row> calculate(BuildPlan plan, int from, Integer layer, Projection scan, Map<String,Integer> bag) {
        var totals=new LinkedHashMap<String,Row>();
        for (int i=from; i<plan.length(); i++) {
            var cell=plan.at(i);
            var tile=cell.tile();
            if (tile.material.isEmpty() || layer!=null && cell.at().y()!=layer) continue;
            Row row=totals.getOrDefault(tile.material,new Row(tile,0,0,0));
            int seen=scan!=null && scan.matched(i)?1:0;
            totals.put(tile.material,new Row(tile,row.placements+1,row.matched+seen,0));
        }
        var stock=new LinkedHashMap<>(bag);
        for (boolean broad : new boolean[]{false,true}) {
            totals.replaceAll((name,row) -> {
                if (flexible(row.tile)!=broad) return row;
                int available=0, reserve=row.need();
                for (var entry:stock.entrySet()) {
                    if (!accepts(row.tile,entry.getKey())) continue;
                    int count=entry.getValue();
                    available+=count;
                    int take=Math.min(count,reserve);
                    entry.setValue(count-take);
                    reserve-=take;
                }
                return new Row(row.tile,row.placements,row.matched,available);
            });
        }
        return List.copyOf(totals.values());
    }
}
