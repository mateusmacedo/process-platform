package dev.processplatform.integration.adapters.in.rest;

import java.time.Instant;
import java.util.List;

import dev.processplatform.integration.core.application.service.InMemoryWebhooks;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryPage;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSecret;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.Receipts;
import dev.processplatform.integration.core.domain.port.out.WebhookDeliveries;
import dev.processplatform.integration.core.domain.port.out.WebhookSecrets;
import dev.processplatform.integration.core.domain.port.out.WebhookSubscriptions;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * As portas de dados dos testes de rota, sobre o fake em memória do núcleo.
 * Entra
 * no lugar dos adaptadores do DynamoDB e do Secrets Manager; o teste do Floci
 * cobre os adaptadores reais.
 */
@Mock
@ApplicationScoped
public class InMemoryWebhookStore
    implements
      WebhookSubscriptions,
      WebhookDeliveries,
      Receipts,
      WebhookSecrets {

  private final InMemoryWebhooks store = new InMemoryWebhooks();

  /**
   * WHY: a criação de integração de entrada grava o recibo no fake do
   * armazenamento
   * de integrações, e a repetição precisa achá-lo pela mesma porta
   * {@code Receipts}.
   */
  @Inject
  InMemoryInboundStore inbound;

  public void clear() {
    store.clear();
  }

  public InMemoryWebhooks fake() {
    return store;
  }

  @Override
  public Uni<List<WebhookSubscription>> listIn(WorkspaceId workspace) {
    return store.listIn(workspace);
  }

  @Override
  public Uni<WebhookSubscription> find(WorkspaceId workspace, WebhookId id) {
    return store.find(workspace, id);
  }

  @Override
  public Uni<Void> add(WebhookSubscription subscription,
      IdempotencyReceipt receipt) {
    return store.add(subscription, receipt);
  }

  @Override
  public Uni<Void> change(WebhookSubscription subscription,
      long expectedRevision, IdempotencyReceipt receipt) {
    return store.change(subscription, expectedRevision, receipt);
  }

  @Override
  public Uni<Void> disable(WebhookSubscription next, long expectedRevision) {
    return store.disable(next, expectedRevision);
  }

  @Override
  public Uni<Void> markRemoval(WebhookSubscription subscription,
      long expectedRevision) {
    return store.markRemoval(subscription, expectedRevision);
  }

  @Override
  public Uni<Void> remove(WebhookSubscription subscription,
      IdempotencyReceipt receipt) {
    return store.remove(subscription, receipt);
  }

  @Override
  public Uni<DeliveryPage> page(WorkspaceId workspace, WebhookId webhook,
      String cursor, int limit) {
    return store.page(workspace, webhook, cursor, limit);
  }

  @Override
  public Uni<WebhookDelivery> find(WorkspaceId workspace, WebhookId webhook,
      DeliveryId id) {
    return store.find(workspace, webhook, id);
  }

  @Override
  public Uni<Void> reschedule(WebhookDelivery redelivery,
      IdempotencyReceipt receipt) {
    return store.reschedule(redelivery, receipt);
  }

  @Override
  public Uni<Boolean> createIfAbsent(WebhookDelivery delivery) {
    return store.createIfAbsent(delivery);
  }

  @Override
  public Uni<Boolean> replace(WebhookDelivery expected, WebhookDelivery next) {
    return store.replace(expected, next);
  }

  @Override
  public Uni<List<WebhookDelivery>> due(Instant now, int limit) {
    return store.due(now, limit);
  }

  @Override
  public Uni<WebhookSecret> read(WorkspaceId workspace, WebhookId webhook) {
    return store.read(workspace, webhook);
  }

  @Override
  public Uni<IdempotencyReceipt> find(WorkspaceId workspace, PersonId actor,
      IdempotencyKey key, Instant now) {
    return store.find(workspace, actor, key, now)
        .onItem().ifNull().switchTo(() -> inbound.findReceipt(workspace, actor,
            key, now));
  }

  @Override
  public Uni<String> store(WorkspaceId workspace, WebhookId webhook,
      WebhookSecret secret) {
    return store.store(workspace, webhook, secret);
  }

  @Override
  public Uni<Void> remove(WorkspaceId workspace, WebhookId webhook) {
    return store.remove(workspace, webhook);
  }
}
