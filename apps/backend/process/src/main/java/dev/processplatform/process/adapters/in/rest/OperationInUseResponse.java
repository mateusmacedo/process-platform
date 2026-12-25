package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.core.domain.model.OperationInUse;

/**
 * A operação que vale num bloco da versão: a escolhida ({@code chosen}) ou a
 * embutida. {@code definitionId} é {@code null} no bloco que não a tem numa
 * definição de evento.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record OperationInUseResponse(List<String> path, String nodeId,
    @Schema(nullable = true) String definitionId, String interfaceRef,
    String operationRef, boolean chosen) {

  static OperationInUseResponse of(OperationInUse used) {
    return new OperationInUseResponse(used.path(), used.nodeId(),
        used.definitionId(), used.interfaceRef(), used.operationRef(),
        used.chosen());
  }
}
