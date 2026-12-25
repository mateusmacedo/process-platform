package dev.processplatform.run.core.domain.port.out;

import java.time.Instant;
import java.util.List;

import dev.processplatform.run.core.domain.model.RetainedMessage;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** As mensagens que chegaram sem ninguém a esperar, guardadas pelo prazo. */
public interface RetainedMessages {

  /**
   * Guarda a mensagem e emite a que vale: esta ou a que uma entrega anterior
   * dela guardou, com o prazo contado da primeira chegada.
   */
  Uni<RetainedMessage> hold(RetainedMessage message);

  /**
   * As mensagens desse nome guardadas no workspace, na ordem de chegada, com
   * leitura forte; a vencida que ainda não foi apagada também vem.
   */
  Uni<List<RetainedMessage>> named(WorkspaceId workspace, String messageName);

  /** Apaga a mensagem e diz se foi esta chamada que a apagou. */
  Uni<Boolean> remove(WorkspaceId workspace, String messageName,
      String messageId);

  /**
   * As que venceram até {@code now}, de todos os workspaces e da mais antiga
   * para a mais nova, até o limite de uma rodada.
   */
  Uni<List<RetainedMessage>> expired(Instant now);
}
