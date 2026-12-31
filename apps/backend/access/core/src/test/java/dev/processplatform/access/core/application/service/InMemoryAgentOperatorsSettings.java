package dev.processplatform.access.core.application.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.AgentOperators;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.AgentOperatorsSettings;
import dev.processplatform.idempotency.NewReceipt;

import io.smallrye.mutiny.Uni;

class InMemoryAgentOperatorsSettings
    implements
      AgentOperatorsSettings {

  InMemoryReceipts receipts;

  private final Map<WorkspaceId, AgentOperators> stored = new ConcurrentHashMap<>();

  @Override
  public Uni<AgentOperators> find(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> stored.getOrDefault(workspace,
        AgentOperators.neverSaved()));
  }

  @Override
  public Uni<AgentOperators> save(WorkspaceId workspace,
      AgentOperators settings, NewReceipt receipt) {
    return receipts.commit(receipt, Uni.createFrom().item(() -> {
      long current = stored
          .getOrDefault(workspace, AgentOperators.neverSaved()).version();
      if (current != settings.version()) {
        throw AccessError
            .preconditionFailed("A chave dos agentes mudou desde a leitura");
      }
      AgentOperators saved = settings.savedAs(current + 1);
      stored.put(workspace, saved);
      return saved;
    }));
  }
}
