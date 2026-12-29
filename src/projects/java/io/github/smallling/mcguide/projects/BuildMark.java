package io.github.smallling.mcguide.projects;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;

/** A place in the instructions. Neither a completion record nor a cache of world state. */
record BuildMark(int revision, Pos origin, int turns, int index, boolean xp) {
    static BuildMark at(Pos pos, int turns, int index, boolean xp) {
        return new BuildMark(BuildPlan.REVISION, pos, turns, index, xp);
    }

    boolean valid(Project project) {
        if (revision != BuildPlan.REVISION || origin == null || !origin.valid()
                || turns < 0 || turns > 3 || index < 0 || xp && !project.id().equals("natural")) return false;
        BuildPlan plan = BuildPlan.create(project, xp);
        return index < plan.length() && plan.fits(origin, turns, -2048, 2048);
    }

    BuildMark move(int next) { return new BuildMark(revision, origin, turns, next, xp); }
}
