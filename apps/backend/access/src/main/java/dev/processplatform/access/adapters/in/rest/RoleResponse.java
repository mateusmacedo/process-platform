package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import dev.processplatform.access.core.domain.model.Role;

public record RoleResponse(String id, String name, List<String> permissions,
    long revision) implements Revised {

  static RoleResponse of(Role role) {
    return new RoleResponse(role.id().value(), role.name(),
        WorkspaceResponse.codes(role.permissions()), role.version());
  }
}
