package dev.processplatform.process.graph.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * Quem responde pela tarefa humana ou pela aprovação, como o documento grava:
 * {@code {"kind":"role","id":"<papel>"}}, {@code {"kind":"person","id":
 * "<pessoa>"}} ou {@code {"kind":"card-assignee"}}.
 *
 * <p>
 * NOTE: o valor guarda o que o documento traz, mesmo fora da regra; quem diz
 * se ele serve é {@link #isValid()}, e a validação do grafo aponta o que não
 * serve. {@code id} pode faltar ({@code null}). A existência do papel ou da
 * pessoa não é conferida aqui.
 */
public record Assignee(String kind, String id) {

  public Assignee {
    Objects.requireNonNull(kind, "kind");
  }

  /** Papel ou pessoa com o id preenchido, ou o responsável do cartão sem id. */
  public boolean isValid() {
    return interpreted() != null;
  }

  /** O responsável já interpretado, ou {@code null} quando o valor não serve. */
  public StepAssignee interpreted() {
    Optional<StepAssignee.Kind> known = StepAssignee.Kind.fromValue(kind);
    if (known.isEmpty()) {
      return null;
    }
    if (known.get() == StepAssignee.Kind.CARD_ASSIGNEE) {
      return id == null ? StepAssignee.CARD_ASSIGNEE : null;
    }
    return Names.isBlank(id)
        ? null
        : new StepAssignee(known.get(), Names.trim(id));
  }
}
