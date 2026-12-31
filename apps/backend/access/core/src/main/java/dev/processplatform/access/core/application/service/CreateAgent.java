package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.AgentId;
import dev.processplatform.access.core.domain.model.AgentRegistration;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Agents;
import dev.processplatform.idempotency.Receipts;
import dev.processplatform.access.core.domain.model.SupervisedAgent;
import io.smallrye.mutiny.Uni;

public final class CreateAgent {

  public record Command(Actor actor, WorkspaceId workspace,
      AgentRegistration registration) {
  }

  private final ResolveGrants resolveGrants;
  private final AgentAdmissions admissions;
  private final Agents agents;
  private final Supplier<AgentId> newAgentId;
  private final Receipts receipts;
  private final Supervisions supervisions;

  public CreateAgent(ResolveGrants resolveGrants, AgentAdmissions admissions,
      Agents agents, Supplier<AgentId> newAgentId, Receipts receipts,
      Supervisions supervisions) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.admissions = Objects.requireNonNull(admissions, "admissions");
    this.agents = Objects.requireNonNull(agents, "agents");
    this.newAgentId = Objects.requireNonNull(newAgentId, "newAgentId");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
    this.supervisions = Objects.requireNonNull(supervisions, "supervisions");
  }

  public Uni<Replayable<SupervisedAgent>> execute(Command command,
      CommandKey key) {
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, command.actor(), key);
    return keyed.run(() -> manager(command),
        receipt -> receipt.result(Agent.class),
        () -> newAgent(command).flatMap(agent -> agents.add(
            command.workspace(), agent,
            keyed.receipt(agent.savedAs(agent.version() + 1)))))
        .flatMap(answer -> supervisions.of(command.workspace(), answer));
  }

  private Uni<Grants> manager(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(Grants::requireWorkspaceManagement);
  }

  private Uni<Agent> newAgent(Command command) {
    return manager(command)
        .flatMap(grants -> admissions.admit(command.workspace(),
            command.registration()))
        .map(profile -> Agent.register(newAgentId.get(),
            command.registration(), profile));
  }
}
