package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.AgentId;
import dev.processplatform.access.core.domain.model.AgentRegistration;
import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Agents;
import dev.processplatform.idempotency.Receipts;
import dev.processplatform.access.core.domain.model.SupervisedAgent;
import io.smallrye.mutiny.Uni;

/** Troca o cadastro inteiro do agente; a situação não muda. */
public final class UpdateAgent {

  public record Command(Actor actor, WorkspaceId workspace, AgentId agent,
      AgentRegistration registration, ExpectedRevision revision) {
  }

  private final ResolveGrants resolveGrants;
  private final AgentAdmissions admissions;
  private final Agents agents;
  private final Receipts receipts;
  private final Supervisions supervisions;

  public UpdateAgent(ResolveGrants resolveGrants, AgentAdmissions admissions,
      Agents agents, Receipts receipts,
      Supervisions supervisions) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.admissions = Objects.requireNonNull(admissions, "admissions");
    this.agents = Objects.requireNonNull(agents, "agents");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
    this.supervisions = Objects.requireNonNull(supervisions, "supervisions");
  }

  public Uni<Replayable<SupervisedAgent>> execute(Command command,
      CommandKey key) {
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, command.actor(), key);
    return keyed.run(() -> manager(command),
        receipt -> receipt.result(Agent.class),
        () -> current(command).flatMap(read -> admissions
            .admit(command.workspace(), command.registration())
            .map(profile -> read.changedTo(command.registration(), profile))
            .flatMap(changed -> agents.replace(command.workspace(), read,
                changed,
                keyed.receipt(changed.savedAs(changed.version() + 1))))))
        .flatMap(answer -> supervisions.of(command.workspace(), answer));
  }

  private Uni<Grants> manager(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(Grants::requireWorkspaceManagement);
  }

  // WHY: a permissão vem antes de buscar o agente, para quem não administra o
  // workspace não descobrir se ele existe (ADR 0033).
  private Uni<Agent> current(Command command) {
    return manager(command)
        .flatMap(grants -> agents.find(command.workspace(), command.agent()))
        .onItem().ifNull()
        .failWith(() -> AccessError.notFound("Agente não encontrado"))
        .invoke(read -> command.revision().requireMatches(read.version(),
            "O agente"));
  }
}
