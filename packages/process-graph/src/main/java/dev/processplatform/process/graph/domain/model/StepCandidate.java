package dev.processplatform.process.graph.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * Um candidato da tarefa humana ou da aprovação, já interpretado do campo
 * {@link NodeField#CANDIDATES}: uma pessoa, um papel do workspace, um grupo,
 * um cargo ou uma unidade do diretório, ou o responsável do cartão.
 *
 * <p>
 * NOTE: {@code id} vem sem espaços nas pontas e falta ({@code null}) no
 * responsável do cartão, que quem executa resolve para uma pessoa, e no
 * candidato que vem de uma {@code expression}. {@code sameUnitAs} é a
 * expressão da pessoa que recorta pela unidade, e falta sem recorte.
 */
public record StepCandidate(Kind kind, String id, String expression,
    String sameUnitAs) {

  public static final StepCandidate CARD_ASSIGNEE = new StepCandidate(
      Kind.CARD_ASSIGNEE, null);

  /** As formas do candidato, com o nome que o documento grava. */
  public enum Kind {
    PERSON("person"),
    ROLE("role"),
    GROUP("group"),
    POSITION("position"),
    UNIT("unit"),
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

  /** O candidato fixo, sem expressão nem recorte. */
  public StepCandidate(Kind kind, String id) {
    this(kind, id, null, null);
  }

  public StepCandidate {
    Objects.requireNonNull(kind, "kind");
    boolean wrongShape = kind == Kind.CARD_ASSIGNEE
        ? id != null || expression != null || sameUnitAs != null
        : Names.isBlank(id) == Names.isBlank(expression);
    if (wrongShape) {
      throw new IllegalArgumentException("o candidato " + kind.value()
          + " não aceita este id ou esta expressão");
    }
  }

  /** Quem é já está no desenho, e ninguém precisa perguntar ao diretório. */
  public boolean hasFixedId() {
    return expression == null && sameUnitAs == null;
  }
}
