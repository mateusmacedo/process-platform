package dev.processplatform.run.core.domain.port.out;

import java.util.List;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.MessageDestination;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * As esperas escolhidas para cada mensagem entregue pelo nome.
 *
 * <p>
 * WHY: a fila pode trazer a mesma mensagem de novo depois de entregue, e nessa
 * hora quem espera o nome já pode ser outro; a escolha gravada antes da
 * entrega faz a repetição ir só às esperas escolhidas que ainda não a
 * receberam.
 */
public interface MessageDestinations {

  /** O destino já gravado da mensagem, vazio na primeira entrega. */
  Uni<Optional<MessageDestination>> of(WorkspaceId workspace,
      String messageId);

  /** Grava a escolha e emite a que vale: esta ou a que outra entrega gravou. */
  Uni<MessageDestination> settle(WorkspaceId workspace, String messageId,
      List<MessageTarget> chosen);

  /**
   * Registra quem recebeu a mensagem e quem a recusou
   * ({@link MessageDestination#answered}); sem ninguém que a tenha recebido
   * nem falte receber, a escolha é desfeita, e outra espera pode ficar com ela.
   */
  Uni<Void> answered(WorkspaceId workspace, String messageId,
      List<MessageTarget> accepted, List<MessageTarget> refused);
}
