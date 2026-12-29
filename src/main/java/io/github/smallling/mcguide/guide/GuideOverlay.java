package io.github.smallling.mcguide.guide;

/**
 * A user-started, temporary source for the single guidance slot. Invoked on the client thread.
 * Implementations receive immutable observations only, never the live survival profile or route.
 */
public interface GuideOverlay {
    /** Return one step, or null to stop tracking. No polling while silent or interrupted. */
    Step update(Observation observation);
    void openDetails();
    void detached();
}
