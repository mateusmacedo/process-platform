package dev.playground.board.core.application.service;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.Authorship;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardColumns;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CardMove;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.CommandRequest;
import dev.playground.board.core.domain.model.DoneEntry;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.Slot;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Move o cartão para outra coluna do quadro ou para outro lugar da mesma
 * coluna: logo antes de um cartão da coluna de destino ou, sem ele, no fim
 * dela. O cartão que já está no lugar pedido fica como está, sem gravação. Na
 * entrada da coluna de conclusão valem as barreiras ligadas no quadro
 * ({@link DoneEntry}), e o pai do cartão que muda de coluna é gravado junto,
 * com a contagem dos filhos por coluna.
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

  /** O cartão lido, com o quadro dele e todas as colunas do quadro. */
  private record Reading(WorkspaceId workspace, Board board, Card card,
      BoardColumns columns) {

    Column source() {
      return columns.require(card.column());
    }

    Column target(ColumnId id) {
      return columns.find(id).orElseThrow(() -> BoardError
          .invalidInput("A coluna de destino precisa ser do quadro do cartão"));
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;
  private final Cards cards;
  private final Clock clock;

  public MoveCard(Grants grants, Boards boards, Columns columns, Cards cards,
      Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.clock = Objects.requireNonNull(clock, "clock");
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
    Authorship by = new Authorship(command.workspace(), context.actor(),
        clock.instant());
    return CardLookup.requireLive(cards, command.workspace(), command.card())
        .invoke(card -> requireExpected(card, command.expected()))
        .flatMap(card -> read(command.workspace(), card))
        .flatMap(reading -> admitted(reading, command)
            .flatMap(guards -> planned(reading, command, by)
                .flatMap(move -> counted(reading, move))
                .map(move -> move.guardedBy(guards)))
            .flatMap(move -> save(reading, move, context))
            .map(card -> CardView.of(card, reading.board())));
  }

  /**
   * Confere as barreiras da coluna de conclusão e emite os bloqueadores
   * lidos, que a gravação confere de novo, para o cartão não entrar com um
   * bloqueador que saiu da coluna de conclusão entre a leitura e a escrita.
   */
  private Uni<List<Card>> admitted(Reading reading, Command command) {
    if (!DoneEntry.enters(reading.board(), reading.card(), command.target())) {
      return Uni.createFrom().item(List.of());
    }
    DoneEntry entry = new DoneEntry(reading.board(),
        reading.target(command.target()), reading.card());
    Uni<List<Card>> blockers = entry.readsBlockers()
        ? CardGraph.existing(cards, reading.workspace(),
            reading.card().blockers())
        : Uni.createFrom().item(List.of());
    return blockers.invoke(entry::require);
  }

  private Uni<CardMove> counted(Reading reading, CardMove move) {
    Card card = reading.card();
    boolean changesColumn = !move.isEmpty()
        && !move.card().state().isIn(card.column());
    if (!changesColumn || card.parent().isEmpty()) {
      return Uni.createFrom().item(move);
    }
    return cards.find(reading.workspace(), card.parent().get())
        .map(parent -> parent == null
            ? move
            : move.countedBy(parent, card.column()));
  }

  private Uni<Reading> read(WorkspaceId workspace, Card card) {
    return BoardLookup.require(boards, workspace, card.board())
        .flatMap(board -> columns.of(workspace, board.id())
            .map(found -> new Reading(workspace, board, card,
                new BoardColumns(found))));
  }

  private Uni<CardMove> planned(Reading reading, Command command,
      Authorship by) {
    Column target = reading.target(command.target());
    if (command.before().isEmpty()) {
      return atEnd(reading, target, by);
    }
    return cards.find(reading.workspace(), command.before().get())
        .map(next -> requireNeighbor(next, reading.card(), target))
        .flatMap(next -> beforeCard(reading, target, next, by));
  }

  private Uni<CardMove> atEnd(Reading reading, Column target, Authorship by) {
    Card card = reading.card();
    if (!card.isIn(target.id())) {
      return Uni.createFrom().item(
          CardMove.of(card, reading.source(), Slot.atEnd(target), by));
    }
    return cards.following(reading.workspace(), card, 1)
        .map(after -> after.isEmpty()
            ? CardMove.unmoved(card)
            : CardMove.of(card, reading.source(), Slot.atEnd(target), by));
  }

  private Uni<CardMove> beforeCard(Reading reading, Column target, Card next,
      Authorship by) {
    Card card = reading.card();
    return cards.preceding(reading.workspace(), next, 1)
        .flatMap(preceding -> {
          Optional<Card> previous = preceding.isEmpty()
              ? Optional.empty()
              : Optional.of(preceding.get(0));
          if (previous.isPresent() && previous.get().id().equals(card.id())) {
            return Uni.createFrom().item(CardMove.unmoved(card));
          }
          Optional<Slot> slot = Slot.before(target, next, previous);
          if (slot.isPresent()) {
            return Uni.createFrom()
                .item(CardMove.of(card, reading.source(), slot.get(), by));
          }
          return spread(reading, target, next, by);
        });
  }

  private Uni<CardMove> spread(Reading reading, Column target, Card next,
      Authorship by) {
    Uni<List<Card>> preceding = cards.preceding(reading.workspace(), next,
        Slot.PRECEDING_READ);
    Uni<List<Card>> following = cards.following(reading.workspace(), next,
        Slot.FOLLOWING_READ);
    return Uni.combine().all().unis(preceding, following).asTuple()
        .map(around -> CardMove.of(reading.card(), reading.source(),
            Slot.spreading(target, reading.card(), next, around.getItem1(),
                around.getItem2()),
            by));
  }

  private Uni<Card> save(Reading reading, CardMove move,
      CommandContext context) {
    if (move.isEmpty()) {
      return Uni.createFrom().item(reading.card());
    }
    return WriteAttempts.stale(cards.move(reading.workspace(), move, context));
  }

  private static void requireExpected(Card card, Optional<Revision> expected) {
    if (expected.isPresent()) {
      card.revision().requireMatches(expected.get(), "O cartão");
    }
  }

  private static Card requireNeighbor(Card next, Card moving, Column target) {
    boolean inTarget = next != null && next.board().equals(moving.board())
        && next.isIn(target.id()) && !next.isArchived();
    if (!inTarget) {
      throw BoardError.invalidInput(
          "O cartão de referência precisa estar na coluna de destino");
    }
    if (next.id().equals(moving.id())) {
      throw BoardError
          .invalidInput("O cartão não pode ir para antes dele mesmo");
    }
    return next;
  }
}
