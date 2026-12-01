package dev.playground.access.adapters.in.rest;

import dev.playground.access.core.access.domain.model.Role;
import java.util.List;

public record RoleResponse(String id, String name, List<String> permissions) {

  static RoleResponse of(Role role) {
    return new RoleResponse(role.id().value(), role.name(),
        WorkspaceResponse.codes(role.permissions()));
  }
}
