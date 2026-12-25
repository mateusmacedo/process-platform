package dev.processplatform.process.graph.domain.model;

/**
 * No que deu o casamento de uma mensagem com uma espera ou com todas as que há,
 * com o nome estável de cada resultado.
 */
public enum CorrelationResult {
  /** Uma chave preenchida da instância tem o mesmo valor da mensagem. */
  MATCHED("matched"),
  /** Nenhuma chave da instância está preenchida: serve qualquer valor. */
  WILDCARD("wildcard"),
  /** A mensagem não leva chave nesse processo: casa só pelo nome. */
  BY_NAME("by_name"),
  /** O valor é o de outra instância, ou ninguém espera a mensagem. */
  UNMATCHED("unmatched"),
  /**
   * O valor de uma chave da instância não pôde ser calculado: a espera só
   * recebe a mensagem endereçada a ela.
   */
  KEY_WITHOUT_VALUE("key_without_value"),
  /** Uma chave casa com a instância, e outra, não. */
  MISMATCHED("correlation_mismatch"),
  /** A mensagem não traz o valor de uma chave que o processo declara. */
  KEY_NOT_EXTRACTED("key_not_extracted"),
  /** Mais de uma espera serve, e ninguém recebe a mensagem. */
  AMBIGUOUS("message_ambiguous");

  private final String value;

  CorrelationResult(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /** A mensagem pode ser entregue à espera. */
  public boolean delivers() {
    return this == MATCHED || isLoose();
  }

  /** Serve por falta de uma chave que diga de quem é a mensagem. */
  boolean isLoose() {
    return this == WILDCARD || this == BY_NAME;
  }
}
