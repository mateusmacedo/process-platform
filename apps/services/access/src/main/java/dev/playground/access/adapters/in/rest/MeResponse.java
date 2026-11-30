package dev.playground.access.adapters.in.rest;

import dev.playground.access.core.access.application.service.WorkspaceAccess;
import dev.playground.access.core.access.domain.model.Person;
import java.util.List;

public record MeResponse(String id, String name, String email,
    boolean platformAdmin, List<WorkspaceResponse> workspaces) {

  static MeResponse of(Person person, boolean platformAdmin,
      List<WorkspaceAccess> workspaces) {
    return new MeResponse(person.id().value(), person.profile().name(),
        person.profile().email(), platformAdmin,
        workspaces.stream().map(WorkspaceResponse::of).toList());
  }
}
