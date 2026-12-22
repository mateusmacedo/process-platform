package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardTree;
import dev.processplatform.board.core.domain.model.CardTreeShift;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Arquiva o cartão com os descendentes que estão nas colunas: todos saem
 * juntos e voltam juntos, então a hierarquia entre eles não se perde. Cada
 * coluna perde os dela, e o pai do cartão deixa de contá-lo entre os filhos.
 *
 * <p>
 * NOTE: quando outro pedido muda um dos cartões, as colunas ou o pai entre a
 * leitura e a gravação, a gravação não acontece, e o caso de uso lê de novo e
 * tenta outra vez ({@link WriteAttempts}).
 */
public final class ArchiveCard {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  private static final String BUSY = "O cartão, os descendentes ou as"
      + " colunas receberam outras mudanças ao mesmo tempo. Tente arquivar de"
      + " novo.";

  public record Command(CardTarget target) {

    public Command {
      Objects.requireNonNull(target, "target");
    }
  }

  private final CardTreeShifts shifts;

  public ArchiveCard(Grants grants, Boards boards, Columns columns,
      Cards cards, Clock clock) {
    this.shifts = new CardTreeShifts(grants, boards, columns, cards, clock);
  }

  public Uni<CardView> execute(Command command) {
    return shifts.execute(command.target(), REQUIRED, BUSY,
        ArchiveCard::live, ArchiveCard::archived);
  }

  private static Uni<Card> live(Cards cards, CardTarget target) {
    return CardLookup.requireLive(cards, target.workspace(), target.card())
        .invoke(read -> CardPolicy.requireExpected(read, target));
  }

  private static Uni<CardTreeShift> archived(Cards cards, Card read,
      CardSurroundings around, Authorship by) {
    return CardTrees
        .live(cards, by.workspace(), read, around.columns(),
            CardTree.Reach.ARCHIVE)
        .map(tree -> tree.archive(around.columns(), around.parent(), by));
  }
}
