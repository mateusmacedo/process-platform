package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * A instância da tarefa humana ou da aprovação que se repete, na ficha dela:
 * o modo, a posição a partir de um, quantas a origem manda abrir e, quando as
 * instâncias vêm de uma lista, o item: um texto, um número ou a linha de um
 * grupo. Sem lista, {@code item} é {@code null}.
 */
public record StepInstance(StepRepetition.Mode mode, int loopCounter,
    int instancesToGenerate, Object item) {

  public StepInstance {
    Objects.requireNonNull(mode, "mode");
    if (loopCounter < 1 || loopCounter > instancesToGenerate) {
      throw new IllegalArgumentException("a instância " + loopCounter
          + " não existe numa repetição de " + instancesToGenerate);
    }
  }

  /** A instância da ficha, ou {@code null} quando ela não é de uma. */
  static StepInstance of(RunCollection collection, String tokenId) {
    Integer index = collection == null ? null : collection.indexOf(tokenId);
    if (index == null || collection.repetition() == null) {
      return null;
    }
    return new StepInstance(collection.repetition().form().mode(), index + 1,
        collection.items().size(),
        collection.hasItems() ? collection.items().get(index) : null);
  }
}
