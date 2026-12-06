package dev.playground.board.core.application.service;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.CommandRequest;
import dev.playground.board.core.domain.model.IdempotencyKey;
import dev.playground.board.core.domain.model.ParentFollowsChildren;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Columns;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A política "o pai acompanha os filhos" ({@link ParentFollowsChildren}),
 * acionada pelo fato de um filho que mudou de coluna ou foi arquivado: lê o
 * filho e o pai pela chave e, quando o pai precisa ir para a coluna de
 * conclusão, move-o para o fim dela como {@code system}, pelas mesmas
 * barreiras e limites do movimento de uma pessoa ({@link CardMoving}).
 *
 * <p>
 * NOTE: a chave de idempotência do movimento é o {@code eventId} do fato, que
 * vira também a causa dele, e a correlação é a do fato. O mesmo fato entregue
 * de novo encontra o pai já na conclusão e não grava nada; duas entregas ao
 * mesmo tempo gravam uma vez só, pelo recibo da chave. A recusa de uma
 * barreira, de um limite ou de dado que sumiu encerra a reação sem movimento,
 * e o pai fica onde está, como no painel; a disputa que passa das tentativas
 * continua sendo {@code conflict}, para o fato ser entregue de novo.
 */
public final class FollowDoneChildren {

  static final String POLICY = "parent-follows-children";
  private static final String BUSY = "O cartão pai ou as colunas receberam"
      + " outras mudanças ao mesmo tempo.";
  private static final Set<BoardError.Code> REFUSALS = Set.of(
      BoardError.Code.CARD_BLOCKED, BoardError.Code.COLUMN_WIP_LIMIT,
      BoardError.Code.COLUMN_LOCKED, BoardError.Code.NOT_FOUND,
      BoardError.Code.INVALID_INPUT, BoardError.Code.IDEMPOTENCY_KEY_REUSED);

  /** O filho do fato, o {@code eventId} do fato e a correlação dele. */
  public record Command(WorkspaceId workspace, CardId child,
      IdempotencyKey cause, String correlationId) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(child, "child");
      Objects.requireNonNull(cause, "cause");
      Objects.requireNonNull(correlationId, "correlationId");
    }
  }

  private final Boards boards;
  private final Cards cards;
  private final CardMoving moving;

  public FollowDoneChildren(Boards boards, Columns columns, Cards cards,
      Clock clock) {
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.moving = new CardMoving(columns, cards, clock);
  }

  public Uni<Reaction> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return cards.find(command.workspace(), command.child())
        .flatMap(child -> parentOf(child)
            .map(parent -> followedBy(command, parent))
            .orElseGet(() -> Uni.createFrom().item(Reaction.none())))
        .onFailure(FollowDoneChildren::isRefusal)
        .recoverWithItem(failure -> Reaction.refused((BoardError) failure));
  }

  private Uni<Reaction> followedBy(Command command, CardId parent) {
    CommandContext context = new CommandRequest(command.cause(),
        POLICY + "#" + parent.value(), command.correlationId())
        .by(Actor.system());
    return WriteAttempts
        .retrying(() -> attempt(command.workspace(), parent, context), BUSY);
  }

  private Uni<Reaction> attempt(WorkspaceId workspace, CardId parentId,
      CommandContext context) {
    return cards.find(workspace, parentId).flatMap(parent -> {
      if (parent == null) {
        return Uni.createFrom().item(Reaction.none());
      }
      return boards.find(workspace, parent.board()).flatMap(board -> {
        if (board == null) {
          return Uni.createFrom().item(Reaction.none());
        }
        Optional<ColumnId> done = new ParentFollowsChildren(board, parent)
            .destination();
        if (done.isEmpty()) {
          return Uni.createFrom().item(Reaction.none());
        }
        CardMoving.Request toDone = new CardMoving.Request(workspace, board,
            parent, done.get(), Optional.empty());
        return moving.move(toDone, context).map(Reaction::moved);
      });
    });
  }

  private static Optional<CardId> parentOf(Card child) {
    if (child == null) {
      return Optional.empty();
    }
    return child.parent();
  }

  private static boolean isRefusal(Throwable failure) {
    return failure instanceof BoardError error
        && REFUSALS.contains(error.code());
  }
}
