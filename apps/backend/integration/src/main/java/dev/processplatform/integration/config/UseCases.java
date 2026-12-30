package dev.processplatform.integration.config;

import java.util.Map;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.UUID;

import dev.processplatform.integration.core.application.service.AcceptInboundMessage;
import dev.processplatform.integration.core.application.service.ChangeInboundIntegration;
import dev.processplatform.integration.core.application.service.ChangeWebhook;
import dev.processplatform.integration.core.application.service.CreateInboundIntegration;
import dev.processplatform.integration.core.application.service.CreateWebhook;
import dev.processplatform.integration.core.application.service.DeletedWorkspaces;
import dev.processplatform.integration.core.application.service.FindActiveInboundClient;
import dev.processplatform.integration.core.application.service.ListDeliveries;
import dev.processplatform.integration.core.application.service.ListInboundIntegrations;
import dev.processplatform.integration.core.application.service.ListInboundReceptions;
import dev.processplatform.integration.core.application.service.ListWebhooks;
import dev.processplatform.integration.core.application.service.RedeliverDelivery;
import dev.processplatform.integration.core.application.service.RemoveInboundIntegration;
import dev.processplatform.integration.core.application.service.RemoveWebhook;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSecret;
import dev.processplatform.integration.core.domain.port.out.Grants;
import dev.processplatform.integration.core.domain.port.out.InboundAcceptances;
import dev.processplatform.integration.core.domain.port.out.InboundIntegrations;
import dev.processplatform.integration.core.domain.port.out.InboundReceptions;
import dev.processplatform.integration.core.domain.port.out.MachineClients;
import dev.processplatform.integration.core.domain.port.out.OrphanedMachineClients;
import dev.processplatform.integration.core.domain.port.out.Receipts;
import dev.processplatform.integration.core.domain.port.out.WebhookDeliveries;
import dev.processplatform.integration.core.domain.port.out.WebhookSecrets;
import dev.processplatform.integration.core.domain.port.out.WebhookSubscriptions;
import dev.processplatform.integration.core.domain.port.out.WorkspaceClosures;
import dev.processplatform.integration.core.domain.port.out.WorkspaceStatusQuery;
import dev.processplatform.integration.persistence.TableName;
import dev.processplatform.integration.persistence.WebhookSecretPrefix;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.rest.errors.AccessFailureCounter;
import dev.processplatform.rest.errors.RefusalCounter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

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

  @Produces
  TableName tableName() {
    return new TableName(config.tableName());
  }

  @Produces
  WebhookSecretPrefix webhookSecretPrefix() {
    return new WebhookSecretPrefix(config.webhooks().secretPrefix());
  }

  @Produces
  Clock clock() {
    return Clock.systemUTC();
  }

  /** A medida dos pedidos parados porque o access não respondeu. */
  @Produces
  @ApplicationScoped
  AccessFailureCounter accessFailures() {
    MetricLines metrics = MetricLines.ofThisApplication();
    return reason -> metrics.count(MetricLines.ACCESS_UNAVAILABLE, 1,
        Map.of("reason", reason));
  }

  /** A medida dos pedidos que a API responde com erro, por código. */
  @Produces
  @ApplicationScoped
  RefusalCounter refusals() {
    MetricLines metrics = MetricLines.ofThisApplication();
    return refusal -> metrics.count(MetricLines.REQUEST_REFUSALS, 1,
        refusal.properties());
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
      MachineClients clients, Clock clock, OrphanedMachineClients orphans) {
    return new CreateInboundIntegration(grants, integrations, receipts,
        new CreateInboundIntegration.ClientProvisioning(clients,
            config.ingestScope(), orphans),
        clock, () -> new IntegrationId(UUID.randomUUID().toString()));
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
      InboundAcceptances acceptances, Clock clock, WorkspaceClosures closures,
      WorkspaceStatusQuery status) {
    return new AcceptInboundMessage(findActiveClient, receptions, acceptances,
        clock, new DeletedWorkspaces(closures, status));
  }
}
