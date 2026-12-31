package dev.processplatform.access.adapters.out.persistence;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.AgentOperators;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.AgentOperatorsSettings;
import dev.processplatform.idempotency.NewReceipt;

import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@Mock
@ApplicationScoped
public class InMemoryAgentOperatorsSettings
    implements
      AgentOperatorsSettings {

  @Inject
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
