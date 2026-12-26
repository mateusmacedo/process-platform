package dev.processplatform.run.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.process.graph.domain.model.StepInstance;

/**
 * A instância da etapa que se repete, como "3 de 5": o modo, o número dela a
 * partir de um, o total previsto na chegada e, quando as instâncias vêm de uma
 * lista, o item: um texto, um número ou a linha de um grupo.
 */
public record RunRepetitionResponse(
    @Schema(enumeration = {
        "sequential", "parallel"}) String mode,
    @Schema(minimum = "1") int loopCounter,
    @Schema(minimum = "1") int instancesToGenerate,
    @Schema(nullable = true) Object item) {

  static RunRepetitionResponse of(StepInstance instance) {
    return new RunRepetitionResponse(instance.mode().value(),
        instance.loopCounter(), instance.instancesToGenerate(),
        instance.item());
  }
}
