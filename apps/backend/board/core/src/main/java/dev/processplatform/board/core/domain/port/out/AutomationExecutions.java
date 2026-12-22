package dev.processplatform.board.core.domain.port.out;

import java.util.List;

import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * O histórico de execuções das automações de um quadro (ADR 0047). A gravação
 * leva o contexto do comando, para que o registro e o recibo da chave
 * {@code automationId:eventId} saiam na mesma transação.
 */
public interface AutomationExecutions {

  /** A execução já gravada para o evento, ou {@code null}. */
  Uni<AutomationExecution> find(WorkspaceId workspace, BoardId board,
      AutomationId automation, String eventId);

  Uni<AutomationExecution> recordExecution(WorkspaceId workspace, BoardId board,
      AutomationExecution execution, CommandContext context);

  /** Uma página das execuções, da mais nova para a mais antiga. */
  Uni<Page> of(WorkspaceId workspace, BoardId board, AutomationId automation,
      String cursor, int limit);

  /** {@code next} é {@code null} na última página. */
  record Page(List<AutomationExecution> executions, String next) {
  }
}
