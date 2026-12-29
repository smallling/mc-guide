package io.github.smallling.mcguide.questions;

import com.google.gson.Gson;
import io.github.smallling.mcguide.guide.Step;
import java.util.List;
import java.util.Map;

/** Only this immutable, previewed text can reach the provider. No references to game or network state. */
record Question(String text, String context) {
    static final String SYSTEM = "你是 Minecraft Java 版 1.21.1 生存指导助手。请用中文给出简短的可验证步骤。"
            + "不确定时说明局限，不推测隐藏信息，不请求隐私，不提供可执行指令或链接。";
    static final int MAX = 300;

    Question {
        text = text.strip();
        context = context.strip();
        if (text.isBlank() || text.length() > MAX || context.length() > 120)
            throw new IllegalArgumentException("Invalid question length");
    }

    static String contextFor(Step step) {
        if (step == null || step.tone() != Step.Tone.NORMAL || step.id().startsWith("recover.")) return "";
        // Never include why/how/next: those can describe private world, death or site positions.
        String line = step.title() + " · " + step.action();
        return line.length() > 120 || line.matches(".*-?\\d+[,， ]+[-+]?\\d+[,， ]+[-+]?\\d+.*") ? "" : line;
    }

    String preview() { return context.isEmpty() ? text : text + "\n当前提示  " + context; }

    String payload(String model) {
        return new Gson().toJson(Map.of("model", model, "stream", false, "messages", List.of(
                Map.of("role", "system", "content", SYSTEM), Map.of("role", "user", "content", preview()))));
    }
}
