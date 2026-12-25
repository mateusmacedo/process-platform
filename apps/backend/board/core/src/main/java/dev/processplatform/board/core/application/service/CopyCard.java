package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardBindings;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTree;
import dev.processplatform.board.core.domain.model.CardTreeCopy;
import dev.processplatform.board.core.domain.model.ColumnGuard;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Copia o cartão com os descendentes que estão nas colunas: cada cópia nasce
 * logo abaixo do original, com número novo do quadro, e as cópias formam a
 * mesma hierarquia, com a da raiz sob o pai do original ({@link CardTree}).
 * A cópia que cairia numa coluna protegida por um vínculo do tipo dela recusa
 * com {@code card_guarded_column} ({@link ColumnGuard#requireCopies}).
 *
 * <p>
 * NOTE: quando outro pedido muda o quadro, as colunas ou o pai entre a
 * leitura e a gravação, a gravação não acontece, e o caso de uso lê de novo e
 * tenta outra vez ({@link WriteAttempts}). O cartão logo depois de cada
 * original sai do índice da coluna, que pode estar um instante atrás da
 * última escrita, como no movimento.
 */
public final class CopyCard {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  private static final String BUSY = "O quadro ou as colunas receberam"
      + " outras mudanças ao mesmo tempo. Tente copiar o cartão de novo.";
  private static final int CONCURRENCY = 4;

  public record Command(CardTarget target) {

    public Command {
      Objects.requireNonNull(target, "target");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;
  private final Cards cards;
  private final Bindings bindings;
  private final Supplier<CardId> ids;
  private final Clock clock;

  public CopyCard(Grants grants, Boards boards, Columns columns, Cards cards,
      Bindings bindings, Supplier<CardId> ids, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.bindings = Objects.requireNonNull(bindings, "bindings");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<CardView> execute(Command command) {
    CardTarget target = command.target();
    return grants.in(target.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> target.request().by(Actor.of(granted.person())))
        .flatMap(context -> WriteAttempts
            .retrying(cards, target.subject(context),
                () -> attempt(target, context), BUSY));
  }

  private Uni<CardView> attempt(CardTarget target, CommandContext context) {
    WorkspaceId workspace = target.workspace();
    Authorship by = new Authorship(workspace, context.actor(),
        clock.instant());
    return CardLookup.requireLive(cards, workspace, target.card())
        .invoke(read -> CardPolicy.requireExpected(read, target))
        .flatMap(read -> CardSurroundings
            .of(boards, columns, cards, workspace, read)
            .flatMap(around -> CardTrees
                .live(cards, workspace, read, around.columns(),
                    CardTree.Reach.COPY)
                .flatMap(tree -> following(workspace, tree)
                    .map(next -> tree.copy(around.board(), around.columns(),
                        around.parent(), next, copyIds(tree), by)))))
        .flatMap(copy -> guarded(workspace, copy))
        .flatMap(copy -> WriteAttempts
            .stale(cards.copy(workspace, copy, context))
            .map(saved -> CardView.of(saved, copy.board())));
  }

  private Uni<CardTreeCopy> guarded(WorkspaceId workspace,
      CardTreeCopy copy) {
    return bindings.current(workspace, copy.board().id())
        .map(BoardBindings::new)
        .invoke(found -> ColumnGuard.outsideRun(found).requireCopies(copy))
        .replaceWith(copy);
  }

  /** O cartão logo depois de cada cartão da árvore na coluna, quando há. */
  private Uni<Map<CardId, Card>> following(WorkspaceId workspace,
      CardTree tree) {
    List<Uni<List<Card>>> reads = new ArrayList<>();
    for (Card card : tree.cards()) {
      reads.add(cards.following(workspace, card, 1));
    }
    return Uni.join().all(reads).usingConcurrencyOf(CONCURRENCY).andFailFast()
        .map(found -> {
          Map<CardId, Card> next = new HashMap<>();
          for (int index = 0; index < found.size(); index++) {
            List<Card> after = found.get(index);
            if (!after.isEmpty()) {
              next.put(tree.cards().get(index).id(), after.get(0));
            }
          }
          return next;
        });
  }

  private List<CardId> copyIds(CardTree tree) {
    List<CardId> fresh = new ArrayList<>();
    for (int index = 0; index < tree.cards().size(); index++) {
      fresh.add(ids.get());
    }
    return fresh;
  }
}
