package io.github.smallling.mcguide.projects;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/** User-bound one-box counter. Read only synchronised slots of a currently open screen.
 * The position, item totals and timer live in this session and are not saved. */
final class OutputWatch {
    private static final List<Item> PRODUCTS=List.of(Items.AIR,Items.IRON_INGOT,Items.IRON_BLOCK,Items.POPPY,
            Items.BONE,Items.GUNPOWDER,Items.STRING,Items.ROTTEN_FLESH,Items.ARROW,Items.SUGAR_CANE,
            Items.WHEAT,Items.WHEAT_SEEDS,Items.COOKED_BEEF,Items.GLASS,Items.STONE,Items.EMERALD);
    static final int[] TARGETS={0,60,120,240,360,480,600,900,1800,3600,9000};

    RateMeter rate=new RateMeter();
    BlockPos bound;
    private int target, filter;
    private Item custom;
    private int revision, slotCount, wait;
    private GenericContainerScreenHandler reading;
    private boolean changed, handled;
    private String capacity="";

    static boolean box(MinecraftClient mc, BlockHitResult hit) {
        if (mc.world==null || hit==null || hit.getType()!=HitResult.Type.BLOCK
                || !mc.world.isChunkLoaded(hit.getBlockPos())) return false;
        var state=mc.world.getBlockState(hit.getBlockPos());
        return state.isOf(Blocks.CHEST) || state.isOf(Blocks.TRAPPED_CHEST) || state.isOf(Blocks.BARREL);
    }
    void bind(MinecraftClient mc, BlockHitResult hit) {
        if(!box(mc,hit)) throw new IllegalArgumentException("请瞄准箱子或木桶再打开工坊");
        bound=hit.getBlockPos().toImmutable();
        reset();
    }
    void used(BlockHitResult hit) {
        wait=bound!=null && hit.getType()==HitResult.Type.BLOCK && bound.equals(hit.getBlockPos())?30:0;
    }
    void reset() {
        rate=new RateMeter();
        reading=null;
        wait=slotCount=0;
        changed=handled=false;
        capacity="";
    }
    void stop() { bound=null; reset(); }
    void nextProduct(int delta) {
        custom=null;
        filter=Math.floorMod(filter+delta,PRODUCTS.size());
        reset();
    }
    void byHand(Item product) {
        if(product==Items.AIR) throw new IllegalArgumentException("手持一份物品，再打开工坊");
        if(product!=item()) {
            custom=product;
            filter=0;
            reset();
        }
    }
    void setGoal(int value) {
        if(value<0 || value>9_999_999) throw new IllegalArgumentException("目标范围为每小时 0 至 9999999 件");
        target=value;
    }
    int goal() { return target; }
    private Item item() { return custom==null?PRODUCTS.get(filter):custom; }
    String product() { return item()==Items.AIR?"全部物品":item().getName().getString(); }

    void tick(MinecraftClient mc) {
        if(bound==null || mc.world==null || mc.player==null) return;
        boolean near=mc.world.isChunkLoaded(bound) && mc.player.getPos().squaredDistanceTo(Vec3d.ofCenter(bound))<=4096;
        long now=System.nanoTime()/1_000_000;
        if(mc.isPaused()) { rate.freeze(now); return; }
        rate.advance(now,near);
        if (wait>0) wait--;
        if (!near || mc.player.getPos().squaredDistanceTo(Vec3d.ofCenter(bound))>100
                || !(mc.currentScreen instanceof GenericContainerScreen screen)
                || mc.player.currentScreenHandler!=screen.getScreenHandler()) {
            reading=null;
            return;
        }
        var handler=screen.getScreenHandler();
        if (reading!=handler) {
            if (wait<=0) return;
            wait=0;
            reading=handler;
            revision=-1;
        }
        int slots=handler.getRows()*9;
        // Ignore the local empty screen before the server's opening contents have arrived.
        if ((slots!=27 && slots!=54) || handler.getRevision()==0 && revision<0) return;
        if (!handler.getCursorStack().isEmpty()) { handled=true; return; }
        if (slotCount!=0 && slotCount!=slots) { changed=true; return; }
        if (changed) return;
        if (handler.getRevision()==revision && rate.elapsed()-rate.sampled()<1_000 && !rate.interrupted()) return;
        revision=handler.getRevision();
        slotCount=slots;
        int n=0;
        for(int i=0;i<slots;i++) {
            var stack=handler.getSlot(i).getStack();
            if(!stack.isEmpty() && (item()==Items.AIR || stack.isOf(item()))) n+=stack.getCount();
        }
        capacity=SiteReader.storage(handler);
        rate.record(n);
    }

    String advice(String site) {
        if (bound==null) return "先瞄准输出箱或木桶，再按 J 绑定。双箱需点绑定的一侧，读取整箱。";
        if (changed) return "箱体大小改变。为免把拼箱当产出，请重新绑定。";
        if (rate.samples()==0) return "关闭菜单，右键打开绑定时瞄准的同一格箱子，等内容同步。";
        if (rate.interrupted()) return "卡顿或离开范围，已分段。再开同一箱重定基线，跳过间隔。";
        if (handled || rate.removed()>0) return "检测到取物或移动。当前为库存净变化，清空记录再测更可靠。";
        if (!capacity.isBlank()) return capacity;
        if (!rate.ready()) return "保持加载，至少 30 秒后再开原箱。建议连续测 10 分钟以上。";
        if (rate.elapsed()-rate.sampled()>10_000) return "最近一次取样已过 10 秒。再打开同一箱以更新末值。";
        if (goal()>0 && rate.rate()>=goal()) return "本次净增达到设定目标。更换时段再试，排除手动投入。";
        if (site.equals("panic") || site.equals("social") || site.equals("base:iron"))
            return "复核睡眠、滞留傀儡、收集链和旁路堵塞。切换时段复测。";
        if (site.equals("natural") || site.equals("creeper") || site.equals("base:mob"))
            return "复核挂机距离、漏光和冲水周期。多人上线可能改变怪物上限。";
        return "核对输入速率、漏斗锁与仓容。保持同一配方、时长和加载条件再测。";
    }
}
