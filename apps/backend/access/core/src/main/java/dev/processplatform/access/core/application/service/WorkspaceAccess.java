package dev.processplatform.access.core.application.service;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Workspace;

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
