package dev.playground.access.core.access.domain.model;

import java.util.Objects;

public record Workspace(WorkspaceId id, String name) {

  public Workspace {
    Objects.requireNonNull(id, "id");
    name = DisplayName.require(name, "workspace");
  }
}
