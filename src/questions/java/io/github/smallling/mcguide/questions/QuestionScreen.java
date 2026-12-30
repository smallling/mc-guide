package io.github.smallling.mcguide.questions;

import io.github.smallling.mcguide.guide.Step;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static io.github.smallling.mcguide.client.GuideUi.*;

/** No model output leaves this plain-text, non-clickable view. Closing discards the draft and answer. */
final class QuestionScreen extends Screen {
    private enum Mode { EDIT, REVIEW, WAIT, ANSWER, LOCAL }
    private final ModelConfig config;
    private final Step local;
    private final String context;
    private final List<String> lines = new ArrayList<>();
    private String draft = "", message = "";
    private Mode mode = Mode.EDIT;
    private Question reviewed;
    private QuestionClient.Call request;
    private boolean attach;
    private int x, y, w, h, section, perPage;

    QuestionScreen(ModelConfig config, Step local) {
        super(Text.literal("MC Guide 可选问答"));
        this.config = config;
        this.local = local;
        this.context = Question.contextFor(local);
    }

    @Override protected void init() {
        w = Math.min(width - 12, 416);
        h = Math.min(height - 12, 248);
        x = (width - w) / 2;
        y = (height - h) / 2;
        perPage = Math.max(3, (h - 109) / 12);
        show(mode);
    }

    private Button button(int dx, int dy, int width, String label, boolean primary, Runnable press) {
        return addDrawableChild(new Button(x + dx, y + dy, width, 18, label, primary, press));
    }

    private void show(Mode next) {
        mode = next;
        clearChildren();
        setFocused(null);
        button(w - 46, 6, 36, "关闭", false, this::close);
        int half = (w - 26) / 2;
        switch (mode) {
            case EDIT -> {
                var field = addDrawableChild(new TextFieldWidget(textRenderer, x + 13, y + 66, w - 26,
                        20, Text.literal("请输入问题")));
                field.setMaxLength(Question.MAX);
                field.setPlaceholder(Text.literal("例如，怎样判断漏斗是否被锁住？"));
                field.setText(draft);
                setInitialFocus(field);
                button(12, 98, w - 24, "附上当前提示 · " + (attach ? "开" : "关"), attach, () -> {
                    attach = !attach;
                    show(Mode.EDIT);
                }).active = !context.isEmpty();
                button(11, h - 29, half, "本地做法", false, this::local);
                Button review = button(w - 11 - half, h - 29, half, "预览发送内容", true, () -> {
                    reviewed = new Question(draft, attach ? context : "");
                    section = 0;
                    show(Mode.REVIEW);
                });
                review.active = !draft.isBlank();
                field.setChangedListener(value -> { draft = value; review.active = !value.isBlank(); });
            }
            case WAIT -> {
                button(11, h - 29, half, "取消请求", false, () -> { cancel(); show(Mode.EDIT); });
                button(w - 11 - half, h - 29, half, "取消并看本地做法", true, () -> { cancel(); local(); });
            }
            case REVIEW, ANSWER, LOCAL -> {
                String service = config == null ? "" : "发送至  " + config.endpoint + "\n模型  " + config.model + "\n";
                wrap(mode == Mode.REVIEW ? service + "固定说明  " + Question.SYSTEM + "\n\n发送文本  " + reviewed.preview() : message);
                int pages = pages();
                section = Math.clamp(section, 0, pages - 1);
                if (pages > 1) {
                    button(11, h - 53, 54, "上一页", false, () -> { section--; show(mode); }).active = section > 0;
                    button(w - 65, h - 53, 54, "下一页", false, () -> { section++; show(mode); }).active = section + 1 < pages;
                }
                button(11, h - 29, half, "返回编辑", false, () -> {
                    reviewed = null;
                    attach = false;
                    show(Mode.EDIT);
                });
                if (mode == Mode.REVIEW)
                    button(w - 11 - half, h - 29, half, config == null ? "未配置服务" : "同意本次发送", true, this::send)
                            .active = config != null && section + 1 == pages;
                else if (mode == Mode.ANSWER)
                    button(w - 11 - half, h - 29, half, "对照本地做法", true, this::local);
                else button(w - 11 - half, h - 29, half, "回到游戏", true, this::close);
            }
        }
    }

