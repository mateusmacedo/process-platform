package dev.processplatform.integration.consumer.adapters.out.http;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;

import dev.processplatform.integration.core.domain.model.OutboundWebhook;
import dev.processplatform.integration.core.domain.model.SendResult;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.port.out.WebhookSender;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.Vertx;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpClient;
import io.vertx.core.http.HttpClientOptions;
import io.vertx.core.http.HttpClientRequest;
import io.vertx.core.http.HttpClientResponse;
import io.vertx.core.http.HttpMethod;
import io.vertx.core.http.RequestOptions;
import io.vertx.core.net.SocketAddress;
import io.vertx.core.tracing.TracingPolicy;

/**
 * O envio HTTP de uma entrega, pelo cliente do Vert.x. A conexão vai ao
 * endereço
 * que a proteção de destino conferiu, com o nome original no {@code Host}; o
 * redirecionamento não é seguido, e a resposta é lida só até o teto de bytes.
 *
 * <p>
 * WHY: o teto da resposta limita a memória de uma tentativa a um destino que
 * responde muito. Só um resumo curto vai para a entrega, então o corpo inteiro
 * nunca é guardado.
 */
public final class VertxWebhookSender implements WebhookSender {

  static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
  static final Duration RESPONSE_TIMEOUT = Duration.ofSeconds(10);
  static final int RESPONSE_BYTES_MAX = 4096;

  private static final String USER_AGENT = "process-platform-webhooks/1";

  private final HttpClient client;
  private final DestinationGuard guard;

  public VertxWebhookSender(Vertx vertx, DestinationGuard guard) {
    this(vertx, guard, productionOptions());
  }

  /**
   * WHY: a costura deixa o teste confiar no certificado autoassinado de um
   * servidor local. O padrão de produção, com a verificação do nome ligada, fica
   * no construtor público, e nenhum caminho de produção aceita certificado sem
   * conferência.
   */
  VertxWebhookSender(Vertx vertx, DestinationGuard guard,
      HttpClientOptions options) {
    this.client = Objects.requireNonNull(vertx, "vertx")
        .createHttpClient(Objects.requireNonNull(options, "options"));
    this.guard = Objects.requireNonNull(guard, "guard");
  }

  // WHY: o destino é de terceiro e não recebe o contexto de trace (ADR 0052).
  static HttpClientOptions productionOptions() {
    return new HttpClientOptions()
        .setConnectTimeout((int) CONNECT_TIMEOUT.toMillis())
        .setVerifyHost(true)
        .setTracingPolicy(TracingPolicy.IGNORE);
  }

  @Override
  public Uni<SendResult> send(OutboundWebhook request) {
    return guard.check(request.url()).flatMap(verdict -> switch (verdict) {
      case DestinationGuard.Refused(String code) -> Uni.createFrom()
          .item(new SendResult.Refused(code));
      case DestinationGuard.Unreachable(String reason) -> Uni.createFrom()
          .item(new SendResult.Failed(reason));
      case DestinationGuard.Pinned pinned -> exchange(request, pinned);
    });
  }

  Uni<SendResult> exchange(OutboundWebhook request,
      DestinationGuard.Pinned pinned) {
    Future<SendResult> outcome = client.request(options(request, pinned))
        .compose(http -> answered(http, request.body()))
        .recover(failure -> Future.succeededFuture(
            new SendResult.Failed(failure.getClass().getSimpleName())));
    return Uni.createFrom().completionStage(outcome.toCompletionStage());
  }

  /**
   * WHY: a leitura da resposta é pedida na thread do Vert.x que a recebe. Pedida
   * por quem chama o envio, que pode perder a CPU no meio, ela chegaria depois
   * do fim da resposta, e a entrega aceita viraria falha e seria repetida.
   */
  private static Future<SendResult> answered(HttpClientRequest http,
      String body) {
    return http.send(Buffer.buffer(body))
        .compose(VertxWebhookSender::summarize);
  }

  private static Future<SendResult> summarize(HttpClientResponse response) {
    Promise<SendResult> promise = Promise.promise();
    Buffer captured = Buffer.buffer();
    response.handler(chunk -> {
      int room = Math.max(0, RESPONSE_BYTES_MAX - captured.length());
      captured.appendBuffer(chunk, 0, Math.min(room, chunk.length()));
    });
    response.endHandler(end -> promise.tryComplete(new SendResult.Responded(
        response.statusCode(), WebhookDelivery.summarize(
            captured.toString(StandardCharsets.UTF_8)))));
    response.exceptionHandler(promise::tryFail);
    return promise.future();
  }

  /**
   * WHY: o endereço do servidor é o IP conferido; o host vai no {@code Host} e no
   * SNI, para que o certificado seja verificado pelo nome. O redirecionamento
   * fica desligado, porque o destino do redirecionamento não passaria pela
   * conferência.
   */
  private static RequestOptions options(OutboundWebhook request,
      DestinationGuard.Pinned pinned) {
    return new RequestOptions()
        .setMethod(HttpMethod.POST)
        .setServer(SocketAddress.inetSocketAddress(pinned.port(),
            pinned.address()))
        .setHost(pinned.host())
        .setPort(pinned.port())
        .setSsl(pinned.tls())
        .setURI(pathOf(request))
        .setFollowRedirects(false)
        .setTimeout(RESPONSE_TIMEOUT.toMillis())
        .addHeader("Content-Type", "application/json")
        .addHeader("User-Agent", USER_AGENT)
        .addHeader("webhook-id", request.messageId())
        .addHeader("webhook-timestamp", Long.toString(request.timestamp()))
        .addHeader("webhook-signature", request.signature());
  }

  private static String pathOf(OutboundWebhook request) {
    URI uri = URI.create(request.url().value());
    String path = uri.getRawPath() == null || uri.getRawPath().isEmpty()
        ? "/"
        : uri.getRawPath();
    return uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery();
  }
}
