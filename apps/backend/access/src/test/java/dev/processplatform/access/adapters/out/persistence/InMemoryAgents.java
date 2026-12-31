package dev.processplatform.access.adapters.out.persistence;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.AgentId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Agents;
import dev.processplatform.idempotency.NewReceipt;

import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@Mock
@ApplicationScoped
public class InMemoryAgents implements Agents {

  @Inject
  InMemoryReceipts receipts;

  @Inject
  InMemoryMemberships memberships;

  private final Map<WorkspaceId, Map<AgentId, Agent>> stored = new ConcurrentHashMap<>();
  private final AtomicReference<Supplier<Uni<?>>> afterListing = new AtomicReference<>();

  /**
   * NOTE: o pedido informado roda depois da próxima listagem e antes de quem
   * listou seguir, como um pedido simultâneo.
   */
  public void afterNextListing(Supplier<Uni<?>> concurrent) {
    afterListing.set(concurrent);
  }

  @Override
  public Uni<List<Agent>> in(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> List.copyOf(of(workspace).values()))
        .call(listed -> concurrently());
  }

  @Override
  public Uni<Agent> find(WorkspaceId workspace, AgentId id) {
    return Uni.createFrom().item(() -> of(workspace).get(id));
  }

  @Override
  public Uni<Agent> add(WorkspaceId workspace, Agent agent,
      NewReceipt receipt) {
    return receipts.commit(receipt, Uni.createFrom().item(() -> {
      requireFreeName(workspace, agent);
      memberships.markSupervisor(workspace, agent.supervisor());
      return store(workspace, agent);
    }));
  }

  @Override
  public Uni<Agent> replace(WorkspaceId workspace, Agent read, Agent changed,
      NewReceipt receipt) {
    return receipts.commit(receipt, Uni.createFrom().item(() -> {
      requireCurrentVersion(workspace, changed);
      requireFreeName(workspace, changed);
      if (!read.supervisor().equals(changed.supervisor())) {
        memberships.markSupervisor(workspace, changed.supervisor());
      }
      return store(workspace, changed);
    }));
  }

  /** O agente semeado pelo teste, sem recibo nem marca. */
  public Agent seed(WorkspaceId workspace, Agent agent) {
    return store(workspace, agent);
  }

  private Uni<?> concurrently() {
    Supplier<Uni<?>> concurrent = afterListing.getAndSet(null);
    return concurrent == null ? Uni.createFrom().voidItem() : concurrent.get();
  }

  private Agent store(WorkspaceId workspace, Agent agent) {
    Agent saved = agent.savedAs(agent.version() + 1);
    of(workspace).put(saved.id(), saved);
    return saved;
  }

  private void requireCurrentVersion(WorkspaceId workspace, Agent agent) {
    Agent current = of(workspace).get(agent.id());
    if (current == null || current.version() != agent.version()) {
      throw AccessError
          .preconditionFailed("O agente mudou desde a leitura");
    }
  }

  private void requireFreeName(WorkspaceId workspace, Agent agent) {
    boolean taken = of(workspace).values().stream()
        .filter(other -> !other.id().equals(agent.id()))
        .anyMatch(
            other -> other.normalizedName().equals(agent.normalizedName()));
    if (taken) {
      throw AccessError.agentNameTaken("Outro agente já tem esse nome");
    }
  }

  private Map<AgentId, Agent> of(WorkspaceId workspace) {
    return stored.computeIfAbsent(workspace, id -> new ConcurrentHashMap<>());
  }
}
