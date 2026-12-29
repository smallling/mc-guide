package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.projects.Blueprint.Pos;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Memory only. Count distinct adults seen asleep in the selected group over the last game day. */
final class SleepLog {
    private final Map<UUID, Long> seen = new LinkedHashMap<>();
    private Pos site;
    private long last;

    int sample(Pos anchor, long time, UUID seenSleeping) {
        if (time < last || anchor == null || !anchor.equals(site)) seen.clear();
        last = time;
        site = anchor;
        seen.values().removeIf(t -> time - t >= 24_000L);
        if (site != null && seenSleeping != null) {
            seen.put(seenSleeping, time);
            if (seen.size() > 32) seen.remove(seen.keySet().iterator().next());
        }
        return seen.size();
    }

    static String status(int count, int target) {
        if (count >= target) return "见到 " + count + " 人躺下过，复核后确认";
        return "见到 " + count + " 人躺下过，另 " + (target - count) + " 人未确认";
    }
}
