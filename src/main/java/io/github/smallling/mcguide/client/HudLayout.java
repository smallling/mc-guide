package io.github.smallling.mcguide.client;

final class HudLayout {
    private HudLayout() {}

    /** Both top corners use the same 8 px margin. Vanilla bars are 182 px wide. */
    static int belowBossBars(int top, int cardWidth, int width, int height, int fontHeight, int count) {
        if (count == 0 || 8 + cardWidth + 4 <= width / 2 - 91) return top;
        int barY = 12;
        int stride = 10 + fontHeight;
        for (int i = 1; i < count && barY + stride < height / 3; i++) barY += stride;
        return Math.max(top, barY + 10);
    }
}
