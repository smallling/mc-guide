package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.guide.GuideSession;
import io.github.smallling.mcguide.guide.Profile;
import io.github.smallling.mcguide.guide.Step;
import io.github.smallling.mcguide.mixin.BossBarAccess;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.text.Text;

public final class GuideUi {
    public static final int GOLD = 0xffffd582;
    public static final int WHITE = 0xfff3f9f4;
    public static final int GREEN = 0xff88e0bd;
    public static final int MUTED = 0xffabc7bf;
    public static final int INK = 0xff102925;
    public static final int LINE = 0xff40615a;
    public static final int RED = 0xffff9675;

    private GuideUi() {}

    public static String fit(TextRenderer font, String value, int width) {
        if (font.getWidth(value) <= width) return value;
        return font.trimToWidth(value, Math.max(0, width - font.getWidth("…"))) + "…";
    }

    /** Keep closing punctuation with its phrase. The font has already limited the line width. */
    public static int wrapEnd(String text, int end) {
        if (end == 0 || end >= text.length()) return end;
        if (Character.isLowSurrogate(text.charAt(end))) end--;
        int limit = end;
        while (end > 0) {
            int next = end;
            while (next < text.length() && Character.isWhitespace(text.charAt(next))) next++;
            if ((next == text.length() || "。，、！？：；）」』”】》".indexOf(text.charAt(next)) < 0)
                    && "（「『“【《".indexOf(text.charAt(end - 1)) < 0) break;
            end = text.offsetByCodePoints(end, -1);
        }
        // A very narrow line still needs to consume at least one complete glyph.
        return end > 0 ? end : limit;
    }

    public static void compass(DrawContext ctx, int x, int y, int color) {
        ctx.fill(x + 2, y, x + 7, y + 1, color);
        ctx.fill(x + 2, y + 8, x + 7, y + 9, color);
        ctx.fill(x, y + 2, x + 1, y + 7, color);
        ctx.fill(x + 8, y + 2, x + 9, y + 7, color);
        for (int i : new int[]{1, 7}) for (int j : new int[]{1, 7})
            ctx.fill(x + i, y + j, x + i + 1, y + j + 1, color);
        for (int i = 2; i < 7; i++)
            ctx.fill(x + i, y + 8 - i, x + i + 1, y + 9 - i, i < 4 ? MUTED : color);
        ctx.fill(x + 3, y + 3, x + 6, y + 6, color);
    }

    static void hud(DrawContext ctx, MinecraftClient client, GuideSession session, Step step,
                    String binding, boolean furnace, boolean idle) {
        TextRenderer font = client.textRenderer;
        int screenWidth = ctx.getScaledWindowWidth(), screenHeight = ctx.getScaledWindowHeight();
        boolean alert = step.tone() == Step.Tone.ALERT;
        String key = furnace ? "" : "[" + fit(font, binding, 45) + "] " + (idle && !alert ? "需要做法？" : "详情");
        int color = switch (step.tone()) {
            case ALERT -> RED;
            case DONE -> GREEN;
            default -> GOLD;
        };
        int desired = Math.max(font.getWidth(step.title()) + font.getWidth(step.count()) + 44,
                font.getWidth(step.action()) + font.getWidth(key) + 32);
        int w = Math.min(screenWidth - 16, Math.max(168, desired)), h = 34;
        var corner = session.profile().corner();
        boolean right = corner == Profile.Corner.TOP_RIGHT || corner == Profile.Corner.BOTTOM_RIGHT;
        boolean bottom = corner == Profile.Corner.BOTTOM_LEFT || corner == Profile.Corner.BOTTOM_RIGHT;
        int x = right ? screenWidth - w - 8 : 8, y = bottom ? screenHeight - h - 56 : 8;
        if (right && !bottom && !client.player.getStatusEffects().isEmpty()) y += 54;
        if (!bottom && !furnace) {
            var bars = ((BossBarAccess) client.inGameHud.getBossBarHud()).mcguide$getBossBars();
            y = HudLayout.belowBossBars(y, w, screenWidth, screenHeight, font.fontHeight, bars.size());
        }
        if (furnace) {
            int room = (screenHeight - 166) / 2;
            if (room < h + 2) return;
            x = (screenWidth - w) / 2;
            y = room - h - 2;
        }
        ctx.fill(x + 2, y + 2, x + w + 1, y + h + 2, 0x55000000);
        ctx.fill(x, y, x + w, y + h, alert ? 0xf23b201f : 0xef102925);
        ctx.fill(x, y, x + 2, y + h, color);
        compass(ctx, x + 8, y + 6, color);
        String count = fit(font, step.count(), w / 2 - 4);
        ctx.drawText(font, fit(font, step.title(), w - 36 - font.getWidth(count)), x + 22, y + 6, color, false);
        ctx.drawText(font, count, x + w - 8 - font.getWidth(count), y + 6, color, false);
        ctx.drawText(font, fit(font, step.action(), w - 22 - font.getWidth(key)), x + 8, y + 20, WHITE, true);
        if (!key.isEmpty()) ctx.drawText(font, key, x + w - 8 - font.getWidth(key), y + 20, MUTED, false);
    }

    public static final class Button extends PressableWidget {
        private final Runnable action;
        private final boolean selected;

        public Button(int x, int y, int w, int h, String text, boolean selected, Runnable action) {
            super(x, y, w, h, Text.literal(text));
            this.action = action;
            this.selected = selected;
        }

        @Override public void onPress() { action.run(); }

        @Override protected void renderWidget(DrawContext ctx, int mx, int my, float delta) {
            var font = MinecraftClient.getInstance().textRenderer;
            int x = getX(), y = getY();
            boolean hover = isSelected() && active;
            ctx.fill(x, y, x + width, y + height, !active ? 0xff19322e :
                    selected ? GOLD : hover ? 0xff355e53 : 0xff203e38);
            if (hover) ctx.drawBorder(x, y, width, height, selected ? WHITE : GOLD);
            String label = fit(font, getMessage().getString(), width - 6);
            int color = !active ? 0xff94aaa4 : selected ? INK : WHITE;
            ctx.drawText(font, label, x + (width - font.getWidth(label)) / 2, y + (height - 8) / 2, color, false);
        }

        @Override protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }
}
