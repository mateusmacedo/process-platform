package dev.processplatform.integration.adapters.in.rest;

/** O alvo do cartão criado pela integração: o quadro e a coluna. */
public record InboundTargetRequest(String boardId, String columnId) {
}
