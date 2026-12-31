package dev.processplatform.access.core.application.service;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Agents;
import dev.processplatform.access.core.domain.model.SupervisedAgent;
import io.smallrye.mutiny.Uni;

/** Os agentes do workspace, em ordem de nome, para quem participa dele. */
public final class ListAgents {

  private final ResolveGrants resolveGrants;
  private final Agents agents;
  private final Supervisions supervisions;

  public ListAgents(ResolveGrants resolveGrants, Agents agents,
      Supervisions supervisions) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.agents = Objects.requireNonNull(agents, "agents");
    this.supervisions = Objects.requireNonNull(supervisions, "supervisions");
  }

  public Uni<List<SupervisedAgent>> execute(Actor actor,
      WorkspaceId workspace) {
    return resolveGrants.execute(actor, workspace)
        .flatMap(grants -> agents.in(workspace))
        .map(found -> found.stream()
            .sorted(Comparator.comparing(Agent::normalizedName)
                .thenComparing(agent -> agent.id().value()))
            .toList())
        .flatMap(sorted -> supervisions.of(workspace, sorted));
  }
}
