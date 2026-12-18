package dev.playground.integration.consumer.config;

import dev.playground.integration.consumer.adapters.out.http.DestinationGuard;
import dev.playground.integration.consumer.adapters.out.http.VertxWebhookSender;
import dev.playground.integration.core.application.service.AttemptDelivery;
import dev.playground.integration.core.application.service.FanOutEvent;
import dev.playground.integration.core.application.service.SweepDueDeliveries;
import dev.playground.integration.core.domain.port.out.DeliveryQueue;
import dev.playground.integration.core.domain.port.out.WebhookDeliveries;
import dev.playground.integration.core.domain.port.out.WebhookSecrets;
import dev.playground.integration.core.domain.port.out.WebhookSender;
import dev.playground.integration.core.domain.port.out.WebhookSubscriptions;
import dev.playground.integration.persistence.TableName;
import dev.playground.integration.persistence.WebhookSecretPrefix;
import io.vertx.core.Vertx;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.time.Clock;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import dev.playground.outbox.OutboxSettings;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * A raiz de composição do consumidor: os nomes da configuração viram os
 * objetos do contrato, e os casos de uso recebem as portas já ligadas aos
 * adaptadores.
 *
 * <p>
 * WHY: a lista de destinos liberados é lida daqui e a proteção de destino a
 * recebe pronta, sem consultar a etapa em outro lugar. A etapa vem do ambiente
 * (STAGE), e só a etapa {@code local} aceita destino fora da conferência.
 */
@ApplicationScoped
public class UseCases {

  // WHY: lê a configuração na partida, então o erro de configuração sai cedo.
  @Produces
  @Singleton
  public TableName tableName(
      @ConfigProperty(name = "integration.table-name") String name) {
    return new TableName(name);
  }

  // WHY: lê a configuração na partida, então o erro de configuração sai cedo.
  @Produces
  @Singleton
  public WebhookSecretPrefix webhookSecretPrefix(
      @ConfigProperty(
          name = "integration.webhooks.secret-prefix") String prefix) {
    return new WebhookSecretPrefix(prefix);
  }

  // WHY: Clock é tipo do JDK, e o relógio do sistema é único e sem estado.
  @Produces
  @Singleton
  public Clock clock() {
    return Clock.systemUTC();
  }

  /**
   * WHY: o publicador e a varredura leem a tabela do serviço e publicam no
   * barramento de domínio; a raiz de composição é a única que vê os dois nomes.
   */
  // WHY: lê a configuração na partida, então o erro de configuração sai cedo.
  @Produces
  @Singleton
  public OutboxSettings outboxSettings(
      @ConfigProperty(name = "integration.table-name") String tableName,
      @ConfigProperty(
          name = "integration.domain-bus-arn") String domainBusArn) {
    return new OutboxSettings(tableName, domainBusArn);
  }

  // WHY: o Vertx é fechado por @Disposes na parada, e a instância é única.
  @Produces
  @Singleton
  public Vertx vertx() {
    return Vertx.vertx();
  }

  public void closeVertx(@Disposes Vertx vertx) {
    vertx.close();
  }

  @Produces
  @ApplicationScoped
  public DestinationGuard destinationGuard(Vertx vertx,
      @ConfigProperty(name = "STAGE") Optional<String> stage,
      @ConfigProperty(
          name = "WEBHOOK_LOCAL_ALLOWLIST") Optional<String> allowlist) {
    return DestinationGuard.of(vertx, stage.orElse(""),
        entries(allowlist.orElse("")));
  }

  @Produces
  @ApplicationScoped
  public WebhookSender webhookSender(Vertx vertx, DestinationGuard guard) {
    return new VertxWebhookSender(vertx, guard);
  }

  @Produces
  @ApplicationScoped
  public FanOutEvent fanOutEvent(WebhookSubscriptions subscriptions,
      WebhookDeliveries deliveries, DeliveryQueue queue, Clock clock) {
    return new FanOutEvent(subscriptions, deliveries, queue, clock);
  }

  @Produces
  @ApplicationScoped
  public AttemptDelivery attemptDelivery(WebhookDeliveries deliveries,
      WebhookSubscriptions subscriptions, WebhookSecrets secrets,
      WebhookSender sender, Clock clock) {
    return new AttemptDelivery(deliveries, subscriptions, secrets, sender,
        clock, () -> ThreadLocalRandom.current().nextDouble());
  }

  @Produces
  @ApplicationScoped
  public SweepDueDeliveries sweepDueDeliveries(WebhookDeliveries deliveries,
      DeliveryQueue queue, Clock clock) {
    return new SweepDueDeliveries(deliveries, queue, clock,
        SweepDueDeliveries.DEFAULT_LIMIT);
  }

  private static Set<String> entries(String raw) {
    return Arrays.stream(raw.split(","))
        .map(String::strip)
        .filter(entry -> !entry.isEmpty())
        .collect(Collectors.toUnmodifiableSet());
  }
}
