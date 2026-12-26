package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * O que a coleção guarda a mais quando é da tarefa humana ou da aprovação que
 * se repete: a forma da repetição, quantas instâncias terminaram sem resposta
 * e se o problema da condição de conclusão já foi contado na linha do tempo.
 */
public record RunRepetition(StepRepetition form, int terminated,
    boolean problemTold) {

  public RunRepetition {
    Objects.requireNonNull(form, "form");
  }

  static RunRepetition of(StepRepetition form) {
    return new RunRepetition(form, 0, false);
  }

  RunRepetition withOneMoreTerminated() {
    return new RunRepetition(form, terminated + 1, problemTold);
  }

  RunRepetition withTheProblemTold() {
    return new RunRepetition(form, terminated, true);
  }
}
