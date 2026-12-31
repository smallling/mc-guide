package io.github.smallling.mcguide.projects;

import net.minecraft.block.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.DoorHinge;
import net.minecraft.block.enums.SlabType;

import static net.minecraft.state.property.Properties.*;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.List;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.WorkshopBlocks.*;
import static io.github.smallling.mcguide.projects.WorkshopPlan.Task;

/** Advice only. No input automation. All spatial suggestions must be checked again
 * after terrain changes. A face and foundation are only suggested from visible terrain. */
record PlacementCoach(BlockPos foot, BlockPos mount, Direction side, List<Pos> supports,
                      String hint, String danger) {
    static final PlacementCoach NONE=new PlacementCoach(null,null,null,List.of(),"","");
    private static final Direction[] FACES={Direction.UP,Direction.NORTH,Direction.SOUTH,
            Direction.EAST,Direction.WEST,Direction.DOWN};

    static Pos pos(BlockPos p) { return new Pos(p.getX(),p.getY(),p.getZ()); }
    static Vec3d surface(BlockPos block,Direction dir) {
        return Vec3d.ofCenter(block).add(Vec3d.of(dir.getVector()).multiply(.499));
    }

    static Vec3d aim(BlockPos block,Direction side,BlockState wanted) {
        var center=surface(block,side);
        if(wanted.getBlock() instanceof DoorBlock) {
            Direction hand=facing(wanted).rotateYClockwise();
            return center.add(Vec3d.of(hand.getVector()).multiply(wanted.get(DOOR_HINGE)==DoorHinge.RIGHT?.3:-.3));
        }
        if(side.getAxis().isHorizontal()) {
            if(wanted.contains(BLOCK_HALF)) return center.add(0,wanted.get(BLOCK_HALF)==BlockHalf.TOP?.24:-.24,0);
            if(wanted.contains(SLAB_TYPE)) return center.add(0,wanted.get(SLAB_TYPE)==SlabType.TOP?.24:-.24,0);
        }
        return center;
    }

    private static boolean trace(MinecraftClient mc,Vec3d eye,BlockPos target,Direction face) {
        return trace(mc,eye,target,face,face==null?Vec3d.ofCenter(target):surface(target,face));
    }
    private static boolean trace(MinecraftClient mc,Vec3d eye,BlockPos target,Direction face,Vec3d to) {
        if(!mc.world.isChunkLoaded(target)) return false;
        var hit=mc.world.raycast(new RaycastContext(eye,to,RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.ANY,mc.player));
        if(face==null && hit.getType()==HitResult.Type.MISS) return true;
        return hit.getType()==HitResult.Type.BLOCK && hit.getBlockPos().equals(target)
                && (face==null || hit.getSide()==face);
    }
    private static boolean visible(MinecraftClient mc,BlockPos p) {
        var eye=mc.player.getEyePos();
        return eye.squaredDistanceTo(Vec3d.ofCenter(p))<=100 && trace(mc,eye,p,null);
    }
    private static boolean sturdy(MinecraftClient mc,BlockPos p,Direction dir) {
        if(!mc.world.isChunkLoaded(p)) return false;
        var s=mc.world.getBlockState(p);
        return !s.isReplaceable() && s.getFluidState().isEmpty() &&
                (s.isSideSolidFullSquare(mc.world,p,dir) || s.hasBlockEntity() || s.isOf(Blocks.HOPPER));
    }

    static PlacementCoach advise(MinecraftClient mc,Task task,Pos actual,BuildProbe.Reading status) {
        if (task.check() || !status.outlined() || status.state()==BuildProbe.State.PENDING) return NONE;
        var p=SiteReader.block(actual);
        var wanted=task.state();
        var eye=mc.player.getEyePos();
        String risk=risks(mc,p,wanted);
        if (task.air() || task.automatic() || status.state()!=BuildProbe.State.EMPTY)
            return new PlacementCoach(null,null,null,List.of(),"",risk);
        if(wanted.isOf(Blocks.LILY_PAD))
            return new PlacementCoach(null,null,null,List.of(),"直接点水源顶面，不垫方块",risk);
        Direction side=null;
        BlockPos mount=null;
        double best=Double.MAX_VALUE;
        BlockPos foot=null;
        for(Direction face:FACES) {
            if (!WorkshopProbe.acceptsFace(wanted,face)) continue;
            var q=p.offset(face.getOpposite());
            if (!visible(mc,q) || !sturdy(mc,q,face)) continue;
            var target=aim(q,face,wanted);
            double score=eye.squaredDistanceTo(target)+(face==Direction.UP?0:2);
            if (trace(mc,eye,q,face,target)) score-=40;
            if(score<best) { best=score; side=face; mount=q; }
        }
        String hint=task.original()!=null?task.original().placement(0):"";
        if(hint.isEmpty()) hint=WorkshopProbe.placement(wanted);
        List<Pos> support=List.of();
        if (mount!=null) {
            foot=findFoot(mc,p,mount,side,wanted);
            hint="点"+face(side)+"面 · "+hint;
            if(foot==null && best>0) hint="换角度露出"+face(side)+"面 · "+hint;
        } else {
            for(Direction candidate:FACES) {
                if(!WorkshopProbe.acceptsFace(wanted,candidate)) continue;
                var under=p.offset(candidate.getOpposite());
                support=column(mc,under,p);
                if(!support.isEmpty()) break;
            }
            if (!support.isEmpty()) hint="先从下往上垫 "+support.size()+" 格 · 完工倒序拆";
            else hint="未见合适支点，先绕到侧面 · "+hint;
        }
        return new PlacementCoach(foot,mount,side,support,hint,risk);
    }

    private static BlockPos findFoot(MinecraftClient mc,BlockPos p,BlockPos mount,Direction face,BlockState wanted) {
        Direction preferred=WorkshopProbe.standSide(wanted);
        boolean vertical=preferred!=null && preferred.getAxis().isVertical();
        boolean pitch=wanted.isOf(Blocks.OBSERVER) || wanted.getBlock() instanceof PistonBlock
                || wanted.getBlock() instanceof DispenserBlock || wanted.isOf(Blocks.CRAFTER) || wanted.isOf(Blocks.BARREL);
        double best=Double.MAX_VALUE;
        BlockPos selected=null;
        double reach=mc.player.getBlockInteractionRange()-.1;
        var point=aim(mount,face,wanted);
        // Bound the search to the cardinal approaches to this one requested block.
        for(Direction d:Direction.Type.HORIZONTAL) {
            if(preferred!=null && preferred.getAxis().isHorizontal() && preferred!=d) continue;
            for (int range=vertical?1:2;range<=3;range++) for(int dy=vertical?2:1;dy>=(vertical?-4:-2);dy--) {
                var foot=p.offset(d,range).up(dy);
                var eye=Vec3d.ofBottomCenter(foot).add(0,1.62,0);
                if(eye.squaredDistanceTo(point)>reach*reach) continue;
                if(pitch) {
                    var look=point.subtract(eye);
                    if(Direction.getFacing(look.x,look.y,look.z)!=preferred.getOpposite()) continue;
                }
                if(!trace(mc,mc.player.getEyePos(),foot.down(),Direction.UP)) continue;
                if(!sturdy(mc,foot.down(),Direction.UP)) continue;
                var base=mc.world.getBlockState(foot.down());
                if (base.isOf(Blocks.MAGMA_BLOCK) || base.getBlock() instanceof CampfireBlock
                        || base.isOf(Blocks.CACTUS) || base.isOf(Blocks.POWDER_SNOW)) continue;
                if(!mc.world.getBlockState(foot).isAir() || !mc.world.getBlockState(foot.up()).isAir()) continue;
                if(!trace(mc,eye,mount,face,point)) continue;
                double score=mc.player.getPos().squaredDistanceTo(Vec3d.ofBottomCenter(foot));
                if(score<best) { best=score; selected=foot; }
            }
        }
        return selected;
    }

    private static List<Pos> column(MinecraftClient mc,BlockPos top,BlockPos target) {
        var blocks=new ArrayList<Pos>();
        for(int i=0;i<=5;i++) {
            var p=top.down(i);
            if (p.equals(target) || !visible(mc,p) || mc.player.getBoundingBox().intersects(new Box(p))) return List.of();
            if (sturdy(mc,p,Direction.UP)) {
                if(!trace(mc,mc.player.getEyePos(),p,Direction.UP)) return List.of();
                return List.copyOf(blocks.reversed());
            }
            if (!mc.world.getBlockState(p).isAir()) return List.of();
            blocks.add(pos(p));
        }
        return List.of();
    }

    private static String risks(MinecraftClient mc,BlockPos target,BlockState expected) {
        if(expected.isOf(Blocks.LAVA)) return "隔离熔岩 · 先封边、备空桶并留退路";
        if (expected.isAir() && target.equals(mc.player.getBlockPos().down())) return "不要挖脚下方块 · 先移到侧面";
        if (!expected.isAir() && mc.player.getBoundingBox().intersects(new Box(target))) return "退出目标格，避免卡住或窒息";
        if(expected.isOf(Blocks.WATER) && mc.world.getDimension().ultrawarm()) return "此维度无法直接放置水源";
        if (expected.isOf(Blocks.TNT) || expected.isOf(Blocks.RESPAWN_ANCHOR)
                || expected.isOf(Blocks.REDSTONE_BLOCK)) return "可能触发设备 · 先断电并清场";
        if (expected.getBlock() instanceof BedBlock && !mc.world.getDimension().bedWorks()) return "此维度使用床会爆炸";
        for(Direction d:FACES) {
            var q=target.offset(d);
            if (!visible(mc,q)) continue;
            var s=mc.world.getBlockState(q);
            if (s.getFluidState().isIn(FluidTags.LAVA)) return "附近有熔岩 · 先退开并封堵";
            if ((circuit(expected) || expected.isAir()) && s.emitsRedstonePower()
                    && (s.getWeakRedstonePower(mc.world,q,d)>0 || s.getStrongRedstonePower(mc.world,q,d)>0))
                return "邻格有电 · 断电后再接线";
        }
        if (mc.player.fallDistance>2 || target.getY()-mc.player.getY()>3.2) return "高处施工 · 先搭护栏与脚手架";
        var ledge=mc.player.getBlockPos().offset(mc.player.getHorizontalFacing()).down();
        if (visible(mc,ledge) && mc.world.getBlockState(ledge).isAir()
                && mc.world.getBlockState(ledge.down()).isAir() && mc.world.getBlockState(ledge.down(2)).isAir())
            return "前方可能有落差 · 潜行并确认落脚面";
        return "";
    }
}
