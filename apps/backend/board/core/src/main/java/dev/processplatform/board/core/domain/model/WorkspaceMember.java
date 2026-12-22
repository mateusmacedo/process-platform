package dev.processplatform.board.core.domain.model;

import java.util.Objects;

/**
 * A pessoa que participa do workspace, confirmada pelo {@code access} na hora
 * do comando, com o nome que ela tinha então.
 *
 * <p>
 * NOTE: {@code name} é o nome do último login da pessoa, que o {@code access}
 * pode não ter; sem ele, é texto vazio.
 */
public record WorkspaceMember(WorkspaceId workspace, PersonId person,
    String name) {

  public WorkspaceMember {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(person, "person");
    name = Text.optional(name);
  }
}
