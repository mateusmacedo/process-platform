package dev.processplatform.integration.consumer.adapters.out.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;

import dev.processplatform.integration.core.domain.model.OutboundWebhook;
import dev.processplatform.integration.core.domain.model.SendResult;
import dev.processplatform.integration.core.domain.model.WebhookUrl;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.http.HttpClient;
import io.vertx.core.http.HttpClientOptions;
import io.vertx.core.http.HttpClientRequest;
import io.vertx.core.http.HttpClientResponse;
import io.vertx.core.http.HttpServer;
import io.vertx.core.http.RequestOptions;

/**
 * A thread que envia pode ficar sem CPU logo depois de pedir o envio, e a
 * resposta chega inteira nesse meio tempo. A entrega aceita continua aceita.
 */
class VertxWebhookSenderSlowCallerTest {

  private static final Duration WAIT = Duration.ofSeconds(20);

  private final Vertx vertx = Vertx.vertx();

  @AfterEach
  void stop() throws Exception {
    finished(vertx.close());
  }

  @Test
  void readsTheAnswerThatArrivedWhileTheCallerWasHeld() throws Exception {
    HttpServer server = finished(vertx.createHttpServer()
        .requestHandler(request -> request.response().end("ok"))
        .listen(0, "127.0.0.1"));
    String destination = "127.0.0.1:" + server.actualPort();
    VertxWebhookSender sender = new VertxWebhookSender(withASlowCaller(),
        new DestinationGuard(host -> Uni.createFrom().item(List.of()), true,
            Set.of(destination)));

    SendResult result = sender.send(new OutboundWebhook(
        new WebhookUrl("http://" + destination + "/in"), "msg-1",
        1_700_000_000L, "v1,abc", "{}")).await().atMost(WAIT);

    assertEquals(new SendResult.Responded(200, "ok"), result);
  }

  private Vertx withASlowCaller() {
    HttpClient client = vertx.createHttpClient();
    HttpClient slow = mock(HttpClient.class);
    when(slow.request(any(RequestOptions.class))).thenAnswer(
        call -> held(client.request(call.<RequestOptions>getArgument(0))));
    Vertx held = mock(Vertx.class);
    when(held.createHttpClient(any(HttpClientOptions.class)))
        .thenReturn(slow);
    return held;
  }

  /** O futuro que só devolve o passo seguinte depois de ele terminar. */
  @SuppressWarnings("unchecked")
  private static Future<HttpClientRequest> held(
      Future<HttpClientRequest> request) {
    return mock(Future.class, call -> afterItEnds(call, request));
  }

  private static Object afterItEnds(InvocationOnMock call,
      Future<HttpClientRequest> request) throws Exception {
    Object next = call.getMethod().invoke(request, call.getRawArguments());
    if (next instanceof Future<?> future
        && finished(future) instanceof HttpClientResponse response) {
      finished(response.end());
    }
    return next;
  }

  private static <T> T finished(Future<T> future) throws Exception {
    return future.toCompletionStage().toCompletableFuture()
        .get(10, TimeUnit.SECONDS);
  }
}
