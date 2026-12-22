package dev.processplatform.access.adapters.in.rest;

import dev.processplatform.access.core.domain.model.RoleId;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public record MemberRequest(@NotEmpty List<@NotBlank String> roles) {

  Set<RoleId> assigned() {
    return roles.stream().map(RoleId::new).collect(Collectors.toSet());
  }
}
