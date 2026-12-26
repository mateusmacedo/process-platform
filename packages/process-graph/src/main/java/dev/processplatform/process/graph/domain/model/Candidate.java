package dev.processplatform.process.graph.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * Um candidato da tarefa humana ou da aprovação, como o documento grava:
 * {@code {"kind":"person","id":"<pessoa>"}}, do mesmo jeito o papel
 * ({@code role}), o grupo ({@code group}), o cargo ({@code position}) e a
 * unidade ({@code unit}), ou {@code {"kind":"card-assignee"}}.
 *
 * <p>
 * {@code expression}, no lugar do {@code id}, é a expressão que diz quem é, só
 * na execução; {@code sameUnitAs} é a que diz uma pessoa, e o candidato passa a
 * valer só para quem também está numa unidade dela. Só o responsável do cartão
 * não aceita as duas.
 *
 * <p>
 * NOTE: o valor guarda o que o documento traz, mesmo fora da regra; quem diz
 * se ele serve é {@link #isValid()}, e a validação do grafo aponta o que não
 * serve. Tudo menos {@code kind} pode faltar ({@code null}). A existência da
 * pessoa, do papel ou do grupo não é conferida aqui.
 */
public record Candidate(String kind, String id, String expression,
    String sameUnitAs) {

  /** WHY: é o máximo de candidatos que uma tarefa do {@code task} aceita. */
  public static final int MAX = 20;

  /** O candidato fixo, sem expressão nem recorte. */
  public Candidate(String kind, String id) {
    this(kind, id, null, null);
  }

  public Candidate {
    Objects.requireNonNull(kind, "kind");
  }

  /** O tipo conhecido com o que ele pede preenchido, e nada além disso. */
  public boolean isValid() {
    return interpreted() != null;
  }

  /** O candidato já interpretado, ou {@code null} quando o valor não serve. */
  public StepCandidate interpreted() {
    Optional<StepCandidate.Kind> known = StepCandidate.Kind.fromValue(kind);
    if (known.isEmpty()) {
      return null;
    }
    if (known.get() == StepCandidate.Kind.CARD_ASSIGNEE) {
      return id == null && expression == null && sameUnitAs == null
          ? StepCandidate.CARD_ASSIGNEE
          : null;
    }
    boolean saysWho = id == null
        ? !Names.isBlank(expression)
        : expression == null && !Names.isBlank(id);
    boolean blankUnit = sameUnitAs != null && Names.isBlank(sameUnitAs);
    return saysWho && !blankUnit
        ? new StepCandidate(known.get(), trimmed(id), trimmed(expression),
            trimmed(sameUnitAs))
        : null;
  }

  private static String trimmed(String text) {
    return text == null ? null : Names.trim(text);
  }
}
