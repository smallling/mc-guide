package io.github.smallling.mcguide.client;

/** Match delayed server replies to local eye use, without treating an inventory loss as a throw. */
final class EyeLaunch {
    // Finding a stronghold can stall an integrated server for several seconds.
    // Once either reply arrives, allow only two inventory samples for its counterpart.
    private static final int LOCATE_TIMEOUT = 600, PAIR_TIMEOUT = 20;
    private int until = -1;
    private boolean nearby, spent;

    void clear() {
        until = -1;
        nearby = spent = false;
    }

    void use(int tick) {
        if (!waiting(tick)) clear();
        if (!nearby && !spent) until = tick + LOCATE_TIMEOUT;
    }

    boolean pendingSpend() { return spent; }

    boolean waiting(int tick) { return tick <= until; }

    void spawn(int tick) {
        if (!waiting(tick)) return;
        if (!nearby && !spent) until = tick + PAIR_TIMEOUT;
        nearby = true;
    }

    boolean sample(int tick, int decrease, int inserts) {
        if (!waiting(tick) || inserts != 0 || decrease > 1) {
            clear();
            return false;
        }
        if (decrease > 0) {
            if (!nearby && !spent) until = tick + PAIR_TIMEOUT;
            spent = true;
        }
        if (!spent || !nearby) return false;
        clear();
        return true;
    }
}
