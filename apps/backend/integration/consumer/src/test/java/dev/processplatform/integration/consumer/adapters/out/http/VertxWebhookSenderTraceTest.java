package dev.processplatform.integration.consumer.adapters.out.http;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Function;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.OutboundWebhook;
import dev.processplatform.integration.core.domain.model.WebhookUrl;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Context;
import io.vertx.core.Vertx;
import io.vertx.core.VertxOptions;
import io.vertx.core.http.HttpClientOptions;
import io.vertx.core.http.HttpServer;
import io.vertx.core.spi.tracing.SpanKind;
import io.vertx.core.spi.tracing.TagExtractor;
import io.vertx.core.spi.tracing.VertxTracer;
import io.vertx.core.tracing.TracingOptions;
import io.vertx.core.tracing.TracingPolicy;

/** Com um tracer no Vert.x, o webhook sai sem o contexto de trace. */
class VertxWebhookSenderTraceTest {

  private static final Duration WAIT = Duration.ofSeconds(20);

  private final Vertx vertx = Vertx.vertx(new VertxOptions().setTracingOptions(
      new TracingOptions().setFactory(options -> new HeaderTracer())));

  @AfterEach
  void stop() throws Exception {
    vertx.close().toCompletionStage().toCompletableFuture()
        .get(10, TimeUnit.SECONDS);
  }

  @Test
  void sendsNoTraceHeaderToTheReceiver() throws Exception {
    assertFalse(sentBy(guard -> new VertxWebhookSender(vertx, guard)),
        "o webhook levou o contexto de trace");
  }

  @Test
  void wouldSendTheTraceHeaderWithTheDefaultPolicy() throws Exception {
    assertTrue(
        sentBy(guard -> new VertxWebhookSender(vertx, guard,
            new HttpClientOptions())),
        "sem o tracer ligado, o teste acima não prova nada");
  }

  private boolean sentBy(
      Function<DestinationGuard, VertxWebhookSender> newSender)
      throws Exception {
    BlockingQueue<Boolean> traced = new LinkedBlockingQueue<>();
    HttpServer server = vertx.createHttpServer()
        .requestHandler(request -> {
          traced.add(request.headers().contains("traceparent"));
          request.response().end("ok");
        })
        .listen(0, "127.0.0.1").toCompletionStage().toCompletableFuture()
        .get(10, TimeUnit.SECONDS);
    String destination = "127.0.0.1:" + server.actualPort();
    VertxWebhookSender sender = newSender.apply(
        new DestinationGuard(host -> Uni.createFrom().item(List.of()), true,
            Set.of(destination)));
    sender.send(new OutboundWebhook(
        new WebhookUrl("http://" + destination + "/in"), "msg-1",
        1_700_000_000L, "v1,abc", "{}")).await().atMost(WAIT);
    return traced.poll(10, TimeUnit.SECONDS);
  }

  /**
   * Injeta o cabeçalho como o tracer do Quarkus: só quando a política do cliente
   * não é {@code IGNORE}.
   */
  private static final class HeaderTracer
      implements
        VertxTracer<Object, Object> {

    @Override
    public <R> Object sendRequest(Context context, SpanKind kind,
        TracingPolicy policy, R request, String operation,
        BiConsumer<String, String> headers, TagExtractor<R> tags) {
      if (policy != TracingPolicy.IGNORE) {
        headers.accept("traceparent",
            "00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01");
      }
      return null;
    }
  }
}
