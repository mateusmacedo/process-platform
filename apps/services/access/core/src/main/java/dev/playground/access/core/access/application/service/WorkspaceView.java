package dev.playground.access.core.access.application.service;

import dev.playground.access.core.access.domain.model.Membership;
import dev.playground.access.core.access.domain.model.Role;
import java.util.List;
import java.util.Objects;

public record WorkspaceView(WorkspaceAccess access, List<Role> roles,
    List<Membership> members) {

  public WorkspaceView {
    Objects.requireNonNull(access, "access");
    roles = List.copyOf(roles);
    members = List.copyOf(members);
  }
}
