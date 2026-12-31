package io.github.smallling.mcguide.projects;

import net.minecraft.block.Blocks;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.client.MinecraftClient;
import net.minecraft.screen.EnchantmentScreenHandler;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.LightType;

import static net.minecraft.state.property.Properties.*;

/** A reading for the pointed-at block or an already open vanilla GUI. Never scans a room. */
final class HomeReader {
    private HomeReader() {}

    static String focus(MinecraftClient mc, Project project) {
        if (mc.world == null || mc.player == null || !(mc.crosshairTarget instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || !mc.world.isChunkLoaded(hit.getBlockPos())) return "";
        var pos = hit.getBlockPos();
        var block = mc.world.getBlockState(pos);
        if (block.getBlock() instanceof StairsBlock) {
            var face = Blueprint.Face.parse(block.get(HORIZONTAL_FACING).asString());
            return (block.get(BLOCK_HALF) == BlockHalf.BOTTOM ? "正放楼梯" : "倒放楼梯，检查坡面")
                    + " · 高边朝" + face.text;
        }
        return switch (project.id()) {
            case "cottage" -> block.isOf(Blocks.CAMPFIRE)
                    ? block.get(LIT) ? "营火已点燃，留出冒烟口" : "营火未点燃，检查是否进水" : "";
            case "glasshouse" -> {
                if (block.isOf(Blocks.FARMLAND)) {
                    int level = block.get(MOISTURE);
                    yield "湿度 " + level + "/7" + (level == 0 ? " · 等一会儿再查井水" : " · 已湿润");
                }
                if (!block.isOf(Blocks.WHEAT)) yield "";
                int age = block.get(AGE_7);
                int light = mc.world.getLightLevel(LightType.BLOCK, pos);
                yield (age == 7 ? "小麦成熟，可收割补种" : "小麦生长 " + age + "/7")
                        + " · 方块光 " + light + (light < 9 ? "，夜间补光" : "");
            }
            case "windmill" -> block.isOf(Blocks.BARREL) ? "打开木桶可查看空余格数" : "";
            case "boathouse" -> block.isOf(Blocks.SPRUCE_FENCE) ? "护栏靠外，内侧通道要连到岸上" : "";
            case "library" -> block.isOf(Blocks.ENCHANTING_TABLE) ? "放一本普通书核对第三栏等级"
                    : block.isOf(Blocks.CHISELED_BOOKSHELF) ? "雕纹书架不加附魔强度，请用普通书架" : "";
            case "lighthouse" -> block.isOf(Blocks.LADDER)
                    ? "梯面朝" + Blueprint.Face.parse(block.get(HORIZONTAL_FACING).asString()).text + " · 梯顶从两侧离开" : "";
            default -> "";
        };
    }

    static String enchanting(EnchantmentScreenHandler table) {
        if (table.getSlot(0).getStack().isEmpty()) return "放入一本普通书，查看第三栏的等级要求";
        int level = table.enchantmentPower[2];
        if (level <= 0) return "等候选项刷新，或换一本未附魔的普通书";
        return "第三栏要求 " + level + " 级 · " + (level == 30
                ? "达到目标，取回物品即可" : "核对 15 个普通书架和一格空气");
    }

    static String storage(GenericContainerScreenHandler container) {
        if (container.getRows() != 3) return "";
        int free = 0;
        for (int i = 0; i < 27; i++) if (!container.getSlot(i).hasStack()) free++;
        return "当前容器 · " + free + " / 27 格空闲" + (free == 0 ? " · 同类物品也许还能叠放" : "");
    }
}
