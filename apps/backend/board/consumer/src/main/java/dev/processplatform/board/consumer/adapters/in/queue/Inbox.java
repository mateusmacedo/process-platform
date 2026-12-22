package dev.processplatform.board.consumer.adapters.in.queue;

import dev.processplatform.board.core.application.service.Handling;
import io.smallrye.mutiny.Uni;

/**
 * Aplica no {@code board} uma mensagem da fila de entrada, pelo caso de uso do
 * tipo dela; a mensagem que o {@code board} não sabe aplicar falha.
 */
public interface Inbox {

  Uni<Handling> apply(InboxMessage message);
}
