package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.validation.constraints.NotNull;

/**
 * O pedido de simulação: o documento do editor, os dados de exemplo por
 * etapa e campo, todas as respostas já dadas, em ordem, e o Início por onde
 * começar. Só o documento é obrigatório.
 *
 * <p>
 * NOTE: {@code answers} chega como JSON solto, como o documento, para o
 * {@code SimulationReader} recusar com o corpo comum o que não tem a forma
 * esperada; no contrato, é a lista das respostas, cada uma um objeto.
 */
public record SimulationRequest(@NotNull JsonNode document, JsonNode input,
    @Schema(type = SchemaType.ARRAY, implementation = JsonNode.class,
        description = "Todas as respostas já dadas, em ordem") JsonNode answers,
    JsonNode start) {
}
