package io.github.smallling.mcguide.projects;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.mob.ZombieVillagerEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.screen.MerchantScreenHandler;
import net.minecraft.state.property.Properties;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.VillagerProfession;
import net.minecraft.village.VillagerType;
import net.minecraft.world.Difficulty;

/** Read only what the player is pointing at, or the offers sent for the currently open merchant. */
final class RouteReader {
    private RouteReader() {}

    static String focus(MinecraftClient mc, Project project) {
        if (project.village() && mc.crosshairTarget instanceof EntityHitResult hit && mc.player.canSee(hit.getEntity())) {
            if (hit.getEntity() instanceof ZombieVillagerEntity zombie) {
                if (zombie.isConverting()) return "救治中 · 封好门，远离普通僵尸";
                return zombie.isBaby() ? "幼年僵尸村民 · 本舱按成年人设计" : "僵尸村民 · 先隔离，再虚弱和普通金苹果";
            }
            if (hit.getEntity() instanceof VillagerEntity villager) {
                if (villager.isBaby()) return "幼年村民 · 等长大再分配职业";
                if (project.clinic() && mc.world.getDifficulty() != Difficulty.HARD)
                    return mc.world.getDifficulty() == Difficulty.NORMAL ? "普通转化有一半死亡风险 · 请勿尝试"
                            : "此难度不能安全转化 · 请勿尝试";
                if (villager.hasVehicle()) return "村民还在乘坐载具 · 到站先隔离再下车";
                var data = villager.getVillagerData();
                if (data.getProfession() == VillagerProfession.NITWIT) return "傻子村民 · 不能就业";
                if (data.getProfession() == VillagerProfession.NONE) return "无业成年人 · 白天一次放一块工位";
                var profession = Registries.VILLAGER_PROFESSION.getId(data.getProfession());
                for (var job : TradeGuide.JOBS) {
                    if (profession.getNamespace().equals("minecraft") && job.id().equals(profession.getPath())) {
                        String type = data.getType() == VillagerType.SWAMP ? "沼泽型" : "";
                        return type + job.name() + " " + data.getLevel() + " 级 · 工位用" + job.station();
                    }
                }
            }
        }
        if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !mc.world.isChunkLoaded(hit.getBlockPos())) return "";
        var state = mc.world.getBlockState(hit.getBlockPos());
        if (project.village()) {
            var job = BuildProbe.job(state);
            if (job != null) return job.station() + " · " + job.name() + "工位，另查本人认领";
        }
        if (project.transport() || project.id().equals("villager_transport")) {
            if (state.isOf(Blocks.RAIL) || state.isOf(Blocks.POWERED_RAIL) || state.isOf(Blocks.DETECTOR_RAIL)
                    || state.isOf(Blocks.ACTIVATOR_RAIL)) {
                String shape = BuildProbe.railName(BuildProbe.shape(state));
                if (state.isOf(Blocks.ACTIVATOR_RAIL)) return "激活铁轨 · 不能替代动力或探测铁轨";
                if (state.isOf(Blocks.RAIL)) return "普通铁轨 · " + shape;
                String name = state.isOf(Blocks.POWERED_RAIL) ? "动力铁轨" : "探测铁轨";
                return name + " · " + shape + (state.get(Properties.POWERED) ? " · 已通电" : " · 未通电");
            }
            if (state.isOf(Blocks.CRYING_OBSIDIAN)) return "哭泣的黑曜石不能用作地狱门框";
            if (state.isOf(Blocks.BLUE_ICE)) return "蓝冰 · 三宽连铺，换向前先收船";
            if (state.isOf(Blocks.LEVER)) return state.get(Properties.POWERED) ? "拉杆已通电 · 看弯轨出口" : "拉杆已断电 · 看弯轨出口";
            return SiteReader.focus(mc);
        }
        return "";
    }

    static boolean mending(ItemStack item) {
        if (!item.isOf(Items.ENCHANTED_BOOK)) return false;
        var stored = item.get(DataComponentTypes.STORED_ENCHANTMENTS);
        return stored != null && stored.getEnchantments().stream().anyMatch(key -> key.matchesKey(Enchantments.MENDING));
    }

    private static String item(ItemStack item) {
        String name = item.isOf(Items.EMERALD) ? "绿宝石" : item.isOf(Items.BOOK) ? "书" : item.getName().getString();
        return item.getCount() + " " + name;
    }

    static String quote(TradeOffer offer) {
        String price = item(offer.getDisplayedFirstBuyItem());
        var second = offer.getDisplayedSecondBuyItem();
        if (!second.isEmpty()) price += " + " + item(second);
        String goods = mending(offer.getSellItem()) ? "经验修补" : item(offer.getSellItem());
        return price + " → " + goods + (offer.isDisabled() ? " · 已售罄" :
                " · 剩 " + Math.max(0, offer.getMaxUses() - offer.getUses()) + " 次");
    }

    static String offers(MerchantScreenHandler merchant) {
        var list = merchant.getRecipes();
        if (!merchant.isLeveled() || list.isEmpty()) return "";
        TradeOffer book = null, emerald = null;
        int sold = 0;
        for (var trade : list) {
            if (trade.isDisabled()) sold++;
            if (mending(trade.getSellItem()) && (book == null || book.isDisabled())) book = trade;
            if (trade.getSellItem().isOf(Items.EMERALD) && (emerald == null || emerald.isDisabled())) emerald = trade;
        }
        var example = book != null ? book : emerald != null ? emerald : list.getFirst();
        String status = sold > 0 ? sold + " 项售罄" :
                merchant.getExperience() == 0 && merchant.getLevelProgress() == 1 ? "首单锁定" : list.size() + " 项";
        return status + "   ·   " + quote(example);
    }
}
