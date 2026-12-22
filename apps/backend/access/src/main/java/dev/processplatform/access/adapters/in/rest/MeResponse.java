package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import dev.processplatform.access.core.application.service.WorkspaceAccess;
import dev.processplatform.access.core.domain.model.Person;

public record MeResponse(String id, String name, String email,
    boolean platformAdmin, List<WorkspaceResponse> workspaces) {

  static MeResponse of(Person person, boolean platformAdmin,
      List<WorkspaceAccess> workspaces) {
    return new MeResponse(person.id().value(), person.profile().name(),
        person.profile().email(), platformAdmin,
        workspaces.stream().map(WorkspaceResponse::of).toList());
  }
}
