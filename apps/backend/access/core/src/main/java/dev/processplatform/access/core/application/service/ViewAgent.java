package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.AgentId;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Agents;
import dev.processplatform.access.core.domain.model.SupervisedAgent;
import io.smallrye.mutiny.Uni;

/** O cadastro completo de um agente, para quem administra o workspace. */
public final class ViewAgent {

  private final ResolveGrants resolveGrants;
  private final Agents agents;
  private final Supervisions supervisions;

  public ViewAgent(ResolveGrants resolveGrants, Agents agents,
      Supervisions supervisions) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.agents = Objects.requireNonNull(agents, "agents");
    this.supervisions = Objects.requireNonNull(supervisions, "supervisions");
  }

  public Uni<SupervisedAgent> execute(Actor actor, WorkspaceId workspace,
      AgentId agent) {
    return resolveGrants.execute(actor, workspace)
        .invoke(Grants::requireWorkspaceManagement)
        .flatMap(grants -> agents.find(workspace, agent))
        .onItem().ifNull()
        .failWith(() -> AccessError.notFound("Agente não encontrado"))
        .flatMap(found -> supervisions.of(workspace, found));
  }
}
