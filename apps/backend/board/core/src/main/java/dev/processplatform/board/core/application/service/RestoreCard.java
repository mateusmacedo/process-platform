package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardArchiving;
import dev.processplatform.board.core.domain.model.CardTreeShift;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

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

  private final CardTreeShifts shifts;

  public RestoreCard(Grants grants, Boards boards, Columns columns,
      Cards cards, Clock clock) {
    this.shifts = new CardTreeShifts(grants, boards, columns, cards, clock);
  }

  public Uni<CardView> execute(Command command) {
    return shifts.execute(command.target(), REQUIRED, BUSY,
        RestoreCard::restorable, RestoreCard::restored);
  }

  private static Uni<Card> restorable(Cards cards, CardTarget target) {
    return CardLookup.require(cards, target.workspace(), target.card())
        .invoke(read -> CardPolicy.requireExpected(read, target))
        .invoke(CardArchiving::requireRestorable);
  }

  private static Uni<CardTreeShift> restored(Cards cards, Card read,
      CardSurroundings around, Authorship by) {
    return CardTrees
        .archivedWith(cards, by.workspace(), read, around.columns())
        .map(tree -> tree.restore(around.board(), around.columns(),
            around.parent(), by));
  }
}
