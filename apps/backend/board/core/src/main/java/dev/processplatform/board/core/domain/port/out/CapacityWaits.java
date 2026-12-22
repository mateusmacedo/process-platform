package dev.processplatform.board.core.domain.port.out;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardMove;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * As filas de espera por vaga das colunas (ADR 0042): cada espera
 * {@code waiting} de um cartão ({@link Card#capacityWait()}) tem um item na
 * fila da coluna do marco, ordenada pela chegada.
 *
 * <p>
 * NOTE: {@code oldest} emite a espera mais antiga da fila da coluna, com
 * leitura forte, ou {@code null} quando a fila está vazia. {@code all} emite
 * todas as esperas na fila, de todos os workspaces, em qualquer ordem.
 * {@code save} e {@code move} gravam como {@link Cards#save} e
 * {@link Cards#move}, com o recibo, a outbox e o histórico, e mexem na fila na
 * mesma transação: tiram dela a espera que o cartão tinha na leitura
 * ({@code left}), quando ela estava na fila, com a condição de ainda estar lá,
 * e põem a espera do cartão gravado, quando ela está na fila, com a condição
 * de ainda não estar; a mesma entrada nos dois
 * ({@link CapacityWait#isSameEntry}) regrava o item com a espera gravada, com
 * a condição de ainda estar lá, ou não muda nada, quando ela é igual.
 * {@code guard} é a coluna lida cuja revisão a gravação confere, sem
 * gravá-la. As duas falham com {@code precondition_failed} quando o cartão, a
 * coluna ou a fila mudaram desde a leitura. {@code drop} tira da fila a
 * espera que o cartão já não tem, sem mais nada, e não falha quando ela já
 * saiu.
 */
public interface CapacityWaits {

  Uni<CapacityWait> oldest(WorkspaceId workspace, BoardId board,
      ColumnId column);

  Uni<List<Queued>> all();

  Uni<Card> save(WorkspaceId workspace, Change<Card> change,
      Optional<CapacityWait> left, Optional<Column> guard,
      CommandContext context);

  Uni<Card> move(WorkspaceId workspace, CardMove move,
      Optional<CapacityWait> left, CommandContext context);

  Uni<Void> drop(WorkspaceId workspace, BoardId board, CapacityWait wait);

  /** Uma espera na fila, com o workspace e o quadro do cartão. */
  record Queued(WorkspaceId workspace, BoardId board,
      CapacityWait capacityWait) {
    public Queued {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(capacityWait, "capacityWait");
    }
  }
}
