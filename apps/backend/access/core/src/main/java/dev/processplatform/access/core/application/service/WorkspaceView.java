package dev.processplatform.access.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.access.core.domain.model.Role;

public record WorkspaceView(WorkspaceAccess access, List<Role> roles,
    List<WorkspaceMember> members) {

  public WorkspaceView {
    Objects.requireNonNull(access, "access");
    roles = List.copyOf(roles);
    members = List.copyOf(members);
  }
}
