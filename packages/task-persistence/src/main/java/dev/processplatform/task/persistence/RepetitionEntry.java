package dev.processplatform.task.persistence;

import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.process.graph.domain.model.StepRepetition;

/**
 * A instância da etapa que se repete, no JSON do formulário da tarefa.
 * {@code item} só existe quando as instâncias vêm de uma lista.
 */
record RepetitionEntry(String mode, int loopCounter, int instancesToGenerate,
    @JsonInclude(JsonInclude.Include.NON_NULL) Object item) {

  static RepetitionEntry of(StepInstance instance) {
    return new RepetitionEntry(instance.mode().value(),
        instance.loopCounter(), instance.instancesToGenerate(),
        instance.item());
  }

  /** NOTE: nula na tarefa da etapa que não se repete e na gravada antes. */
  static Optional<StepInstance> read(RepetitionEntry stored) {
    return Optional.ofNullable(stored)
        .map(entry -> new StepInstance(
            TaskTable.stored(StepRepetition.Mode.values(),
                StepRepetition.Mode::value, entry.mode()),
            entry.loopCounter(), entry.instancesToGenerate(), entry.item()));
  }
}
