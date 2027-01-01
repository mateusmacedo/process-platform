package dev.processplatform.inference.domain.model;

import java.time.Duration;
import java.util.Objects;

/**
 * Os limites de um laço. Numa nova tentativa, o serviço passa o que sobrou.
 *
 * @param consecutiveRefusals
 *          quantas voltas seguidas só com recusa encerram o laço
 */
public record LoopLimits(int turns, int reads, int parts,
    int consecutiveRefusals, Duration readTimeout) {

  public LoopLimits {
    Objects.requireNonNull(readTimeout, "readTimeout");
    if (turns < 1 || consecutiveRefusals < 1) {
      throw new IllegalArgumentException(
          "voltas e recusas seguidas começam em 1");
    }
    if (reads < 0 || parts < 0) {
      throw new IllegalArgumentException(
          "leituras e partes não podem ser negativas");
    }
    if (!readTimeout.isPositive()) {
      throw new IllegalArgumentException("o prazo de leitura é positivo");
    }
  }
}
