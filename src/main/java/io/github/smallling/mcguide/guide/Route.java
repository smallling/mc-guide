package io.github.smallling.mcguide.guide;

/** Short-lived, explicitly confirmed facts. Never serialized as knowledge about a whole world. */
public final class Route {
    boolean table, furnace, checkFurnace, otherSmelt, makeTable, makeFurnace, settled;
    boolean portal, frame, cast, mine, ready, fortress, stronghold, returnNow, dragonAttempt;
    boolean freshFortress, building, verifyPortal, pearlTrip, restock;
    boolean followingEye, crystalsHandled, checkObsidian, checkEyes;
    int slots = -1;
    int searchEyes = 1;
    int powderTarget = 12;
    int phase;
    int nightCooldown;
    String alternate = "";

    void changeGoal() {
        checkEyes = checkObsidian = ready = returnNow = pearlTrip = restock = followingEye = crystalsHandled = false;
        phase = nightCooldown = 0;
        alternate = "";
        makeFurnace = makeTable = false;
    }

    void leaveArea() {
        table = furnace = checkFurnace = otherSmelt = false;
    }

    public void leaveBuildSite() {
        building = false;
    }

    void changeDimension() {
        leaveArea();
        dragonAttempt = freshFortress = building = verifyPortal = pearlTrip = restock = false;
        followingEye = checkEyes = checkObsidian = false;
        ready = settled = frame = cast = mine = portal = fortress = stronghold = returnNow = false;
        slots = -1;
        phase = nightCooldown = 0;
        alternate = "";
    }

    public int slots() { return slots; }
    public int targetEyes() { return searchEyes; }
}
