package dev.processplatform.board.core.domain.port.out;

import dev.processplatform.board.core.domain.model.Revision;
import java.util.List;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code of} emite as colunas do quadro, em qualquer ordem, com leitura
 * forte. As escritas recebem a mudança com os fatos e o contexto do comando, e
 * gravam numa só transação a coluna, um item de outbox por fato e a chave de
 * idempotência do contexto (ADR 0032 e ADR 0037); a mudança nunca chega vazia.
 * {@code create} e {@code save} emitem a coluna com a revisão nova;
 * {@code save} e {@code delete} falham com o erro de domínio
 * {@code precondition_failed} quando a revisão do estado da mudança já não é
 * a gravada, e {@code delete} também quando a coluna ganhou cartões desde a
 * leitura.
 */
public interface Columns {

  Uni<List<Column>> of(WorkspaceId workspace, BoardId board);

  Uni<Column> create(WorkspaceId workspace, Change<Column> creation,
      CommandContext context);

  Uni<Column> save(WorkspaceId workspace, Change<Column> change,
      CommandContext context);

  /**
   * Apaga a coluna lida, só enquanto nenhum vínculo foi ativado depois da
   * geração {@code bindings}.
   */
  Uni<Void> delete(WorkspaceId workspace, Change<Column> removal,
      Revision bindings,
      CommandContext context);
}
