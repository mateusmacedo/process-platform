package dev.processplatform.integration.consumer.adapters.out.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.OutboundWebhook;
import dev.processplatform.integration.core.domain.model.SendResult;
import dev.processplatform.integration.core.domain.model.WebhookUrl;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Vertx;
import io.vertx.core.http.HttpClientOptions;
import io.vertx.core.http.HttpServer;
import io.vertx.core.http.HttpServerOptions;
import io.vertx.core.http.HttpServerRequest;

/**
 * Prova, com um servidor HTTPS de verdade, que a conexão vai ao endereço
 * conferido e que a identidade do destino é o nome, e não o IP.
 *
 * <p>
 * WHY: o certificado de teste é âncora de confiança só pela costura do sender;
 * a verificação do nome continua ligada, como em produção. O servidor liga o
 * SNI para o teste conseguir ler o nome pedido no handshake.
 */
class VertxWebhookSenderTlsTest {

  private static final String NAME = "receiver.test";
  private static final String PINNED_ADDRESS = "127.0.0.1";
  private static final Duration WAIT = Duration.ofSeconds(20);

  private final Vertx vertx = Vertx.vertx();
  private final AtomicReference<String> serverNameSeen = new AtomicReference<>();
  private final AtomicReference<String> hostSeen = new AtomicReference<>();

  @AfterEach
  void closeVertx() throws Exception {
    vertx.close().toCompletionStage().toCompletableFuture()
        .get(10, TimeUnit.SECONDS);
  }

  @Test
  void connectsToThePinnedAddressAndPresentsTheNameInSniAndHost()
      throws Exception {
    TestTlsCertificate certificate = TestTlsCertificate.issuedFor(NAME);
    HttpServer server = startTlsServer(certificate);
    VertxWebhookSender sender = senderTrusting(certificate);

    SendResult result = send(sender, server.actualPort());

    assertEquals(new SendResult.Responded(200, "ok"), result);
    assertEquals(NAME, serverNameSeen.get());
    assertEquals(NAME + ":" + server.actualPort(), hostSeen.get());
  }

  @Test
  void verifiesTheCertificateAgainstTheNameNotTheAddress() throws Exception {
    TestTlsCertificate otherName = TestTlsCertificate.issuedFor("outro.test");
    HttpServer server = startTlsServer(otherName);
    VertxWebhookSender sender = senderTrusting(otherName);

    SendResult result = send(sender, server.actualPort());

    assertInstanceOf(SendResult.Failed.class, result);
  }

  @Test
  void acceptsACertificateIssuedForTheDestinationName() throws Exception {
    TestTlsCertificate certificate = TestTlsCertificate.issuedFor(NAME);
    HttpServer server = startTlsServer(certificate);
    VertxWebhookSender sender = senderTrusting(certificate);

    assertEquals(new SendResult.Responded(200, "ok"),
        send(sender, server.actualPort()));
  }

  private HttpServer startTlsServer(TestTlsCertificate certificate)
      throws Exception {
    return vertx.createHttpServer(new HttpServerOptions().setSsl(true)
        .setSni(true).setKeyCertOptions(certificate.keyCertOptions()))
        .requestHandler(this::answer)
        .listen(0, PINNED_ADDRESS)
        .toCompletionStage().toCompletableFuture()
        .get(10, TimeUnit.SECONDS);
  }

  private void answer(HttpServerRequest request) {
    serverNameSeen.set(request.connection().indicatedServerName());
    hostSeen.set(request.getHeader("host"));
    request.response().end("ok");
  }

  private VertxWebhookSender senderTrusting(TestTlsCertificate trusted) {
    HttpClientOptions options = VertxWebhookSender.productionOptions()
        .setTrustOptions(trusted.trustOptions());
    return new VertxWebhookSender(vertx, new DestinationGuard(
        host -> Uni.createFrom().failure(
            new IllegalStateException("o resolvedor não deve ser consultado")),
        false, Set.of()), options);
  }

  private SendResult send(VertxWebhookSender sender, int port) {
    OutboundWebhook request = new OutboundWebhook(
        new WebhookUrl("https://" + NAME + ":" + port + "/in"), "msg-1",
        1700000000L, "v1,abc", "{}");
    return sender.exchange(request, new DestinationGuard.Pinned(NAME, port,
        true, PINNED_ADDRESS)).await().atMost(WAIT);
  }
}
