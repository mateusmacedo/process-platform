package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * Quem responde pela tarefa, já resolvido pelo workflow
 * ({@code task.dispatched.v1}): uma pessoa, pelo id interno, ou um papel do
 * workspace, pelo id do papel. O responsável do cartão chega aqui como a
 * pessoa dele.
 */
public record TaskAssignee(Kind kind, String id) {

  /** As formas do responsável, com o nome que a mensagem leva. */
  public enum Kind {
    PERSON("person"),
    ROLE("role");

    private final String value;

    Kind(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  public TaskAssignee {
    Objects.requireNonNull(kind, "kind");
    Texts.require(id, "o id do responsável");
  }
}
