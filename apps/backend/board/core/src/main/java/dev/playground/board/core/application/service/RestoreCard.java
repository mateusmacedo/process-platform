package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.Authorship;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.CardArchiving;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;

/**
 * Restaura o cartão arquivado com os descendentes que saíram com ele, cada
 * um no fim da coluna de onde saiu (ou da primeira, se ela sumiu). Só o
 * cartão que foi arquivado é restaurado; o que saiu junto com outro volta com
 * ele.
 *
 * <p>
 * NOTE: quando outro pedido muda um dos cartões, as colunas ou o pai entre a
 * leitura e a gravação, a gravação não acontece, e o caso de uso lê de novo e
 * tenta outra vez ({@link WriteAttempts}).
 */
public final class RestoreCard {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  private static final String BUSY = "O cartão, os descendentes ou as"
      + " colunas receberam outras mudanças ao mesmo tempo. Tente restaurar"
      + " de novo.";

  public record Command(CardTarget target) {

    public Command {
      Objects.requireNonNull(target, "target");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;
  private final Cards cards;
  private final Clock clock;

  public RestoreCard(Grants grants, Boards boards, Columns columns,
      Cards cards, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<CardView> execute(Command command) {
    CardTarget target = command.target();
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> target.request().by(Actor.of(granted.person())))
        .flatMap(context -> WriteAttempts
            .retrying(() -> attempt(target, context), BUSY));
  }

  private Uni<CardView> attempt(CardTarget target, CommandContext context) {
    WorkspaceId workspace = target.workspace();
    Authorship by = new Authorship(workspace, context.actor(),
        clock.instant());
    return CardLookup.require(cards, workspace, target.card())
        .invoke(read -> CardPolicy.requireExpected(read, target))
        .invoke(CardArchiving::requireRestorable)
        .flatMap(read -> CardSurroundings
            .of(boards, columns, cards, workspace, read)
            .flatMap(around -> CardTrees
                .archivedWith(cards, workspace, read, around.columns())
                .map(tree -> tree.restore(around.board(), around.columns(),
                    around.parent(), by))
                .flatMap(shift -> WriteAttempts
                    .stale(cards.shift(workspace, shift, context)))
                .map(saved -> CardView.of(saved, around.board()))));
  }
}
