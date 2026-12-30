package dev.processplatform.inference.domain.model;

import java.util.Objects;

/**
 * O que uma chamada consumiu: a versão do modelo que respondeu, os tokens e o
 * custo, em milionésimos de dólar. Quem calcula o custo é o adaptador, que
 * conhece o preço do modelo dele.
 */
public record InferenceUsage(String modelVersion, long inputTokens,
    long outputTokens, long costMicros) {

  /**
   * O modelo não chegou a responder. O consumo desconhecido não é este: a volta
   * termina sem {@link InferenceEvent.TurnEnded}.
   */
  public static final InferenceUsage NONE = new InferenceUsage("", 0, 0, 0);

  public InferenceUsage {
    Objects.requireNonNull(modelVersion, "modelVersion");
    if (inputTokens < 0 || outputTokens < 0 || costMicros < 0) {
      throw new IllegalArgumentException("o consumo não pode ser negativo");
    }
  }

  /**
   * A soma de duas chamadas do mesmo pedido, com a versão da última que
   * respondeu.
   */
  public InferenceUsage plus(InferenceUsage next) {
    String latest = next.modelVersion.isEmpty()
        ? modelVersion
        : next.modelVersion;
    return new InferenceUsage(latest, inputTokens + next.inputTokens,
        outputTokens + next.outputTokens, costMicros + next.costMicros);
  }
}
