package dev.processplatform.access.adapters.in.rest;

import java.util.List;
import java.util.Set;

import dev.processplatform.access.core.application.service.WorkspaceAccess;
import dev.processplatform.access.core.domain.model.Permission;

public record WorkspaceResponse(String id, String name,
    List<String> permissions, long revision) implements Revised {

  static WorkspaceResponse of(WorkspaceAccess access) {
    return new WorkspaceResponse(access.workspace().id().value(),
        access.workspace().name(), codes(access.permissions()),
        access.workspace().version());
  }

  static List<String> codes(Set<Permission> permissions) {
    return permissions.stream().map(Permission::code).toList();
  }
}
