package dev.processplatform.run.core.domain.model;

import dev.processplatform.run.core.RunError;

/**
 * A cadeia de automações que causou um fato (ADR 0047): a profundidade e a
 * automação de origem. Uma pessoa causa profundidade 0 e sem automação; um
 * efeito de automação tem profundidade 1 ou mais e a automação que o causou. A
 * execução iniciada pelo evento de outra tem profundidade 1 ou mais e pode não
 * ter automação.
 */
public record CausalChain(int depth, String automationId) {

  /**
   * A maior profundidade que ainda inicia uma execução por evento.
   *
   * <p>
   * NOTE: é a mesma da guarda de cadeia do {@code board}, que recusa o que passa
   * dela; as duas mudam juntas.
   */
  public static final int MAX_DEPTH = 5;

  public CausalChain {
    if (depth < 0) {
      throw RunError.invalidInput(
          "A profundidade da cadeia não pode ser negativa");
    }
    if (automationId != null && depth == 0) {
      throw RunError.invalidInput(
          "A automação da cadeia pede profundidade maior que 0");
    }
  }

  /** A cadeia de quem não veio de automação. */
  public static CausalChain person() {
    return new CausalChain(0, null);
  }

  public static CausalChain of(int depth, String automationId) {
    return new CausalChain(depth, automationId);
  }

  /** A cadeia da execução que o evento desta inicia. */
  public CausalChain next() {
    return new CausalChain(depth + 1, automationId);
  }

  public boolean isTooDeep() {
    return depth > MAX_DEPTH;
  }
}
