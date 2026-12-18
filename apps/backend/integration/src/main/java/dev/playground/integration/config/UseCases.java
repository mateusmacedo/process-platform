package dev.playground.integration.config;

import dev.playground.integration.core.application.service.AcceptInboundMessage;
import dev.playground.integration.core.application.service.ChangeInboundIntegration;
import dev.playground.integration.core.application.service.FindActiveInboundClient;
import dev.playground.integration.core.application.service.ChangeWebhook;
import dev.playground.integration.core.application.service.CreateInboundIntegration;
import dev.playground.integration.core.application.service.CreateWebhook;
import dev.playground.integration.core.application.service.ListDeliveries;
import dev.playground.integration.core.application.service.ListInboundIntegrations;
import dev.playground.integration.core.application.service.ListInboundReceptions;
import dev.playground.integration.core.application.service.ListWebhooks;
import dev.playground.integration.core.application.service.RedeliverDelivery;
import dev.playground.integration.core.application.service.RemoveInboundIntegration;
import dev.playground.integration.core.application.service.RemoveWebhook;
import dev.playground.integration.core.domain.model.IntegrationId;
import dev.playground.integration.core.domain.model.WebhookId;
import dev.playground.integration.core.domain.model.WebhookSecret;
import dev.playground.integration.core.domain.port.out.Grants;
import dev.playground.integration.core.domain.port.out.InboundIntegrations;
import dev.playground.integration.core.domain.port.out.InboundReceptions;
import dev.playground.integration.core.domain.port.out.MachineClients;
import dev.playground.integration.core.domain.port.out.Receipts;
import dev.playground.integration.core.domain.port.out.WebhookDeliveries;
import dev.playground.integration.core.domain.port.out.WebhookSecrets;
import dev.playground.integration.core.domain.port.out.InboundAcceptances;
import dev.playground.integration.core.domain.port.out.WebhookSubscriptions;
import dev.playground.integration.persistence.TableName;
import dev.playground.integration.persistence.WebhookSecretPrefix;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.UUID;

/**
 * A raiz de composição: liga os casos de uso do núcleo, que não conhece CDI, às
 * portas e aos adaptadores, e lê a configuração do serviço.
 */
@ApplicationScoped
public class UseCases {

  private static final SecureRandom RANDOM = new SecureRandom();

  private final IntegrationConfig config;

  UseCases(IntegrationConfig config) {
    this.config = config;
  }

  // WHY: lê a configuração na partida, então o erro de configuração sai cedo.
  @Produces
  @Singleton
  TableName tableName() {
    return new TableName(config.tableName());
  }

  // WHY: lê a configuração na partida, então o erro de configuração sai cedo.
  @Produces
  @Singleton
  WebhookSecretPrefix webhookSecretPrefix() {
    return new WebhookSecretPrefix(config.webhooks().secretPrefix());
  }

  // WHY: Clock é tipo do JDK, e o relógio do sistema é único e sem estado.
  @Produces
  @Singleton
  Clock clock() {
    return Clock.systemUTC();
  }

  @Produces
  @ApplicationScoped
  ListWebhooks listWebhooks(Grants grants, WebhookSubscriptions subscriptions) {
    return new ListWebhooks(grants, subscriptions);
  }

  @Produces
  @ApplicationScoped
  CreateWebhook createWebhook(Grants grants, WebhookSubscriptions subscriptions,
      Receipts receipts, WebhookSecrets secrets, Clock clock) {
    return new CreateWebhook(grants, subscriptions, receipts, secrets, clock,
        config.webhooks().plainHttp(),
        new CreateWebhook.Generators(() -> new WebhookId(
            UUID.randomUUID().toString()),
            () -> WebhookSecret.generate(RANDOM)));
  }

  @Produces
  @ApplicationScoped
  ChangeWebhook changeWebhook(Grants grants, WebhookSubscriptions subscriptions,
      Receipts receipts, Clock clock) {
    return new ChangeWebhook(grants, subscriptions, receipts, clock,
        config.webhooks().plainHttp());
  }

  @Produces
  @ApplicationScoped
  RemoveWebhook removeWebhook(Grants grants, WebhookSubscriptions subscriptions,
      Receipts receipts, WebhookSecrets secrets, Clock clock) {
    return new RemoveWebhook(grants, subscriptions, receipts, secrets, clock);
  }

  @Produces
  @ApplicationScoped
  ListInboundIntegrations listInboundIntegrations(Grants grants,
      InboundIntegrations integrations) {
    return new ListInboundIntegrations(grants, integrations);
  }

  @Produces
  @ApplicationScoped
  CreateInboundIntegration createInboundIntegration(Grants grants,
      InboundIntegrations integrations, Receipts receipts,
      MachineClients clients, Clock clock) {
    return new CreateInboundIntegration(grants, integrations, receipts, clients,
        clock, () -> new IntegrationId(UUID.randomUUID().toString()),
        config.ingestScope());
  }

  @Produces
  @ApplicationScoped
  ChangeInboundIntegration changeInboundIntegration(Grants grants,
      InboundIntegrations integrations, Receipts receipts, Clock clock) {
    return new ChangeInboundIntegration(grants, integrations, receipts, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveInboundIntegration removeInboundIntegration(Grants grants,
      InboundIntegrations integrations, Receipts receipts,
      MachineClients clients, Clock clock) {
    return new RemoveInboundIntegration(grants, integrations, receipts, clients,
        clock);
  }

  @Produces
  @ApplicationScoped
  ListInboundReceptions listInboundReceptions(Grants grants,
      InboundIntegrations integrations, InboundReceptions receptions) {
    return new ListInboundReceptions(grants, integrations, receptions);
  }

  @Produces
  @ApplicationScoped
  ListDeliveries listDeliveries(Grants grants,
      WebhookSubscriptions subscriptions, WebhookDeliveries deliveries) {
    return new ListDeliveries(grants, subscriptions, deliveries);
  }

  @Produces
  @ApplicationScoped
  RedeliverDelivery redeliverDelivery(Grants grants,
      WebhookSubscriptions subscriptions, WebhookDeliveries deliveries,
      Receipts receipts, Clock clock) {
    return new RedeliverDelivery(grants, subscriptions, deliveries, receipts,
        clock);
  }

  @Produces
  @ApplicationScoped
  FindActiveInboundClient findActiveInboundClient(
      InboundIntegrations integrations) {
    return new FindActiveInboundClient(integrations);
  }

  @Produces
  @ApplicationScoped
  AcceptInboundMessage acceptInboundMessage(
      FindActiveInboundClient findActiveClient, InboundReceptions receptions,
      InboundAcceptances acceptances, Clock clock) {
    return new AcceptInboundMessage(findActiveClient, receptions, acceptances,
        clock);
  }
}
