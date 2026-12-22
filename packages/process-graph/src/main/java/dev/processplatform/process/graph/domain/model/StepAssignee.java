package dev.processplatform.process.graph.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * O responsável da tarefa humana ou da aprovação, já interpretado do campo
 * {@link NodeField#ASSIGNEE}: um papel do workspace, uma pessoa ou o
 * responsável do cartão.
 *
 * <p>
 * NOTE: {@code id} é o id do papel ou da pessoa, sem espaços nas pontas, e
 * falta ({@code null}) no responsável do cartão, que quem executa resolve para
 * uma pessoa.
 */
public record StepAssignee(Kind kind, String id) {

  public static final StepAssignee CARD_ASSIGNEE = new StepAssignee(
      Kind.CARD_ASSIGNEE, null);

  /** As formas do responsável, com o nome que o documento grava. */
  public enum Kind {
    ROLE("role"),
    PERSON("person"),
    CARD_ASSIGNEE("card-assignee");

    private final String value;

    Kind(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }

    public static Optional<Kind> fromValue(String value) {
      for (Kind kind : values()) {
        if (kind.value.equals(value)) {
          return Optional.of(kind);
        }
      }
      return Optional.empty();
    }
  }

  public StepAssignee {
    Objects.requireNonNull(kind, "kind");
    boolean wrongId = kind == Kind.CARD_ASSIGNEE
        ? id != null
        : Names.isBlank(id);
    if (wrongId) {
      throw new IllegalArgumentException("o responsável " + kind.value()
          + " não aceita este id");
    }
  }
}
