package dev.processplatform.integration.core.domain.model;

/**
 * Para onde a mensagem vai: o quadro e a coluna do cartão, em
 * {@link InboundKind#CREATE_CARD}. Em {@link InboundKind#SIGNAL_RUN} os dois
 * campos são nulos.
 *
 * <p>
 * NOTE: o núcleo não confere se o quadro ou a coluna existem; o {@code board}
 * recusa o que não existir.
 */
public record InboundTarget(String boardId, String columnId) {
}
