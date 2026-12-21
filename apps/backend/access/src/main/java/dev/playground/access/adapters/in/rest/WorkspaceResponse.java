package dev.playground.access.adapters.in.rest;

import java.util.List;
import java.util.Set;

import dev.playground.access.core.application.service.WorkspaceAccess;
import dev.playground.access.core.domain.model.Permission;

public record WorkspaceResponse(String id, String name,
    List<String> permissions) {

  static WorkspaceResponse of(WorkspaceAccess access) {
    return new WorkspaceResponse(access.workspace().id().value(),
        access.workspace().name(), codes(access.permissions()));
  }

  static List<String> codes(Set<Permission> permissions) {
    return permissions.stream().map(Permission::code).toList();
  }
}
