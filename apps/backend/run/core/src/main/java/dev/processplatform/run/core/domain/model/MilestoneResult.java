package dev.processplatform.run.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * A resposta do {@code board} ao pedido de marco
 * ({@code card.milestone-applied.v1}): moveu o cartão para a coluna do marco
 * ou recusou, com o código da regra que recusou.
 */
public record MilestoneResult(String milestone, Result result,
    String columnId, Optional<String> reason) {

  public enum Result {
    APPLIED("applied"),
    REFUSED("refused");

    private final String value;

    Result(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  public MilestoneResult {
    Texts.require(milestone, "a chave do marco");
    Objects.requireNonNull(result, "result");
    Texts.require(columnId, "a coluna do marco");
    reason = Texts.optional(reason);
    if (reason.isPresent() != (result == Result.REFUSED)) {
      throw new IllegalArgumentException(
          "só a recusa do marco, e sempre, tem motivo");
    }
  }
}
