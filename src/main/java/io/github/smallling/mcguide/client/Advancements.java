package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.guide.Profile;
import io.github.smallling.mcguide.guide.Profile.Mark;
import io.github.smallling.mcguide.mixin.AdvancementAccess;
import net.minecraft.client.network.ClientAdvancementManager;
import net.minecraft.util.Identifier;

import java.util.Map;

final class Advancements {
    private Advancements() {}

    private static final Map<Identifier, Mark> TRACKED = Map.of(
            Identifier.ofVanilla("story/upgrade_tools"), Mark.STONE_TOOLS,
            Identifier.ofVanilla("story/iron_tools"), Mark.IRON_TOOLS,
            Identifier.ofVanilla("story/enter_the_nether"), Mark.NETHER,
            Identifier.ofVanilla("story/enchant_item"), Mark.ENCHANTED,
            Identifier.ofVanilla("nether/find_fortress"), Mark.FORTRESS,
            Identifier.ofVanilla("story/follow_ender_eye"), Mark.STRONGHOLD,
            Identifier.ofVanilla("story/enter_the_end"), Mark.END,
            Identifier.ofVanilla("end/kill_dragon"), Mark.DRAGON,
            Identifier.ofVanilla("adventure/trade"), Mark.TRADED);

    static void observe(ClientAdvancementManager manager, Profile profile) {
        var progress = ((AdvancementAccess)manager).mcguide$getProgress();
        TRACKED.forEach((id, milestone) -> {
            if (profile.knows(milestone)) return;
            var entry = manager.get(id);
            if (entry != null) {
                var status = progress.get(entry);
                if (status != null && status.isDone()) profile.mark(milestone);
            }
        });
    }
}
