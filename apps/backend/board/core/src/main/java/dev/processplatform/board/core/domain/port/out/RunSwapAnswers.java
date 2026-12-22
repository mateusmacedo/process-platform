package dev.processplatform.board.core.domain.port.out;

import java.util.Optional;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardFact.RunSwapped;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * A resposta da troca de reserva quando o cartão não muda: a repetição de uma
 * troca feita, a recusa e o cartão que não existe. Grava o fato na outbox e no
 * histórico do cartão, sem reescrever o cartão.
 */
public interface RunSwapAnswers {

  Uni<Void> answer(WorkspaceId workspace, RunSwapped answer, Revision revision,
      Optional<BoardId> board, CommandContext context);
}
