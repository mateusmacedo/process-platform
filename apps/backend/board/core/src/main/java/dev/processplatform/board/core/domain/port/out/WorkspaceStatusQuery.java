package dev.processplatform.board.core.domain.port.out;

import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * A situação do workspace no {@code access}, para o intervalo entre a exclusão
 * e a chegada do fato. Falha quando não há resposta.
 */
public interface WorkspaceStatusQuery {

  Uni<Boolean> isDeleted(WorkspaceId workspace);
}
