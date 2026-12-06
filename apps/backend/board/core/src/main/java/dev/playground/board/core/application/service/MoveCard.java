package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.CommandRequest;
import dev.playground.board.core.domain.model.DoneEntry;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

/**
 * Move o cartão para outra coluna do quadro ou para outro lugar da mesma
 * coluna: logo antes de um cartão da coluna de destino ou, sem ele, no fim
 * dela. O cartão que já está no lugar pedido fica como está, sem gravação. Na
 * entrada da coluna de conclusão valem as barreiras ligadas no quadro
 * ({@link DoneEntry}), e o pai do cartão que muda de coluna é gravado junto,
 * com a contagem dos filhos por coluna ({@link CardMoving}).
 *
 * <p>
 * NOTE: quando outro pedido muda o cartão, as colunas ou os vizinhos entre a
 * leitura e a gravação, a gravação não acontece, e o caso de uso lê de novo e
 * tenta outra vez ({@link WriteAttempts}). A revisão que quem pede mandou e não
 * bate com a lida responde {@code precondition_failed}, sem nova tentativa.
 */
public final class MoveCard {

  private static final String BUSY = "O cartão ou as colunas receberam outras"
      + " mudanças ao mesmo tempo. Tente mover o cartão de novo.";

  /** NOTE: {@code before} ausente é o fim da coluna de destino. */
  public record Command(WorkspaceId workspace, CardId card, ColumnId target,
      Optional<CardId> before, Optional<Revision> expected,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(before, "before");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Cards cards;
  private final CardMoving moving;

  public MoveCard(Grants grants, Boards boards, Columns columns, Cards cards,
      Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.moving = new CardMoving(columns, cards, clock);
  }

  public Uni<CardView> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(BoardPermission.UPDATE))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> WriteAttempts
            .retrying(() -> attempt(command, context), BUSY));
  }

  private Uni<CardView> attempt(Command command, CommandContext context) {
    WorkspaceId workspace = command.workspace();
    return CardLookup.requireLive(cards, workspace, command.card())
        .invoke(card -> requireExpected(card, command.expected()))
        .flatMap(card -> BoardLookup.require(boards, workspace, card.board())
            .flatMap(board -> moving.move(new CardMoving.Request(workspace,
                board, card, command.target(), command.before()), context)));
  }

  private static void requireExpected(Card card, Optional<Revision> expected) {
    if (expected.isPresent()) {
      card.revision().requireMatches(expected.get(), "O cartão");
    }
  }
}
