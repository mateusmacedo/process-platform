package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotNull;

/**
 * O conjunto de exemplo a guardar, no formato que a simulação recebe: o
 * Início, os dados de exemplo por etapa e as respostas, em ordem.
 */
public record SampleSetRequest(@NotNull String name, JsonNode start,
    JsonNode input, @NotNull @Schema(type = SchemaType.ARRAY,
        implementation = JsonNode.class) JsonNode answers) {
}
