package dev.playground.run.core.application.service;

import dev.playground.run.core.domain.model.Actor;
import dev.playground.run.core.domain.model.RunPermission;
import dev.playground.run.core.domain.model.WorkspaceId;
import dev.playground.run.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** A conferência de permissão e de autor que cada pedido de migração faz. */
final class MigrationAccess {

  private MigrationAccess() {
  }

  static Uni<Actor> actorWith(Grants grants, WorkspaceId workspace,
      RunPermission permission) {
    return grants.in(workspace).map(granted -> {
      granted.require(permission);
      return Actor.of(granted.person());
    });
  }
}
