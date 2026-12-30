package dev.processplatform.integration.core.application.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

import dev.processplatform.integration.core.IntegrationError;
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
import io.smallrye.mutiny.Uni;

/**
 * As quatro portas de dados em memória, com as condições das escritas
 * condicionais do DynamoDB (revisão, estado aberto e limite) e falhas que o
 * teste liga.
 */
public final class InMemoryWebhooks
    implements
      WebhookSubscriptions,
      WebhookDeliveries,
      Receipts,
      WebhookSecrets {

  private final Map<String, WebhookSubscription> subscriptions = new LinkedHashMap<>();
  private final Map<String, WebhookDelivery> deliveries = new LinkedHashMap<>();
  private final Map<String, IdempotencyReceipt> receipts = new HashMap<>();
  private final Map<String, WebhookSecret> secrets = new HashMap<>();
  private int limit = WebhookSubscription.MAX_PER_WORKSPACE;
  private boolean failSecretStore;
  private boolean failSecretRemove;
  private boolean failAdd;
  private Predicate<WorkspaceId> closed = workspace -> false;

  /**
   * NOTE: espelha a condição da marca na transação do DynamoDB, que só vale
   * para criar e alterar; as gravações do encerramento passam.
   */
  public void refuseWritesWhen(Predicate<WorkspaceId> deleted) {
    closed = deleted;
  }

  public void failSecretStore() {
    failSecretStore = true;
  }

  public void failSecretRemove() {
    failSecretRemove = true;
  }

  public void failAdd() {
    failAdd = true;
  }

  public void limitTo(int newLimit) {
    limit = newLimit;
  }

  public void clear() {
    subscriptions.clear();
    deliveries.clear();
    receipts.clear();
    secrets.clear();
    closed = workspace -> false;
    limit = WebhookSubscription.MAX_PER_WORKSPACE;
    stopFailing();
  }

  public void stopFailing() {
    failSecretStore = false;
    failSecretRemove = false;
    failAdd = false;
  }

  public void seed(WebhookSubscription subscription) {
    subscriptions.put(key(subscription.workspace(), subscription.id()),
        subscription);
  }

  public void seed(WebhookDelivery delivery) {
    deliveries.put(deliveryKey(delivery.workspace(), delivery.webhook(),
        delivery.id()), delivery);
  }

  public Optional<WebhookSubscription> subscription(WorkspaceId workspace,
      WebhookId id) {
    return Optional.ofNullable(subscriptions.get(key(workspace, id)));
  }

  public Optional<WebhookDelivery> delivery(WorkspaceId workspace,
      WebhookId webhook, DeliveryId id) {
    return Optional.ofNullable(
        deliveries.get(deliveryKey(workspace, webhook, id)));
  }

  public Optional<WebhookSecret> secret(WorkspaceId workspace, WebhookId id) {
    return Optional.ofNullable(secrets.get(key(workspace, id)));
  }

  public int secretCount() {
    return secrets.size();
  }

  public int receiptCount() {
    return receipts.size();
  }

  @Override
  public Uni<List<WebhookSubscription>> listIn(WorkspaceId workspace) {
    List<WebhookSubscription> found = new ArrayList<>();
    for (WebhookSubscription subscription : subscriptions.values()) {
      if (subscription.workspace().equals(workspace)) {
        found.add(subscription);
      }
    }
    return Uni.createFrom().item(found);
  }

  @Override
  public Uni<WebhookSubscription> find(WorkspaceId workspace, WebhookId id) {
    return Uni.createFrom().item(subscriptions.get(key(workspace, id)));
  }

  @Override
  public Uni<Void> add(WebhookSubscription subscription,
      IdempotencyReceipt receipt) {
    if (closed.test(subscription.workspace())) {
      return Uni.createFrom()
          .failure(IntegrationError.workspaceDeletedOnWrite());
    }
    if (failAdd) {
      return Uni.createFrom().failure(new IllegalStateException("add"));
    }
    if (countIn(subscription.workspace()) >= limit) {
      return Uni.createFrom().failure(IntegrationError.limitReached(limit));
    }
    seed(subscription);
    putReceipt(receipt);
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<Void> change(WebhookSubscription subscription,
      long expectedRevision, IdempotencyReceipt receipt) {
    if (closed.test(subscription.workspace())) {
      return Uni.createFrom()
          .failure(IntegrationError.workspaceDeletedOnWrite());
    }
    WebhookSubscription current = subscriptions.get(
        key(subscription.workspace(), subscription.id()));
    if (current == null) {
      return Uni.createFrom().failure(IntegrationError.notFound());
    }
    if (current.revision() != expectedRevision) {
      return Uni.createFrom()
          .failure(IntegrationError.preconditionFailed());
    }
    seed(subscription);
    putReceipt(receipt);
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<Void> markRemoval(WebhookSubscription subscription,
      long expectedRevision) {
    WebhookSubscription current = subscriptions.get(
        key(subscription.workspace(), subscription.id()));
    if (current == null) {
      return Uni.createFrom().failure(IntegrationError.notFound());
    }
    if (current.revision() != expectedRevision) {
      return Uni.createFrom()
          .failure(IntegrationError.preconditionFailed());
    }
    seed(subscription);
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<Void> disable(WebhookSubscription next, long expectedRevision) {
    WebhookSubscription current = subscriptions.get(
        key(next.workspace(), next.id()));
    if (current == null) {
      return Uni.createFrom().failure(IntegrationError.notFound());
    }
    if (current.revision() != expectedRevision) {
      return Uni.createFrom()
          .failure(IntegrationError.preconditionFailed());
    }
    seed(next);
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<Void> remove(WebhookSubscription subscription,
      IdempotencyReceipt receipt) {
    String key = key(subscription.workspace(), subscription.id());
    if (!subscriptions.containsKey(key)) {
      return Uni.createFrom().failure(IntegrationError.notFound());
    }
    subscriptions.remove(key);
    putReceipt(receipt);
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<DeliveryPage> page(WorkspaceId workspace, WebhookId webhook,
      String cursor, int pageSize) {
    List<WebhookDelivery> sorted = new ArrayList<>();
    for (WebhookDelivery delivery : deliveries.values()) {
      if (delivery.workspace().equals(workspace)
          && delivery.webhook().equals(webhook)) {
        sorted.add(delivery);
      }
    }
    sorted.sort(Comparator.comparing(
        (WebhookDelivery delivery) -> delivery.id().value()).reversed());
    List<WebhookDelivery> after = new ArrayList<>();
    for (WebhookDelivery delivery : sorted) {
      if (cursor == null || cursor.isEmpty()
          || delivery.id().value().compareTo(cursor) < 0) {
        after.add(delivery);
      }
    }
    int end = Math.min(pageSize, after.size());
    List<WebhookDelivery> items = after.subList(0, end);
    String next = end < after.size() && end > 0
        ? items.get(end - 1).id().value()
        : "";
    return Uni.createFrom().item(new DeliveryPage(items, next));
  }

  @Override
  public Uni<WebhookDelivery> find(WorkspaceId workspace, WebhookId webhook,
      DeliveryId id) {
    return Uni.createFrom().item(
        deliveries.get(deliveryKey(workspace, webhook, id)));
  }

  @Override
  public Uni<Void> reschedule(WebhookDelivery redelivery,
      IdempotencyReceipt receipt) {
    String key = deliveryKey(redelivery.workspace(), redelivery.webhook(),
        redelivery.id());
    WebhookDelivery current = deliveries.get(key);
    if (current == null) {
      return Uni.createFrom().failure(IntegrationError.notFound());
    }
    if (current.state().isOpen()) {
      return Uni.createFrom()
          .failure(IntegrationError.deliveryInProgress());
    }
    deliveries.put(key, redelivery);
    putReceipt(receipt);
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<IdempotencyReceipt> find(WorkspaceId workspace, PersonId actor,
      IdempotencyKey key, Instant now) {
    IdempotencyReceipt receipt = receipts.get(receiptKey(workspace, actor,
        key));
    if (receipt == null || !receipt.expiresAt().isAfter(now)) {
      return Uni.createFrom().nullItem();
    }
    return Uni.createFrom().item(receipt);
  }

  @Override
  public Uni<String> store(WorkspaceId workspace, WebhookId webhook,
      WebhookSecret secret) {
    if (failSecretStore) {
      return Uni.createFrom().failure(new IllegalStateException("store"));
    }
    secrets.put(key(workspace, webhook), secret);
    return Uni.createFrom()
        .item("process-platform/test/" + workspace.value() + "/"
            + webhook.value());
  }

  @Override
  public Uni<Void> remove(WorkspaceId workspace, WebhookId webhook) {
    if (failSecretRemove) {
      return Uni.createFrom().failure(new IllegalStateException("remove"));
    }
    secrets.remove(key(workspace, webhook));
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<WebhookSecret> read(WorkspaceId workspace, WebhookId webhook) {
    return Uni.createFrom().item(secrets.get(key(workspace, webhook)));
  }

  @Override
  public Uni<Boolean> createIfAbsent(WebhookDelivery delivery) {
    String key = deliveryKey(delivery.workspace(), delivery.webhook(),
        delivery.id());
    if (deliveries.containsKey(key)) {
      return Uni.createFrom().item(false);
    }
    deliveries.put(key, delivery);
    return Uni.createFrom().item(true);
  }

  @Override
  public Uni<Boolean> replace(WebhookDelivery expected, WebhookDelivery next) {
    String key = deliveryKey(expected.workspace(), expected.webhook(),
        expected.id());
    WebhookDelivery current = deliveries.get(key);
    boolean same = current != null
        && current.state() == expected.state()
        && current.attempts() == expected.attempts()
        && Objects.equals(current.nextAttemptAt(), expected.nextAttemptAt());
    if (same) {
      deliveries.put(key, next);
    }
    return Uni.createFrom().item(same);
  }

  @Override
  public Uni<List<WebhookDelivery>> due(Instant now, int limit) {
    return Uni.createFrom().item(deliveries.values().stream()
        .filter(delivery -> delivery.state().isOpen())
        .filter(delivery -> !delivery.nextAttemptAt().isAfter(now))
        .sorted(Comparator.comparing(WebhookDelivery::nextAttemptAt))
        .limit(limit)
        .toList());
  }

  private void putReceipt(IdempotencyReceipt receipt) {
    receipts.put(
        receiptKey(receipt.workspace(), receipt.actor(), receipt.key()),
        receipt);
  }

  private int countIn(WorkspaceId workspace) {
    int count = 0;
    for (WebhookSubscription subscription : subscriptions.values()) {
      if (subscription.workspace().equals(workspace)) {
        count++;
      }
    }
    return count;
  }

  private static String key(WorkspaceId workspace, WebhookId id) {
    return workspace.value() + "|" + id.value();
  }

  private static String deliveryKey(WorkspaceId workspace, WebhookId webhook,
      DeliveryId id) {
    return workspace.value() + "|" + webhook.value() + "|" + id.value();
  }

  private static String receiptKey(WorkspaceId workspace, PersonId actor,
      IdempotencyKey key) {
    return workspace.value() + "|" + actor.value() + "|" + key.value();
  }
}
