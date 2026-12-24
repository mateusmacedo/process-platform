package dev.processplatform.task.core.domain.model;

import java.util.Objects;

/** Um grupo, um cargo ou uma unidade do workspace, pelo tipo e pelo ID. */
public record GroupRef(GroupKind kind, GroupId id) {

  public GroupRef {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(id, "id");
  }
}
