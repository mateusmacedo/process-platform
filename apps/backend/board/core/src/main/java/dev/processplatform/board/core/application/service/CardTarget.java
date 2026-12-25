package dev.processplatform.board.core.application.service;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;

/**
 * O cartão a que um comando se aplica e o pedido de escrita.
 *
 * <p>
 * NOTE: {@code expected} é a revisão do cartão que quem pede leu, quando a
 * mandou; sem ela, o comando vale sobre a revisão que encontrar.
 */
public record CardTarget(WorkspaceId workspace, CardId card,
    Optional<Revision> expected, CommandRequest request) {

  public CardTarget {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(expected, "expected");
    Objects.requireNonNull(request, "request");
  }

  /** A gravação do pedido, para contar a disputa dela. */
  WriteSubject subject(CommandContext context) {
    return WriteSubject.ofCard(workspace, card).within(context);
  }
}
