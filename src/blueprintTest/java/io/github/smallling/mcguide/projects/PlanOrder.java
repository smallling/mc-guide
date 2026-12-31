package io.github.smallling.mcguide.projects;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.ComparatorMode;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

import static net.minecraft.util.math.Direction.*;

/** Isolated placement test. Test poses and inventory are supplied, no pathfinding is implied. */
public final class PlanOrder implements Consumer<MinecraftClient> {
    private static final double[] AIMS = {0, -.39, .39};
    private final List<BuildPlan> plans = new ArrayList<>();
    private final boolean routesOnly = Boolean.getBoolean("mcguide.routeorder");
    private final boolean homesOnly = Boolean.getBoolean("mcguide.homeorder");
    private final List<BlockPos> offsets = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private volatile MinecraftServer server;
    private volatile boolean finished;
    private boolean reported;
    private PlayerEntity player;
    private ServerWorld world;
    private int height = 10;
    private int run, placed, sources, tilled;
    private int step, before, pause, wetRuns, checkedSources;

    public PlanOrder() {
        for (var project : Project.load()) {
            if (routesOnly && !project.transport() && !project.village()) continue;
            if (homesOnly && !project.home()) continue;
            plans.add(BuildPlan.create(project, false));
            if (project.id().equals("natural")) plans.add(BuildPlan.create(project, true));
        }
        if (plans.size() != (routesOnly ? 12 : homesOnly ? 6 : 36)) throw new AssertionError("Unexpected plan count");
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++)
            for (int y = -2; y <= 3; y++) offsets.add(new BlockPos(x, y, z));
        offsets.sort(Comparator.comparingDouble(p -> p.getSquaredDistance(BlockPos.ORIGIN)));
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
    }

    @Override public void accept(MinecraftClient mc) {
        if (server == null) server = mc.getServer();
        if (!finished || reported) return;
        reported = true;
        if (!errors.isEmpty()) throw new AssertionError("Placement trials " + errors);
        if (routesOnly) {
            if (run != 48 || placed != 9864 || wetRuns != 0 || sources != 0 || tilled != 0)
                throw new AssertionError("Review route coverage " + run + "/" + placed);
            System.out.println("MCGUIDE ROUTE ORDER PASS builds=" + run + " placements=" + placed);
            mc.scheduleStop();
            return;
        }
        if (homesOnly) {
            if (run!=24 || placed!=10856 || wetRuns!=4 || sources!=4 || checkedSources!=4 || tilled!=96)
                throw new AssertionError("Review home coverage " + run + "/" + placed + "/" + sources + "/" + tilled);
            System.out.println("MCGUIDE HOMEORDER PASS builds=" + run + " placements=" + placed
                    + " sources=" + sources + " tilled=" + tilled);
            mc.scheduleStop();
            return;
        }
        if (wetRuns != 24 || checkedSources != 264)
            throw new AssertionError("Fluid coverage " + wetRuns + "/" + checkedSources);
        if (run != 144 || placed != 53108 || sources != 264 || tilled != 112)
            throw new AssertionError("Review placement coverage " + run + "/" + placed + "/" + sources + "/" + tilled);
        System.out.println("MCGUIDE ORDER FLUID PASS builds=" + wetRuns + " sources=" + checkedSources);
        System.out.println("MCGUIDE ORDER PASS builds=" + run + " placements=" + placed
                + " sources=" + sources + " tilled=" + tilled);
        mc.scheduleStop();
    }

    private void tick(MinecraftServer current) {
        if (server != current || finished) return;
        try {
            if (player == null) {
                if (current.getPlayerManager().getPlayerList().isEmpty()) return;
                world = current.getOverworld();
                // Use a separate survival actor so placing hundreds of signs never opens the viewer's editor.
                var profile = current.getPlayerManager().getPlayerList().getFirst().getGameProfile();
                player = new PlayerEntity(world, BlockPos.ORIGIN, 0, profile) {
                    @Override public boolean isCreative() { return false; }
                    @Override public boolean isSpectator() { return false; }
                };
            }
            int turn = run % 4;
            var plan = plans.get(run / 4);
            // Rotate the origin with the plan to keep the four builds in separate quadrants.
            // Use a second ring for the new routes so neither tower reaches the build limit.
            if (run == 72) height = 10;
            int radius = routesOnly || run >= 72 ? 36 : 12;
            var origin = SiteReader.block(new Blueprint.Pos(radius, height - plan.min().y(), -radius).turn(turn));
            if (pause > 0) {
                pause--;
                return;
            }
            if (step == 0) {
                before = placed;
                prepare(plan, origin, turn);
            }
            if (!build(plan, origin, turn)) return;
            step = 0;
            System.out.println("MCGUIDE ORDER BUILD " + plan.id()
                    + (plan.id().equals("natural") && plan.min().y() < 0 ? "_xp" : "") + " rotation=" + turn
                    + " steps=" + plan.length() + " placements=" + (placed - before));
            if (turn == 3) height += plan.max().y() - plan.min().y() + 6;
            if (++run == plans.size() * 4) finished = true;
        } catch (RuntimeException | AssertionError failure) {
            errors.add(failure.toString());
            failure.printStackTrace();
            finished = true;
        }
    }

    private void prepare(BuildPlan plan, BlockPos origin, int turn) {
        if (plan.id().equals("spawner")) world.setBlockState(origin, Blocks.SPAWNER.getDefaultState());
        for (var c : plan.steps()) {
            if (plan.min().y() < 0 && !c.how(turn).startsWith("点下方地基")) continue;
            var p = origin.add(SiteReader.block(c.at().turn(turn)));
            world.setBlockState(new BlockPos(p.getX(), origin.getY() - 1, p.getZ()), Blocks.STONE.getDefaultState());
        }
    }

    private boolean build(BuildPlan plan, BlockPos origin, int turn) {
        while (step < plan.length()) {
            var c = plan.at(step++);
            var p = origin.add(SiteReader.block(c.at().turn(turn)));
            if (!place(c, p, turn)) {
                String problem = plan.id() + "/" + turn + " #" + step + " " + c.at() + " " + c.title(turn)
                        + " " + c.how(turn) + " at " + world.getBlockState(p);
                System.out.println("ORDER FAILED " + problem);
                errors.add(problem);
                return true;
            }
            // Let the previous source spread before attempting the next bucket.
            if (c.tile() == Tile.LAVA || c.tile() == Tile.WATER) {
                pause = c.tile() == Tile.LAVA ? 31 : 7;
                return false;
            }
        }
        boolean wet = plan.steps().stream().anyMatch(c -> c.tile() == Tile.LAVA || c.tile() == Tile.WATER);
        if (wet && step == plan.length()) {
            step++;
            pause = 48;
            return false;
        }
        if (wet) checkFluids(plan, origin, turn);
        return true;
    }

    private void checkFluids(BuildPlan plan, BlockPos origin, int turn) {
        int flowing = 0, count = 0;
        for (var c : plan.steps()) {
            if (c.tile() != Tile.WATER && c.tile() != Tile.LAVA) continue;
            var p = origin.add(SiteReader.block(c.at().turn(turn)));
            if (!matches(c, p, turn, world.getBlockState(p)))
                throw new AssertionError("Lost source " + plan.id() + "/" + turn + " at " + c.at());
            count++;
        }
        var a = origin.add(SiteReader.block(plan.min().turn(turn)));
        var b = origin.add(SiteReader.block(plan.max().turn(turn)));
        var box = new Box(Vec3d.of(a), Vec3d.of(b)).expand(.5);
        for (var p : BlockPos.iterate(BlockPos.ofFloored(box.minX, box.minY, box.minZ),
                BlockPos.ofFloored(box.maxX + 1, box.maxY + 1, box.maxZ + 1))) {
            var liquid = world.getFluidState(p);
            if (liquid.isEmpty()) continue;
            if (!box.contains(Vec3d.of(p))) throw new AssertionError("Leak " + plan.id() + "/" + turn + " at " + p);
            if (!liquid.isStill()) flowing++;
        }
        if (count >= 9 && flowing < 54)
            throw new AssertionError("Dry floor " + plan.id() + "/" + turn + " flowing=" + flowing);
        wetRuns++;
        checkedSources += count;
        System.out.println("MCGUIDE ORDER FLUID " + plan.id() + " rotation=" + turn
                + " sources=" + count + " flowing=" + flowing);
    }

    private boolean place(BuildPlan.Cell c, BlockPos p, int turn) {
        switch (c.tile()) {
            case CHECK -> { return true; }
            case AIR -> { world.removeBlock(p, false); return world.getBlockState(p).isAir(); }
            case WATER, LAVA, FARMLAND -> {
                var tool = switch (c.tile()) {
                    case WATER -> Items.WATER_BUCKET;
                    case LAVA -> Items.LAVA_BUCKET;
                    default -> Items.IRON_HOE;
                };
                var stack = new ItemStack(tool);
                player.setStackInHand(Hand.MAIN_HAND, stack);
                return tryClick(c, p, turn, DOWN, stack, false);
            }
            case HEAD, DOOR_TOP, WOOD_TOP -> { return matches(c, p, turn, world.getBlockState(p)); }
            default -> { }
        }
        String hint = c.how(turn);
        Direction support = support(c, turn, hint);
        boolean temporary = hint.startsWith("若悬空") || hint.contains("侧相邻格临时垫块");
        if (temporary) {
            var q = p.offset(support);
            if (!world.isAir(q)) temporary = false;
            else if (!world.setBlockState(q, Blocks.STONE.getDefaultState())) return false;
        }
        var block = Registries.BLOCK.get(Identifier.ofVanilla(c.tile().block));
        var stack = new ItemStack(switch (c.tile()) {
            case WIRE -> Items.REDSTONE;
            case WHEAT -> Items.WHEAT_SEEDS;
            default -> block.asItem();
        });
        player.setStackInHand(Hand.MAIN_HAND, stack);
        if (support != null) return tryClick(c, p, turn, support, stack, temporary);
        for (var side : Direction.values())
            if (tryClick(c, p, turn, side, stack, false)) return true;
        return false;
    }

    private Direction support(BuildPlan.Cell c, int turn, String hint) {
        var face = c.direction(turn);
        return switch (c.tile()) {
            case HOPPER -> Direction.valueOf(face.name());
            case TRAPDOOR -> hint.startsWith("从顶上点")
                    ? Direction.valueOf(Blueprint.Face.NORTH.turn(turn).name()) : UP;
            case BUTTON, SIGN, FIRE, LADDER -> Direction.valueOf(face.name()).getOpposite();
            case PENDANT -> UP;
            case STONE, WALL, GLASS, TINTED, DIRT, CHEST, OBSIDIAN, BLUE_ICE, GLOWSTONE,
                    OAK, FIR, PALE, BEAM, COBBLE, MASONRY, BRICK, SHALE, TEAL, IVORY, OXIDE, SAIL,
                    STRIPE, BOOKS, LEAVES, ROOF, EAVE, STOOP, RIDGE, CAP -> {
                if (hint.startsWith("点上方")) yield UP;
                if (hint.startsWith("点下方") || hint.startsWith("潜行点下方") || hint.startsWith("若悬空")) yield DOWN;
                for (var side : Direction.Type.HORIZONTAL) {
                    String where = Blueprint.Face.valueOf(side.name()).text + "侧";
                    if (hint.startsWith("点" + where) || hint.startsWith("潜行点" + where) || hint.startsWith("在" + where))
                        yield side;
                }
                throw new AssertionError(hint);
            }
            case TOP_SLAB -> Direction.valueOf(Blueprint.Face.WEST.turn(turn).name());
            // A power block can also be attached to the piston face on the clock.
            case POWER -> null;
            default -> DOWN;
        };
    }

    private boolean matches(BuildPlan.Cell c, BlockPos p, int turn, BlockState state) {
        return BuildProbe.compare(world, p, state, c, turn).state() == BuildProbe.State.FIT;
    }

    private static BlockState adjusted(Tile tile, BlockState state) {
        return switch (tile) {
            case SUBTRACT -> state.with(Properties.COMPARATOR_MODE, ComparatorMode.SUBTRACT);
            case DELAY -> state.with(Properties.DELAY, 4);
            case DAY -> state.with(Properties.INVERTED, true);
            default -> state;
        };
    }

    private static Vec3d aim(Vec3d face, Direction side, double a, double b) {
        return switch (side.getAxis()) {
            case X -> face.add(0, b, a);
            case Y -> face.add(a, 0, b);
            case Z -> face.add(a, b, 0);
        };
    }

    private boolean tryClick(BuildPlan.Cell c, BlockPos p, int turn, Direction side,
                             ItemStack stack, boolean temporary) {
        var q = c.tile() == Tile.FARMLAND ? p : p.offset(side);
        if (world.getBlockState(q).isAir()) return false;
        var cellBox = new Box(p);
        var normal = Vec3d.of(side.getVector());
        var face = Vec3d.ofCenter(q).subtract(normal.multiply(.499));
        // Aim at the actual top of low components, e.g. the comparator under the clock pistons.
        var shape = world.getBlockState(q).getOutlineShape(world, q);
        if (side == DOWN && !shape.isEmpty()) face = face.add(0, shape.getMax(Direction.Axis.Y) - 1, 0);
        var block = Registries.BLOCK.get(Identifier.ofVanilla(c.tile().block));
        // At the clock, stand on the future lever pads and sneak to avoid toggling the comparator.
        boolean clock = c.tile() == Tile.STICKY && world.getBlockState(q).isOf(Blocks.COMPARATOR);
        var poses = clock ? List.of(SiteReader.block(new Blueprint.Pos(c.at().x() == 1 ? 2 : -2, -1, -1).turn(turn)))
                : offsets;
        player.setSneaking(clock);
        player.setPose(clock ? EntityPose.CROUCHING : EntityPose.STANDING);
        for (var offset : poses) {
            player.setPosition(Vec3d.ofBottomCenter(p.add(offset)));
            if (player.getBoundingBox().intersects(cellBox) || !world.isSpaceEmpty(player)
                    || world.containsFluid(player.getBoundingBox())) continue;
            if (clock && !world.getBlockState(player.getBlockPos().down()).isOf(Blocks.STONE)) continue;
            if (c.tile() == Tile.LAVA && offset.getY() < 1) continue;
            if (c.tile() == Tile.TRAPDOOR && side != UP && offset.getY() < 2) continue;
            var eye = player.getEyePos();
            if (eye.subtract(face).dotProduct(normal) >= 0) continue;
            for (double a : AIMS) for (double b : AIMS) {
                var delta = aim(face, side, a, b).subtract(eye);
                var hit = world.raycast(new RaycastContext(eye, eye.add(delta.normalize().multiply(4.5)),
                        RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
                if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(q)
                        || hit.getSide() != side.getOpposite()) continue;
                player.setYaw((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
                player.setHeadYaw(player.getYaw());
                player.setPitch((float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalLength())));
                if (c.tile() == Tile.FARMLAND) {
                    if (!stack.useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND, hit)).isAccepted())
                        return false;
                    tilled++;
                    return matches(c, p, turn, world.getBlockState(p));
                }
                if (c.tile() == Tile.WATER || c.tile() == Tile.LAVA) {
                    if (!stack.use(world, player, Hand.MAIN_HAND).getResult().isAccepted()) return false;
                    sources++;
                    return matches(c, p, turn, world.getBlockState(p));
                }
                var ctx = new ItemPlacementContext(player, Hand.MAIN_HAND, stack, hit);
                if (!ctx.getBlockPos().equals(p) || !ctx.canPlace()) continue;
                var state = block.getPlacementState(ctx);
                // Rail connections and power are computed after the item is placed, not in the preview state.
                if (state == null) continue;
                if (c.tile().track()) {
                    if (c.tile() != Tile.JUNCTION && player.getHorizontalFacing().getAxis()
                            != Direction.valueOf(c.direction(turn).name()).getAxis()) continue;
                } else if (!matches(c, p, turn, adjusted(c.tile(), state))) continue;
                if (!(stack.getItem() instanceof BlockItem item) || !item.place(ctx).isAccepted()) continue;
                if (clock) System.out.println("MCGUIDE ORDER CLOCK rotation=" + turn
                        + " base=" + (c.at().x() == 1 ? 3 : 2) + " eye=" + (eye.y - player.getY())
                        + " hit=" + hit.getPos().subtract(Vec3d.of(q)));
                placed++;
                if (temporary) world.removeBlock(q, false);
                var actual = world.getBlockState(p);
                if (actual.isOf(block) && adjusted(c.tile(), actual) != actual)
                    world.setBlockState(p, adjusted(c.tile(), actual));
                return matches(c, p, turn, world.getBlockState(p));
            }
        }
        return false;
    }
}
