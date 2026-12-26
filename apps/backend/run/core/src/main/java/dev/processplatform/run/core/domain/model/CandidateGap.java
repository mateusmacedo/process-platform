package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * O que faltou a um candidato da tarefa quando ela abriu: a posição dele no
 * desenho, a partir de um, o tipo e o motivo. O candidato com algo a menos
 * ainda pode ter trazido alguém.
 */
public record CandidateGap(int position, TaskCandidate.Kind kind,
    Reason reason) {

  /**
   * Por que o candidato não trouxe todos: a expressão falhou
   * ({@code expression_failed}) ou não deu uma referência
   * ({@code invalid_result}), o diretório não respondeu
   * ({@code query_failed}), não conhece o que foi pedido
   * ({@code unknown_reference}) ou não achou ninguém ({@code no_member}), ou
   * passou do teto de candidatos da tarefa ({@code over_limit}).
   */
  public enum Reason {
    EXPRESSION_FAILED("expression_failed"),
    INVALID_RESULT("invalid_result"),
    QUERY_FAILED("query_failed"),
    UNKNOWN_REFERENCE("unknown_reference"),
    NO_MEMBER("no_member"),
    OVER_LIMIT("over_limit");

    private final String value;

    Reason(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  public CandidateGap {
    if (position < 1) {
      throw new IllegalArgumentException("a posição começa em um");
    }
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(reason, "reason");
  }
}
