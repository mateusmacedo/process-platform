package dev.processplatform.access.adapters.in.rest;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.DisplayName;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.PersonId;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record GroupRequest(@NotBlank String kind,
    @NotBlank @Size(max = DisplayName.MAX_LENGTH) String name,
    @NotNull @Size(
        max = DirectoryGroup.MAX_MEMBERS) List<@NotBlank String> members) {

  GroupKind groupKind() {
    return GroupKind.fromCode(kind);
  }

  Set<PersonId> people() {
    return members.stream().map(PersonId::new).collect(Collectors.toSet());
  }
}
