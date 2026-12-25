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
 * contexto. O item é o que a mensagem deixou, em {@code chave=valor}
 * ({@link HandledMessage}), e o {@link InboxPoller} o escreve na linha dela; a
 * rota que já escreve a própria linha emite {@link #OWN_LINE}.
 */
public interface InboxRoute {

  /** A rota já registrou a mensagem; o poller não escreve outra linha. */
  String OWN_LINE = "";

  /** O tipo da mensagem, com a versão ({@code run.start-requested.v1}). */
  String type();

  Uni<String> deliver(InboxMessage message);
}
