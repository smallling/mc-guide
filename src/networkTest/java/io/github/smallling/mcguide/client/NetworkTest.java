package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.netfixture.PlayChannel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.util.ReferenceCountUtil;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.tutorial.TutorialStep;
import net.minecraft.network.ClientConnection;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Test-only coordination uses local files, never a mod channel or a server plug-in. */
public final class NetworkTest implements ClientModInitializer {
    static final BlockPos HOME = new BlockPos(0, 85, 0);
    static final BlockPos CHEST = HOME.south(2);
    // The host stands four blocks west. Leave the guest's entire sight line clear.
    static final BlockPos BRAKE = HOME.east(4);
    static final BlockPos DEATH_PAD = HOME.east(32);
    static final BlockPos OTHER = HOME.west(2);
    static final BlockPos LEFT = HOME.north(2);
    static final BlockPos RIGHT = LEFT.east();
    static final String HOST = "GuideHost", GUEST = "GuideGuest";
    static final int VISITS = 3;

    // Marker positions and standing points for the field page. No production or spawning is inferred.
    static Vec3d station(String name) {
        return switch (name) {
            case "tower-end" -> new Vec3d(15.5, 85, .5);
            case "tower-exit" -> new Vec3d(7.5, 76, 3.5);
            case "tower-limit" -> new Vec3d(-23.5, 85, .5);
            case "tower-edge" -> new Vec3d(-23.51, 85, .5);
            case "tower-near" -> new Vec3d(-25.5, 85, .5);
            case "tower-far" -> new Vec3d(-33.5, 85, .5);
            case "tower-reverse" -> new Vec3d(46.5, 85, .5);
            default -> throw new IllegalArgumentException(name);
        };
    }

    private static Path link;
    private boolean prepared;

    @Override public void onInitializeClient() {
        var loader = FabricLoader.getInstance();
        var dir = loader.getGameDir().toAbsolutePath().normalize();
        String role = System.getProperty("mcguide.loopback", "");
        boolean host = role.equals("host");
        require((host || role.equals("guest")) && dir.endsWith(role)
                && dir.getParent().getFileName().toString().startsWith("loopback-"), "Use the isolated test runner");
        link = dir.getParent().resolve("coord");
        require(Files.isDirectory(link), "Missing test coordination directory");
        boolean localGuide = Boolean.getBoolean("mcguide.hostGuide");
        require(host || !localGuide, "Only the host may request local checks");
        require(loader.isModLoaded("mcguide") == (!host || localGuide), "Unexpected MC Guide installation");
        require(!host || !loader.isModLoaded("mcguide_projects") && !loader.isModLoaded("mcguide_questions"),
                "The host must have no guide add-ons");
        Consumer<MinecraftClient> runner = host
                ? new LoopbackHost(localGuide ? new LocalGuideChecks() : null) : new RemoteChecks();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!prepared) {
                if (mc.currentScreen instanceof AccessibilityOnboardingScreen screen) {
                    screen.close();
                    return;
                }
                if (!(mc.currentScreen instanceof TitleScreen) || mc.getOverlay() != null) return;
                require(mc.getSession().getUsername().equals(host ? HOST : GUEST), "Unexpected test profile");
                mc.options.pauseOnLostFocus = false;
                mc.options.getViewDistance().setValue(3);
                mc.options.getSimulationDistance().setValue(5);
                mc.options.getMaxFps().setValue(host ? 10 : 24);
                mc.options.getGuiScale().setValue(host ? 1 : 2);
                mc.getTutorialManager().setStep(TutorialStep.NONE);
                mc.onResolutionChanged();
                prepared = true;
            }
            mc.getToastManager().clear();
            runner.accept(mc);
        });
    }

    /** Introduce fixed latency only after joining the isolated loopback world. The order is unchanged. */
    static void delayIncoming(ClientConnection connection) {
        int millis = Integer.getInteger("mcguide.latency", 0);
        if (millis == 0) return;
        require(millis > 0 && millis <= 250 && !connection.isLocal()
                && connection.getAddress() instanceof InetSocketAddress peer && peer.getAddress().isLoopbackAddress(),
                "Latency fixture only works on loopback");
        var channel = ((PlayChannel) connection).mcguideTestChannel();
        channel.pipeline().addFirst("mcguide-simulated-delay", new ChannelInboundHandlerAdapter() {
            @Override public void channelRead(ChannelHandlerContext ctx, Object data) {
                ctx.executor().schedule(() -> {
                    if (ctx.channel().isActive()) ctx.fireChannelRead(data);
                    else ReferenceCountUtil.release(data);
                }, millis, TimeUnit.MILLISECONDS);
            }

            @Override public void channelReadComplete(ChannelHandlerContext ctx) {
                ctx.executor().schedule(() -> {
                    if (ctx.channel().isActive()) ctx.fireChannelReadComplete();
                }, millis, TimeUnit.MILLISECONDS);
            }
        });
        System.out.printf("MCGUIDE NETWORK incoming delay_ms=%d%n", millis);
    }

    static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    static void write(String name, String value) {
        try {
            Path tmp = link.resolve(name + ".tmp");
            Files.writeString(tmp, value);
            Files.move(tmp, link.resolve(name));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String read(String name) {
        Path file = link.resolve(name);
        if (!Files.isRegularFile(file)) return null;
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void leave(MinecraftClient mc) {
        mc.world.disconnect();
        mc.disconnect();
        mc.setScreen(new TitleScreen());
    }
}
