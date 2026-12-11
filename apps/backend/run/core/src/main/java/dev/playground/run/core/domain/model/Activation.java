package dev.playground.run.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * Uma etapa em curso da execução, à espera de uma pessoa (a tarefa) ou do
 * movimento do cartão para a coluna de um marco.
 *
 * <p>
 * NOTE: {@code step} é o endereço da etapa no desenho e {@code stepName} o
 * nome dela na tela; {@code milestone} só existe na espera de marco.
 */
public record Activation(ActivationId id, String step, String stepName,
    Waiting waiting, Optional<String> milestone) {

  public enum Waiting {
    PERSON,
    MILESTONE
  }

  public Activation {
    Objects.requireNonNull(id, "id");
    Texts.require(step, "a etapa");
    Texts.require(stepName, "o nome da etapa");
    Objects.requireNonNull(waiting, "waiting");
    Objects.requireNonNull(milestone, "milestone");
    if (milestone.isPresent() != (waiting == Waiting.MILESTONE)) {
      throw new IllegalArgumentException(
          "só a espera de marco tem marco: " + id.value());
    }
  }

  static Activation ofPerson(ActivationId id, String step, String stepName) {
    return new Activation(id, step, stepName, Waiting.PERSON, Optional.empty());
  }

  static Activation ofMilestone(ActivationId id, String step, String stepName,
      String milestone) {
    return new Activation(id, step, stepName, Waiting.MILESTONE,
        Optional.of(milestone));
  }

  boolean awaits(String milestoneKey) {
    return milestone.filter(milestoneKey::equals).isPresent();
  }
}
