package io.github.smallling.mcguide.projects;

import net.minecraft.client.MinecraftClient;

import java.util.function.Consumer;

/** Only the remapped smoke driver loads this class. */
public final class PlanWorkshop implements Consumer<MinecraftClient> {
    private int tick;
    private boolean reported;
    private final LessonBench bench=new LessonBench();
    @Override public void accept(MinecraftClient mc) {
        if (++tick==1) {
            DrawingChecks.run(mc);
            bench.start(mc.getServer());
        }
        if(bench.done() && !reported) {
            reported=true;
            bench.result();
            System.out.println("MCGUIDE WORKSHOP PASS");
            mc.scheduleStop();
        }
    }
}
