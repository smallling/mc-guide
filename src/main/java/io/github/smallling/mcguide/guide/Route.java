package io.github.smallling.mcguide.guide;

/** Short-lived, explicitly confirmed facts. Never serialized as knowledge about a whole world. */
public final class Route {
    boolean table, furnace, checkFurnace, makeTable, makeFurnace, settled;
    boolean portal, frame, cast, mine, ready, fortress, stronghold, returnNow;
    int slots = -1;
    int searchEyes = 1;
    int powderTarget = 12;
    int phase;
    String alternate = "";

    void changeGoal() {
        ready = returnNow = false;
        phase = 0;
        alternate = "";
        makeFurnace = makeTable = false;
    }

    void leaveArea() {
        table = furnace = checkFurnace = false;
    }

    void changeDimension() {
        leaveArea();
        ready = settled = frame = cast = mine = portal = fortress = stronghold = returnNow = false;
        slots = -1;
        phase = 0;
        alternate = "";
    }

    public int slots() { return slots; }
    public int targetEyes() { return searchEyes; }
}
