package dev.playground.access.core.application.service;

import dev.playground.access.core.domain.model.Role;
import java.util.List;
import java.util.Objects;

public record WorkspaceView(WorkspaceAccess access, List<Role> roles,
    List<WorkspaceMember> members) {

  public WorkspaceView {
    Objects.requireNonNull(access, "access");
    roles = List.copyOf(roles);
    members = List.copyOf(members);
  }
}
