package dev.playground.access.core.access.application.service;

import dev.playground.access.core.access.domain.model.Actor;
import dev.playground.access.core.access.domain.model.Grants;
import dev.playground.access.core.access.domain.model.Permission;
import dev.playground.access.core.access.domain.model.Workspace;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public record WorkspaceAccess(Workspace workspace,
    Set<Permission> permissions) {

  public WorkspaceAccess {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(permissions, "permissions");
    Set<Permission> ordered = EnumSet.noneOf(Permission.class);
    ordered.addAll(permissions);
    permissions = Collections.unmodifiableSet(ordered);
  }

  static WorkspaceAccess of(Grants grants) {
    return new WorkspaceAccess(grants.workspace(), grants.held());
  }

  static WorkspaceAccess administeredBy(Actor administrator,
      Workspace workspace) {
    return of(Grants.of(workspace, List.of(), administrator, Optional.empty()));
  }
}
