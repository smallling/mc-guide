package io.github.smallling.mcguide.projects;

import java.util.Locale;

/** Net growth between two synchronised reads. Never extrapolate across a paused, unloaded
 * or stale interval; never count the opening balance as production. Times are monotonic ms. */
final class RateMeter {
    static final long MIN_SAMPLE = 30_000;
    private long previous=-1, elapsed, sampled;
    private int baseline=-1, last=-1, samples, gaps;
    private long removed, added;
    private boolean interrupted;

    void freeze(long now) {
        // Integrated servers stop ticking in a pause menu. Keep the last synchronised
        // balance without charging the player for time spent reading the manual.
        previous=now;
    }

    void advance(long now, boolean available) {
        if (!available || previous>=0 && (now-previous>5_000 || now<previous)) {
            if (!interrupted && baseline>=0) gaps++;
            interrupted=true;
        } else if (!interrupted && previous>=0 && baseline>=0) elapsed+=now-previous;
        previous=now;
    }

    void record(int count) {
        if (count<0 || count>64*99) throw new IllegalArgumentException("Invalid slot count");
        if (interrupted || baseline<0) {
            elapsed=sampled;
            baseline=count;
            interrupted=false;
        } else {
            int change=count-last;
            if (change<0) removed-=change;
            else added+=change;
        }
        samples++;
        sampled=elapsed;
        last=count;
    }

    long net() { return added-removed; }
    long removed() { return removed; }
    long added() { return added; }
    int count() { return last; }
    int samples() { return samples; }
    int gaps() { return gaps; }
    long elapsed() { return elapsed; }
    long sampled() { return sampled; }
    boolean interrupted() { return interrupted; }
    boolean ready() { return samples>1 && sampled>=MIN_SAMPLE; }
    double rate() { return ready()?net()*3_600_000.0/sampled:Double.NaN; }
    long percent(int goal) { return goal>0 && ready()?Math.round(rate()*100/goal):-1; }
    String speed() { return ready()?String.format(Locale.ROOT,"%.1f 件/小时",rate()):"等待至少 30 秒有效样本"; }
    static String duration(long ms) { return ms/60_000+"分"+ms/1_000%60+"秒"; }
}
