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
}
