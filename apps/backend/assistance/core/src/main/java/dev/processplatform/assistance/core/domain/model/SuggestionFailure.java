package dev.processplatform.assistance.core.domain.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * Por que uma sugestão terminou sem proposta. O painel mostra o motivo, e a
 * edição da pessoa segue como estava.
 */
public enum SuggestionFailure {
  /** A chave do espaço foi desligada depois do pedido. */
  ASSISTANCE_DISABLED("assistance_disabled"),
  /** O espaço chegou ao teto de gasto do mês depois do pedido. */
  SPEND_LIMIT_REACHED("spend_limit_reached"),
  TIMED_OUT("timed_out"),
  MODEL_REFUSED("model_refused"),
  ANSWER_TOO_LONG("answer_too_long"),
  PROVIDER_LIMITED("provider_limited"),
  PROVIDER_UNAVAILABLE("provider_unavailable"),
  /** A proposta não tem a forma ou as operações que a intenção aceita. */
  OUT_OF_CONTRACT("out_of_contract"),
  /** A proposta cita bloco, ramo, campo ou ligação que não existe. */
  UNKNOWN_REFERENCE("unknown_reference"),
  /** A proposta lê um dado que o desenho não tem naquele ponto. */
  UNKNOWN_DATA("unknown_data"),
  UNKNOWN_SOURCE("unknown_source"),
  /** A regra proposta não se escreve na linguagem de expressão do processo. */
  OUT_OF_DIALECT("out_of_dialect"),
  /** A proposta muda algo fora do que a pessoa selecionou. */
  OUT_OF_SELECTION("out_of_selection"),
  /** Uma aprovação deixaria de ser alcançada. */
  APPROVAL_REMOVED("approval_removed"),
  /** A pessoa perdeu a permissão com a sugestão em andamento. */
  PERMISSION_REVOKED("permission_revoked"),
  /** O espaço foi excluído com a sugestão em andamento. */
  WORKSPACE_DELETED("workspace_deleted"),
  /** Não foi possível conferir a permissão, e nada foi consultado. */
  ACCESS_UNAVAILABLE("access_unavailable"),
  /** O contexto e o que as leituras devolveram passaram do limite. */
  CONTEXT_TOO_LARGE("context_too_large"),
  /** O fornecedor recusou a credencial ou não conhece o modelo. */
  PROVIDER_ERROR("provider_error"),
  RECORD_TOO_LARGE("record_too_large");

  private final String value;

  SuggestionFailure(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  public static Optional<SuggestionFailure> of(String value) {
    return Arrays.stream(values()).filter(item -> item.value.equals(value))
        .findFirst();
  }
}
