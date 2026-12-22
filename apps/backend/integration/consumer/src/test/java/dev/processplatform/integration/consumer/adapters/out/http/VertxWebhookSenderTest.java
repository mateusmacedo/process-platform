package dev.processplatform.integration.consumer.adapters.out.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.OutboundWebhook;
import dev.processplatform.integration.core.domain.model.SendResult;
import dev.processplatform.integration.core.domain.model.WebhookUrl;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Vertx;
import io.vertx.core.http.HttpServer;
import io.vertx.core.http.HttpServerRequest;

class VertxWebhookSenderTest {

  private static final Duration WAIT = Duration.ofSeconds(20);

  private final Vertx vertx = Vertx.vertx();
  private final Map<String, String> received = new ConcurrentHashMap<>();
  private final AtomicReference<String> body = new AtomicReference<>();
  private HttpServer server;
  private int port;
  private VertxWebhookSender sender;

  @BeforeEach
  void startLocalReceiver() throws Exception {
    server = vertx.createHttpServer()
        .requestHandler(this::answer)
        .listen(0, "127.0.0.1")
        .toCompletionStage().toCompletableFuture()
        .get(10, java.util.concurrent.TimeUnit.SECONDS);
    port = server.actualPort();
    sender = new VertxWebhookSender(vertx, new DestinationGuard(
        host -> io.smallrye.mutiny.Uni.createFrom().item(java.util.List.of()),
        true, Set.of("127.0.0.1:" + port, "127.0.0.1:1")));
  }

  @AfterEach
  void stop() throws Exception {
    server.close().toCompletionStage().toCompletableFuture()
        .get(10, java.util.concurrent.TimeUnit.SECONDS);
    vertx.close().toCompletionStage().toCompletableFuture()
        .get(10, java.util.concurrent.TimeUnit.SECONDS);
  }

  @Test
  void sendsTheBodyAndTheDeliveryHeadersToTheVettedAddress() {
    SendResult result = send("/ok", "{\"a\":1}");

    assertEquals(new SendResult.Responded(200, "ok"), result);
    assertEquals("{\"a\":1}", body.get());
    assertEquals("msg-1", received.get("webhook-id"));
    assertEquals("1700000000", received.get("webhook-timestamp"));
    assertEquals("v1,abc", received.get("webhook-signature"));
    assertEquals("application/json", received.get("content-type"));
    assertTrue(
        received.get("user-agent").startsWith("process-platform-webhooks"));
  }

  @Test
  void answersTheRedirectWithoutFollowingIt() {
    assertEquals(new SendResult.Responded(302, ""), send("/redirect", "{}"));
  }

  @Test
  void keepsOnlyAShortSummaryOfAnAnswerThatIsLong() {
    SendResult.Responded responded = assertInstanceOf(
        SendResult.Responded.class,
        send("/boom", "{}"));

    assertEquals(500, responded.status());
    assertTrue(responded.summary().length() <= 256);
  }

  @Test
  void refusesADestinationThatIsNotAllowed() {
    WebhookUrl url = new WebhookUrl("http://127.0.0.1:" + (port + 1) + "/ok");

    SendResult result = sender.send(outbound(url, "{}"))
        .await().atMost(WAIT);

    assertEquals(new SendResult.Refused(DestinationGuard.REFUSED), result);
  }

  @Test
  void reportsAConnectionThatCannotBeMadeAsAFailure() {
    WebhookUrl url = new WebhookUrl("http://127.0.0.1:1/ok");

    SendResult result = sender.send(outbound(url, "{}"))
        .await().atMost(WAIT);

    assertInstanceOf(SendResult.Failed.class, result);
  }

  @Test
  void reportsAnUnresolvedNameAsAFailedAttemptWithoutConnecting() {
    VertxWebhookSender unresolved = new VertxWebhookSender(vertx,
        new DestinationGuard(host -> Uni.createFrom()
            .failure(new IllegalStateException("dns")), false, Set.of()));

    SendResult result = unresolved.send(outbound(
        new WebhookUrl("https://hooks.example.com/in"), "{}"))
        .await().atMost(WAIT);

    assertEquals(new SendResult.Failed(DestinationGuard.UNREACHABLE), result);
  }

  @Test
  void sendsToTheRootPathWhenTheUrlHasNoPath() {
    assertEquals(new SendResult.Responded(200, "ok"),
        sendTo("http://127.0.0.1:" + port, "{}"));
  }

  @Test
  void keepsTheQueryStringOfTheDestination() {
    assertEquals(new SendResult.Responded(200, "ok"),
        sendTo("http://127.0.0.1:" + port + "/ok?origem=teste", "{}"));
  }

  private SendResult send(String path, String payload) {
    return sendTo("http://127.0.0.1:" + port + path, payload);
  }

  private SendResult sendTo(String url, String payload) {
    return sender.send(outbound(new WebhookUrl(url), payload))
        .await().atMost(WAIT);
  }

  private static OutboundWebhook outbound(WebhookUrl url, String payload) {
    return new OutboundWebhook(url, "msg-1", 1700000000L, "v1,abc", payload);
  }

  private void answer(HttpServerRequest request) {
    request.headers().forEach(header -> received.put(
        header.getKey().toLowerCase(java.util.Locale.ROOT), header.getValue()));
    request.body().onSuccess(buffer -> {
      body.set(buffer.toString(StandardCharsets.UTF_8));
      switch (request.path()) {
        case "/redirect" -> request.response().setStatusCode(302)
            .putHeader("location", "http://127.0.0.1:1/elsewhere").end();
        case "/boom" -> request.response().setStatusCode(500)
            .end("x".repeat(10_000));
        default -> request.response().end("ok");
      }
    });
  }
}