    private void local() {
        section = 0;
        message = local == null ? "当前没有可用的本地提示。回到游戏后打开生存手册选择目标。"
                : local.title() + " · " + local.action() + "\n\n" + local.why() + "\n" + local.how() + "\n" + local.next();
        show(Mode.LOCAL);
    }

    private void send() {
        if (config == null || mode != Mode.REVIEW || reviewed == null || request != null || section + 1 != pages()) return;
        try {
            request = QuestionClient.send(config, reviewed, Duration.ofSeconds(15));
            var current = request;
            var mc = client;
            reviewed = null;
            show(Mode.WAIT);
            current.answer().whenComplete((answer, error) -> mc.execute(() -> {
                if (request != current || mc.currentScreen != this || mode != Mode.WAIT) return;
                request = null;
                result(error == null ? answer : null);
            }));
        } catch (RuntimeException | LinkageError error) {
            cancel();
            result(null);
        }
    }

    private void result(String answer) {
        message = answer == null ? "服务暂时不可用或返回内容无效。可以继续查本地做法。" : answer;
        section = 0;
        show(Mode.ANSWER);
    }

    private void cancel() {
        var pending = request;
        request = null;
        reviewed = null;
        attach = false;
        if (pending != null) pending.cancel().run();
    }

    @Override public void removed() { cancel(); }

    private int pages() { return Math.max(1, Math.ceilDiv(lines.size(), perPage)); }

    private void wrap(String text) {
        lines.clear();
        for (String row : text.split("\n", -1)) {
            if (row.isEmpty()) lines.add("");
            while (!row.isEmpty()) {
                int end = wrapEnd(row, textRenderer.trimToWidth(row, w - 26).length());
                String next = row.substring(0, end);
                if (next.isEmpty()) break;
                lines.add(next);
                row = row.substring(next.length());
            }
        }
    }

    @Override public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        ctx.fill(0, 0, width, height, 0x80030f0d);
        ctx.fill(x + 3, y + 4, x + w + 3, y + h + 4, 0x60000000);
        ctx.fill(x, y, x + w, y + h, 0xfa102925);
        ctx.drawBorder(x, y, w, h, LINE);
        ctx.fill(x, y, x + w, y + 2, GOLD);
        compass(ctx, x + 11, y + 10, GOLD);
        String title = switch (mode) {
            case EDIT -> "可选问答";
            case REVIEW -> "确认本次发送";
            case WAIT -> "等待回答";
            case ANSWER -> "模型回答 · 请自行核对";
            case LOCAL -> "本地做法 · 仅在此处显示";
        };
        ctx.drawText(textRenderer, title, x + 27, y + 11, GOLD, false);
        String provider = config == null ? "未配置服务 · 不会发送请求" : config.service();
        label(ctx, mode == Mode.LOCAL ? "生存手册中已有的提示" : provider, 34, GREEN);
        if (mode == Mode.EDIT) {
            label(ctx, "你的问题  " + draft.length() + " / " + Question.MAX, 51, MUTED);
            label(ctx, context.isEmpty() ? "暂无可附加的常规提示" : context, 126, attach ? GREEN : MUTED);
            label(ctx, "发送前可预览，请勿填写隐私或密钥。", 150, WHITE);
            label(ctx, "不会自动附带存档、聊天、服务器地址或坐标。", 166, MUTED);
        } else if (mode == Mode.WAIT) {
            label(ctx, "最多等 15 秒，关闭面板会取消等待。", 72, WHITE);
            label(ctx, "已发出的内容无法撤回。", 91, MUTED);
        } else {
            int start = section * perPage;
            for (int i = start; i < Math.min(start + perPage, lines.size()); i++)
                label(ctx, lines.get(i), 53 + (i - start) * 12, WHITE);
            if (pages() > 1) {
                String n = (section + 1) + " / " + pages();
                ctx.drawText(textRenderer, n, x + (w - textRenderer.getWidth(n)) / 2, y + h - 48, GREEN, false);
            }
        }
    }

    private void label(DrawContext ctx, String text, int dy, int colour) {
        ctx.drawText(textRenderer, fit(textRenderer, text, w - 26), x + 13, y + dy, colour, false);
    }
}
