package io.github.smallling.mcguide.questions;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import io.github.smallling.mcguide.guide.Step;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;

class QuestionClientTest {
    private HttpServer server;
    private String base;
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicReference<String> body = new AtomicReference<>(), authorization = new AtomicReference<>();
    private final CountDownLatch started = new CountDownLatch(1), release = new CountDownLatch(1);
    private final Question draft = new Question("盾牌怎么做？", "");

    @BeforeEach void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        server.createContext("/", exchange -> {
            try (exchange) {
                requests.incrementAndGet();
                body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                String path = exchange.getRequestURI().getPath();
                if (path.equals("/slow")) {
                    started.countDown();
                    try { release.await(4, TimeUnit.SECONDS); }
                    catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
                }
                if (path.equals("/redirect")) {
                    exchange.getResponseHeaders().add("Location", base + "/not-allowed");
                    exchange.sendResponseHeaders(302, -1);
                    return;
                }
                String content = switch (path) {
                    case "/malformed" -> "{}";
                    case "/large" -> "x".repeat(QuestionClient.LIMIT + 1);
                    default -> "{\"choices\":[{\"message\":{\"content\":\"§a仅供参考 /demo\"}}]}";
                };
                byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(path.equals("/bad") ? 503 : 200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
    }

    @AfterEach void stop() { release.countDown(); server.stop(0); }

    private ModelConfig config(String path) {
        return ModelConfig.read(Map.of("MCGUIDE_AI_ENDPOINT", base + path, "MCGUIDE_AI_MODEL", "sample",
                "MCGUIDE_AI_KEY", "test-only-token"));
    }

    @Test void configurationAndDraftDoNotSendAnything() {
        assertNull(ModelConfig.read(Map.of()));
        for (String url : new String[]{"http://example.org/v1", "file:///private", "https://user:pass@api.invalid/",
                "http://localhost.other.invalid/", "https://api.invalid/?key=sensitive", "bad URL"}) {
            assertNull(ModelConfig.read(Map.of("MCGUIDE_AI_ENDPOINT", url, "MCGUIDE_AI_MODEL", "example")));
        }
        assertNotNull(config("/"));
        assertFalse(config("/").service().contains("test-only-token"));
        assertEquals("盾牌怎么做？", draft.preview());
        assertThrows(IllegalStateException.class, () -> QuestionClient.send(config("/"), null, Duration.ofSeconds(1)));
        assertEquals(0, requests.get());
    }

    @Test void visibleInstructionIsTheOnlyOptionalContext() {
        Step step = Step.of("normal", "盾牌", "备木板", "2/6", "私有原因", "上次死亡 17 60 2", "server.invalid");
        assertEquals("盾牌 · 备木板", Question.contextFor(step));
        assertEquals("", Question.contextFor(step.as(Step.Tone.RECOVERY)));
        assertEquals("", Question.contextFor(step.as(Step.Tone.ALERT)));
        assertEquals("", Question.contextFor(null));
        assertEquals("", Question.contextFor(Step.of("location", "工程", "定位到 -1 60 32", "", "原因", "做法", "")));
    }

    @Test void serverSeesTheExactPreviewAndOutputIsOnlyText() throws Exception {
        var question = new Question("怎样拿到铁锭？", "准备下矿 · 采集粗铁");
        String answer = QuestionClient.send(config("/"), question, Duration.ofSeconds(3)).answer().get(5, TimeUnit.SECONDS);
        assertEquals(1, requests.get());
        assertEquals("Bearer test-only-token", authorization.get());
        assertFalse(body.get().contains("test-only-token"));
        var json = JsonParser.parseString(body.get()).getAsJsonObject();
        assertEquals(3, json.size());
        var messages = json.getAsJsonArray("messages");
        assertEquals(2, messages.size());
        assertEquals(Question.SYSTEM, messages.get(0).getAsJsonObject().get("content").getAsString());
        assertEquals(question.preview(), messages.get(1).getAsJsonObject().get("content").getAsString());
        assertTrue(answer.endsWith("/demo"));
        assertFalse(answer.contains("§"));
    }

    @Test void errorsOversizedBodiesAndRedirectsAreNotRetried() {
        for (String path : new String[]{"/bad", "/malformed", "/large", "/redirect"}) {
            var call = QuestionClient.send(config(path), draft, Duration.ofSeconds(3));
            assertThrows(ExecutionException.class, () -> call.answer().get(5, TimeUnit.SECONDS));
        }
        assertEquals(4, requests.get());
    }

    @Test void timeoutDropsStaleResponses() {
        var call = QuestionClient.send(config("/slow"), draft, Duration.ofMillis(250));
        assertThrows(ExecutionException.class, () -> call.answer().get(3, TimeUnit.SECONDS));
        assertTrue(call.answer().isCompletedExceptionally());
    }

    @Test void cancellationPreventsLateResponseFromBeingShown() throws Exception {
        var call = QuestionClient.send(config("/slow"), draft, Duration.ofSeconds(5));
        assertTrue(started.await(3, TimeUnit.SECONDS));
        call.cancel().run();
        release.countDown();
        assertTrue(call.answer().isCancelled());
    }
}
