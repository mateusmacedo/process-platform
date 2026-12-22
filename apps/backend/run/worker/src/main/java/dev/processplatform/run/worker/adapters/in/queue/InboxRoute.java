package dev.processplatform.run.worker.adapters.in.queue;

import io.smallrye.mutiny.Uni;

/**
 * Leva um tipo de mensagem da fila de entrada ao caso de uso do
 * {@code run-core} que o trata, com o contexto já montado. Uma rota por tipo;
 * cada uma é um bean do CDI.
 *
 * <p>
 * NOTE: o item emitido apaga a mensagem; a falha a deixa na fila para a
 * reentrega, então o caso de uso precisa ser idempotente pela chave do
 * contexto.
 */
public interface InboxRoute {

  /** O tipo da mensagem, com a versão ({@code run.start-requested.v1}). */
  String type();

  Uni<Void> deliver(InboxMessage message);
}
