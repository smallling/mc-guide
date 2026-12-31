package io.github.smallling.mcguide.projects;

/** Local, per-site display choices. Heights are always relative to the construction origin. */
record ProjectionView(boolean enabled, Mode mode, int layer, Filter filter, int intensity, boolean labels, boolean simple) {
    enum Mode { ALL, FOLLOW, SINGLE, BELOW }
    enum Filter { PLAN, DIFFERENCES, ERRORS }

    static final ProjectionView DEFAULT = new ProjectionView(false, Mode.ALL, 0, Filter.PLAN, 1, true, false);

    boolean valid() {
        return mode != null && filter != null && layer >= -2048 && layer < 2048 && intensity >= 0 && intensity <= 2;
    }

    ProjectionView enabled(boolean on) { return new ProjectionView(on, mode, layer, filter, intensity, labels, simple); }
    ProjectionView mode(Mode next, int height) { return new ProjectionView(enabled, next, height, filter, intensity, labels, simple); }
    ProjectionView filter(Filter next) { return new ProjectionView(enabled, mode, layer, next, intensity, labels, simple); }
    ProjectionView intensity(int next) { return new ProjectionView(enabled, mode, layer, filter, next, labels, simple); }

    ProjectionView labels(boolean on) { return new ProjectionView(enabled, mode, layer, filter, intensity, on, simple); }

    // Missing booleans in beta.8 records deserialize as false, so existing sites also get textures.
    ProjectionView simple(boolean on) { return new ProjectionView(enabled, mode, layer, filter, intensity, labels, on); }

    int opacity(boolean appearanceOnly) {
        return switch (intensity) {
            case 0 -> 84;
            case 2 -> appearanceOnly ? 235 : 222;
            default -> appearanceOnly ? 204 : 166;
        };
    }

    int height(BuildPlan plan, int step) {
        int y = mode == Mode.ALL || mode == Mode.FOLLOW ? plan.at(step).at().y() : layer;
        return Math.clamp(y, plan.min().y(), plan.max().y());
    }

    ProjectionView shift(BuildPlan plan, int step, int delta) {
        int y = Math.clamp(height(plan, step) + delta, plan.min().y(), plan.max().y());
        return mode(mode == Mode.BELOW ? Mode.BELOW : Mode.SINGLE, y);
    }

    boolean includes(int y, int selected) {
        return switch (mode) {
            case ALL -> true;
            case SINGLE, FOLLOW -> y == selected;
            case BELOW -> y <= selected;
        };
    }

    String label(int selected) {
        String prefix = switch (filter) {
            case PLAN -> "全息";
            case DIFFERENCES -> "缺错";
            case ERRORS -> "查错";
        };
        return prefix + switch (mode) {
            case ALL -> " · 全图";
            case FOLLOW -> " · 跟随 Y" + selected;
            case SINGLE -> " · 单层 Y" + selected;
            case BELOW -> " · 至 Y" + selected;
        };
    }
}
