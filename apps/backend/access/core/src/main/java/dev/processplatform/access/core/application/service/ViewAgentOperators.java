package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.AgentOperators;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.AgentOperatorsSettings;
import io.smallrye.mutiny.Uni;

public final class ViewAgentOperators {

  private final ResolveGrants resolveGrants;
  private final AgentOperatorsSettings settings;

  public ViewAgentOperators(ResolveGrants resolveGrants,
      AgentOperatorsSettings settings) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.settings = Objects.requireNonNull(settings, "settings");
  }

  public Uni<AgentOperators> execute(Actor actor, WorkspaceId workspace) {
    return resolveGrants.execute(actor, workspace)
        .flatMap(grants -> settings.find(workspace));
  }
}
