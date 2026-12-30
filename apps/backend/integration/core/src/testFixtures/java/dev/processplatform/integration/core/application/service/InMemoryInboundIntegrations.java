package dev.processplatform.integration.core.application.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.InboundIntegrations;
import dev.processplatform.integration.core.domain.port.out.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * As integrações e os recibos em memória, com as condições das escritas do
 * DynamoDB (revisão, limite e recibo na mesma escrita) e uma falha ligada pelo
 * teste.
 */
public final class InMemoryInboundIntegrations
    implements
      InboundIntegrations,
      Receipts {

  private final Map<IntegrationId, InboundIntegration> integrations = new LinkedHashMap<>();
  private final List<IdempotencyReceipt> receipts = new ArrayList<>();
  private boolean failAdd;
  private Predicate<WorkspaceId> closed = workspace -> false;

  /**
   * NOTE: espelha a condição da marca na transação do DynamoDB, que só vale
   * para criar e alterar; as gravações do encerramento passam.
   */
  public void refuseWritesWhen(Predicate<WorkspaceId> deleted) {
    closed = deleted;
  }

  public void failAdd() {
    failAdd = true;
  }

  public void seed(InboundIntegration integration) {
    integrations.put(integration.id(), integration);
  }

  public InboundIntegration stored(IntegrationId id) {
    return integrations.get(id);
  }

  public void forget(IntegrationId id) {
    integrations.remove(id);
  }

  public int receiptCount() {
    return receipts.size();
  }

  @Override
  public Uni<List<InboundIntegration>> listIn(WorkspaceId workspace) {
    List<InboundIntegration> found = new ArrayList<>();
    for (InboundIntegration integration : integrations.values()) {
      if (integration.workspace().equals(workspace)) {
        found.add(integration);
      }
    }
    return Uni.createFrom().item(found);
  }

  @Override
  public Uni<InboundIntegration> find(WorkspaceId workspace, IntegrationId id) {
    InboundIntegration found = integrations.get(id);
    if (found == null || !found.workspace().equals(workspace)) {
      return Uni.createFrom().nullItem();
    }
    return Uni.createFrom().item(found);
  }

  @Override
  public Uni<InboundIntegration> findByClientId(String clientId) {
    for (InboundIntegration integration : integrations.values()) {
      if (integration.clientId().equals(clientId)) {
        return Uni.createFrom().item(integration);
      }
    }
    return Uni.createFrom().nullItem();
  }

  @Override
  public Uni<Void> add(InboundIntegration integration,
      IdempotencyReceipt receipt) {
    if (closed.test(integration.workspace())) {
      return Uni.createFrom()
          .failure(IntegrationError.workspaceDeletedOnWrite());
    }
    if (failAdd) {
      return Uni.createFrom()
          .failure(new IllegalStateException("falha ao gravar"));
    }
    long existing = integrations.values().stream()
        .filter(item -> item.workspace().equals(integration.workspace()))
        .count();
    if (existing >= InboundIntegration.MAX_PER_WORKSPACE) {
      return Uni.createFrom().failure(
          IntegrationError.inboundIntegrationLimitReached());
    }
    integrations.put(integration.id(), integration);
    receipts.add(receipt);
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<Void> change(InboundIntegration integration,
      long expectedRevision, IdempotencyReceipt receipt) {
    if (closed.test(integration.workspace())) {
      return Uni.createFrom()
          .failure(IntegrationError.workspaceDeletedOnWrite());
    }
    InboundIntegration stored = integrations.get(integration.id());
    if (stored.revision() != expectedRevision) {
      return Uni.createFrom().failure(IntegrationError.preconditionFailed());
    }
    integrations.put(integration.id(), integration);
    receipts.add(receipt);
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<Void> markRemoval(InboundIntegration integration,
      long expectedRevision) {
    InboundIntegration stored = integrations.get(integration.id());
    if (stored.revision() != expectedRevision) {
      return Uni.createFrom().failure(IntegrationError.preconditionFailed());
    }
    integrations.put(integration.id(), integration);
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<Void> disable(InboundIntegration next, long expectedRevision) {
    InboundIntegration stored = integrations.get(next.id());
    if (stored.revision() != expectedRevision) {
      return Uni.createFrom().failure(IntegrationError.preconditionFailed());
    }
    integrations.put(next.id(), next);
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<Void> markCredentialErased(InboundIntegration expected,
      Instant at) {
    InboundIntegration stored = integrations.get(expected.id());
    if (stored.revision() != expected.revision()) {
      return Uni.createFrom().failure(IntegrationError.preconditionFailed());
    }
    integrations.put(stored.id(), new InboundIntegration(stored.id(),
        stored.workspace(), stored.definition(), stored.clientId(),
        stored.revision(), stored.removalPending(), stored.createdBy(),
        stored.updatedBy(), stored.createdAt(), stored.updatedAt(), at));
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<Void> remove(InboundIntegration integration,
      IdempotencyReceipt receipt) {
    integrations.remove(integration.id());
    receipts.add(receipt);
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<IdempotencyReceipt> find(WorkspaceId workspace, PersonId actor,
      IdempotencyKey key, Instant now) {
    for (IdempotencyReceipt receipt : receipts) {
      if (receipt.workspace().equals(workspace) && receipt.actor().equals(actor)
          && receipt.key().equals(key) && receipt.expiresAt().isAfter(now)) {
        return Uni.createFrom().item(receipt);
      }
    }
    return Uni.createFrom().nullItem();
  }
}
