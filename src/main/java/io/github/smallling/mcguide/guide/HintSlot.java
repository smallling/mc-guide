package io.github.smallling.mcguide.guide;

/** Selects a single HUD owner without allowing a replacement to mutate the survival planner. */
public final class HintSlot {
    private static final System.Logger LOG = System.getLogger("mcguide");
    private GuideOverlay owner;
    private Step cached;

    public boolean attach(GuideOverlay overlay, GuideSession session) {
        if (overlay == null || session == null || session.state() == null) return false;
        if (owner != overlay) detach();
        owner = overlay;
        refresh(session);
        return owner == overlay;
    }

    public boolean owns(GuideOverlay overlay) { return owner != null && owner == overlay; }

    private boolean available(GuideSession session) {
        return owner != null && !session.profile().silent() && !session.interrupted() && session.state() != null;
    }

    public void refresh(GuideSession session) {
        if (owner == null) return;
        cached = null;
        if (!available(session)) return;
        try {
            Step next = owner.update(session.state());
            if (next == null) detach();
            else if (owner != null) cached = next;
        } catch (RuntimeException | LinkageError failure) {
            fail(failure);
        }
    }

    public boolean active(GuideSession session) { return cached != null && available(session); }

    public Step visible(GuideSession session) {
        if (available(session)) return cached;
        return session.visible();
    }

    public boolean open(GuideSession session) {
        if (!active(session)) return false;
        try {
            owner.openDetails();
            return true;
        } catch (RuntimeException | LinkageError failure) {
            fail(failure);
            return false;
        }
    }

    private void fail(Throwable cause) {
        LOG.log(System.Logger.Level.WARNING, "Stopped an unavailable guide overlay.", cause);
        detach();
    }

    public void detach() {
        var previous = owner;
        owner = null;
        cached = null;
        if (previous == null) return;
        try {
            previous.detached();
        } catch (RuntimeException | LinkageError failure) {
            LOG.log(System.Logger.Level.WARNING, "Closing a guide overlay failed.", failure);
        }
    }
}
