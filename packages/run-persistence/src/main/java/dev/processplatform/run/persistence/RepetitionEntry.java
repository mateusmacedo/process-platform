package dev.processplatform.run.persistence;

import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.process.graph.domain.model.StepRepetition;

/**
 * A instância da etapa que se repete, no JSON da ativação e no do formulário
 * do incidente. {@code item} só existe quando as instâncias vêm de uma lista.
 */
record RepetitionEntry(String mode, int loopCounter, int instancesToGenerate,
    @JsonInclude(JsonInclude.Include.NON_NULL) Object item) {

  /** Nula quando a etapa não se repete, para sair do JSON. */
  static RepetitionEntry of(Optional<StepInstance> instance) {
    return instance.map(found -> new RepetitionEntry(found.mode().value(),
        found.loopCounter(), found.instancesToGenerate(), found.item()))
        .orElse(null);
  }

  static Optional<StepInstance> read(RepetitionEntry stored) {
    return Optional.ofNullable(stored)
        .map(entry -> new StepInstance(
            RunTable.stored(StepRepetition.Mode.values(),
                StepRepetition.Mode::value, entry.mode()),
            entry.loopCounter(), entry.instancesToGenerate(), entry.item()));
  }
}
