package dev.playground.board.core.domain.port.out;

import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.util.List;

/**
 * NOTE: {@code of} emite as colunas do quadro, em qualquer ordem, com leitura
 * forte. {@code create} e {@code save} emitem a coluna com a revisão nova;
 * {@code save} e {@code delete} falham com o erro de domínio
 * {@code precondition_failed} quando a revisão lida já não é a gravada, e
 * {@code delete} também quando a coluna ganhou cartões desde a leitura.
 */
public interface Columns {

  Uni<List<Column>> of(WorkspaceId workspace, BoardId board);

  Uni<Column> create(WorkspaceId workspace, Column column);

  Uni<Column> save(WorkspaceId workspace, Column column);

  Uni<Void> delete(WorkspaceId workspace, Column column);
}
