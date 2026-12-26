package dev.processplatform.board.core.domain.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingOccurrences;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.OccurrenceRefusal;
import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * As ocorrências dos eventos que iniciam um processo pelo quadro: o cartão
 * que cada uma cria, a fila das que esperam vaga na coluna e a contagem das
 * recusadas no vínculo.
 *
 * <p>
 * NOTE: {@code create}, {@code hold} e {@code refuse} gravam o desfecho com o
 * recibo da chave do comando, na mesma transação, e emitem {@code true}
 * quando esta gravação foi a que valeu, ou {@code false} quando a ocorrência
 * já tinha um desfecho. {@code left} é a espera que a gravação tira da fila,
 * com a condição de ainda estar lá. {@code hold} confere, sem gravar, a
 * revisão da coluna lida, para a vaga aberta entre a leitura e a gravação não
 * passar despercebida. As três falham com {@code precondition_failed} quando
 * o que foi lido mudou. {@code oldest} emite a espera mais antiga da coluna,
 * com leitura forte, ou {@code null} quando não há nenhuma; {@code all}, as de
 * todos os workspaces, em qualquer ordem. {@code drop} tira da fila a espera
 * sem mais nada, e não falha quando ela já saiu.
 */
public interface StartOccurrences {

  Uni<Boolean> create(Cards.NewCard creation, Optional<OccurrenceWait> left,
      CommandContext context);

  Uni<Boolean> hold(WorkspaceId workspace, OccurrenceWait wait, Column full,
      CommandContext context);

  Uni<Boolean> refuse(WorkspaceId workspace, Refused refused,
      CommandContext context);

  Uni<OccurrenceWait> oldest(WorkspaceId workspace, BoardId board,
      ColumnId column);

  Uni<List<Queued>> all();

  Uni<Void> drop(WorkspaceId workspace, OccurrenceWait wait);

  /** O que os vínculos do quadro têm a mostrar; sem nada, a chave falta. */
  Uni<Map<BindingKey, BindingOccurrences>> of(WorkspaceId workspace,
      BoardId board);

  /**
   * A recusa a contar no vínculo, quando ela foi e a espera que ela encerra,
   * quando há.
   */
  record Refused(BoardId board, BindingKey key, OccurrenceRefusal reason,
      Instant at, Optional<OccurrenceWait> left) {
    public Refused {
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(reason, "reason");
      Objects.requireNonNull(at, "at");
      Objects.requireNonNull(left, "left");
    }
  }

  /** Uma espera na fila, com o workspace dela. */
  record Queued(WorkspaceId workspace, OccurrenceWait waiting) {
    public Queued {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(waiting, "waiting");
    }
  }
}
