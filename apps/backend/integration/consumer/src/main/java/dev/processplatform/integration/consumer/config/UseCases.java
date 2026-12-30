package dev.processplatform.integration.consumer.config;

import java.time.Clock;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import dev.processplatform.integration.consumer.adapters.out.http.DestinationGuard;
import dev.processplatform.integration.consumer.adapters.out.http.VertxWebhookSender;
import dev.processplatform.integration.core.application.service.AttemptDelivery;
import dev.processplatform.integration.core.application.service.DeletedWorkspaces;
import dev.processplatform.integration.core.application.service.FanOutEvent;
import dev.processplatform.integration.core.application.service.ShutDownWorkspace;
import dev.processplatform.integration.core.application.service.SweepDueDeliveries;
import dev.processplatform.integration.core.domain.port.out.DeliveryQueue;
import dev.processplatform.integration.core.domain.port.out.InboundIntegrations;
import dev.processplatform.integration.core.domain.port.out.MachineClientRemoval;
import dev.processplatform.integration.core.domain.port.out.WebhookDeliveries;
import dev.processplatform.integration.core.domain.port.out.WebhookSecrets;
import dev.processplatform.integration.core.domain.port.out.WebhookSender;
import dev.processplatform.integration.core.domain.port.out.WebhookSubscriptions;
import dev.processplatform.integration.core.domain.port.out.WorkspaceClosures;
import dev.processplatform.integration.core.domain.port.out.WorkspaceStatusQuery;
import dev.processplatform.integration.persistence.TableName;
import dev.processplatform.integration.persistence.WebhookSecretPrefix;
import dev.processplatform.outbox.OutboxSettings;
import io.vertx.core.Vertx;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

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

  @Produces
  public TableName tableName(
      @ConfigProperty(name = "integration.table-name") String name) {
    return new TableName(name);
  }

  @Produces
  public WebhookSecretPrefix webhookSecretPrefix(
      @ConfigProperty(
          name = "integration.webhooks.secret-prefix") String prefix) {
    return new WebhookSecretPrefix(prefix);
  }

  @Produces
  public Clock clock() {
    return Clock.systemUTC();
  }

  /**
   * WHY: o publicador e a varredura leem a tabela do serviço e publicam no
   * barramento de domínio; a raiz de composição é a única que vê os dois nomes.
   */
  @Produces
  public OutboxSettings outboxSettings(
      @ConfigProperty(name = "integration.table-name") String tableName,
      @ConfigProperty(
          name = "integration.domain-bus-arn") String domainBusArn) {
    return new OutboxSettings(tableName, domainBusArn);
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
      WebhookSender sender, Clock clock, WorkspaceClosures closures,
      WorkspaceStatusQuery status) {
    return new AttemptDelivery(deliveries, subscriptions, secrets, sender,
        clock, () -> ThreadLocalRandom.current().nextDouble(),
        new DeletedWorkspaces(closures, status));
  }

  @Produces
  @ApplicationScoped
  public ShutDownWorkspace shutDownWorkspace(WorkspaceClosures closures,
      InboundIntegrations integrations, MachineClientRemoval clients,
      WebhookSubscriptions subscriptions, Clock clock) {
    return new ShutDownWorkspace(closures, integrations, clients,
        subscriptions, clock);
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
