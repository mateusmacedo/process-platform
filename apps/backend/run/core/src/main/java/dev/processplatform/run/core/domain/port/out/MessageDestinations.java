package dev.processplatform.run.core.domain.port.out;

import java.util.Optional;

import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * A espera escolhida para cada mensagem entregue pelo nome.
 *
 * <p>
 * WHY: a fila pode trazer a mesma mensagem de novo depois de entregue, e nessa
 * hora quem espera o nome já pode ser outro; a escolha gravada antes da
 * entrega faz a repetição voltar à mesma espera, que a reconhece.
 */
public interface MessageDestinations {

  /** A espera já escolhida para a mensagem, vazia na primeira entrega. */
  Uni<Optional<MessageTarget>> of(WorkspaceId workspace, String messageId);

  /** Grava a escolha e emite a que vale: esta ou a que outra entrega gravou. */
  Uni<MessageTarget> settle(WorkspaceId workspace, String messageId,
      MessageTarget chosen);

  /**
   * Desfaz a escolha da espera que recusou a mensagem, para outra poder
   * recebê-la; a escolha que já é outra fica como está.
   */
  Uni<Void> release(WorkspaceId workspace, String messageId,
      MessageTarget refused);
}
