package io.github.smallling.mcguide.questions;

import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;

/** No game bindings. One non-streaming, user-confirmed chat completion with no redirects or retries. */
final class QuestionClient {
    private QuestionClient() {}
    static final int LIMIT = 65536;

    record Call(CompletableFuture<String> answer, Runnable cancel) {}

    static Call send(ModelConfig config, Question reviewed, Duration timeout) {
        if (config == null || reviewed == null) throw new IllegalStateException("Missing consent or configuration");
        var builder = HttpRequest.newBuilder(config.endpoint)
                .timeout(timeout)
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(reviewed.payload(config.model)));
        if (!config.key.isBlank()) builder.header("Authorization", "Bearer " + config.key);
        var request = builder.build();
        var client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(timeout).build();
        var response = client.sendAsync(request, info -> new LimitedBody());
        // HttpClient's dependent futures propagate cancellation to the exchange, which can complete
        // them exceptionally before callers observe cancellation. Own the UI completion separately.
        var answer = new CompletableFuture<String>().orTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS);
        response.thenApply(QuestionClient::parse).whenComplete((text, error) -> {
            if (error == null) answer.complete(text);
            else answer.completeExceptionally(error);
        });
        answer.whenComplete((ignored, error) -> {
            if (error != null) response.cancel(true);
            client.shutdown();
        });
        return new Call(answer, () -> {
            answer.cancel(true);
            response.cancel(true);
            client.shutdownNow();
        });
    }

    private static String parse(HttpResponse<String> response) {
        if (response.statusCode() != 200) throw new IllegalStateException("Remote request unsuccessful");
        String content = JsonParser.parseString(response.body()).getAsJsonObject()
                .getAsJsonArray("choices").get(0).getAsJsonObject().getAsJsonObject("message")
                .get("content").getAsString().strip().replaceAll("[\\p{Cc}&&[^\\n]]|[§\\p{Cf}]", "");
        if (content.isBlank()) throw new IllegalStateException("Empty answer");
        return content.length() > 3000 ? content.substring(0, 2999) + "…" : content;
    }

    /** Bound the response before JSON parsing, even for chunked or deliberately slow responses. */
    private static final class LimitedBody implements HttpResponse.BodySubscriber<String> {
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private final CompletableFuture<String> body = new CompletableFuture<>();
        private Flow.Subscription subscription;

        @Override public CompletionStage<String> getBody() { return body; }
        @Override public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            subscription.request(1);
        }
        @Override public void onNext(List<ByteBuffer> data) {
            for (ByteBuffer part : data) {
                if (part.remaining() > LIMIT - bytes.size()) {
                    subscription.cancel();
                    body.completeExceptionally(new IllegalArgumentException("Oversized response"));
                    return;
                }
                byte[] chunk = new byte[part.remaining()];
                part.get(chunk);
                bytes.writeBytes(chunk);
            }
            subscription.request(1);
        }
        @Override public void onError(Throwable failure) { body.completeExceptionally(failure); }
        @Override public void onComplete() { body.complete(bytes.toString(StandardCharsets.UTF_8)); }
    }
}
