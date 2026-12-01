package dev.playground.access.adapters.in.rest;

import dev.playground.access.core.access.domain.model.DisplayName;
import dev.playground.access.core.access.domain.model.Permission;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public record RoleRequest(
    @NotBlank @Size(max = DisplayName.MAX_LENGTH) String name,
    @NotEmpty List<@NotBlank String> permissions) {

  Set<Permission> granted() {
    return permissions.stream().map(Permission::fromCode)
        .collect(Collectors.toSet());
  }
}
