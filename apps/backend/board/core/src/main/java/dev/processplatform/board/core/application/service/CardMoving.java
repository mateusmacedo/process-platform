package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardMove;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.DoneEntry;
import dev.processplatform.board.core.domain.model.ProcessTask;
import dev.processplatform.board.core.domain.model.Slot;
import dev.processplatform.board.core.domain.model.WipAdmission;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import io.smallrye.mutiny.Uni;

/**
 * Uma tentativa de mover o cartão já lido, com o quadro dele: lê as colunas
 * do quadro, confere as barreiras da coluna de conclusão ({@link DoneEntry}),
 * acha o lugar, conta o cartão no pai e grava. Serve ao comando de uma pessoa
 * ({@link MoveCard}) e ao de uma automação ({@link AutomationActions}), que
 * passam pelas mesmas barreiras e limites.
 *
 * <p>
 * NOTE: a gravação recusada porque outro pedido mudou o cartão, as colunas ou
 * os vizinhos sai marcada por {@link WriteAttempts#stale(Uni)}, para quem chama
 * ler de novo e tentar outra vez.
 */
final class CardMoving {

  /**
   * O cartão lido, o quadro dele e o lugar pedido (antes de {@code before} ou
   * no fim de {@code target}); o limite vale como o {@code admission} pede, e
   * {@code delegatedTask} é a tarefa da etapa do filho que uma pessoa leva
   * para a conclusão.
   */
  record Request(WorkspaceId workspace, Board board, Card card,
      ColumnId target, Optional<CardId> before, WipAdmission admission,
      Optional<ProcessTask> delegatedTask) {

    Request {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(before, "before");
      Objects.requireNonNull(admission, "admission");
      Objects.requireNonNull(delegatedTask, "delegatedTask");
    }

    Request(WorkspaceId workspace, Board board, Card card, ColumnId target,
        Optional<CardId> before, WipAdmission admission) {
      this(workspace, board, card, target, before, admission,
          Optional.empty());
    }

    Request(WorkspaceId workspace, Board board, Card card, ColumnId target,
        Optional<CardId> before) {
      this(workspace, board, card, target, before, WipAdmission.WITHIN_LIMIT);
    }
  }

  /** Quem grava o movimento: a porta dos cartões ou a das filas de espera. */
  @FunctionalInterface
  interface Writer {

    Uni<Card> write(WorkspaceId workspace, CardMove move,
        CommandContext context);
  }

  /** O pedido com todas as colunas do quadro. */
  private record Reading(Request request, BoardColumns columns) {

    WorkspaceId workspace() {
      return request.workspace();
    }

    Board board() {
      return request.board();
    }

    Card card() {
      return request.card();
    }

    WipAdmission admission() {
      return request.admission();
    }

    Column source() {
      return columns.require(card().column());
    }

    Column target() {
      return columns.find(request.target()).orElseThrow(() -> BoardError
          .invalidInput("A coluna de destino precisa ser do quadro do cartão"));
    }
  }

  private final Columns columns;
  private final Cards cards;
  private final Clock clock;

  CardMoving(Columns columns, Cards cards, Clock clock) {
    this.columns = Objects.requireNonNull(columns, "columns");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  Uni<CardView> move(Request request, CommandContext context) {
    return move(request, context, (move, by) -> move);
  }

  /**
   * O movimento com o que o comando acrescenta ao cartão já no lugar novo,
   * gravado na mesma transação, como a reserva da execução.
   */
  Uni<CardView> move(Request request, CommandContext context,
      BiFunction<CardMove, Authorship, CardMove> addition) {
    return move(request, context, addition, cards::move);
  }

  /**
   * O movimento gravado por {@code writer}, como a admissão da espera por
   * vaga, que tira a espera da fila da coluna na mesma transação.
   */
  Uni<CardView> move(Request request, CommandContext context,
      BiFunction<CardMove, Authorship, CardMove> addition, Writer writer) {
    Authorship by = new Authorship(request.workspace(), context.actor(),
        clock.instant());
    return columns.of(request.workspace(), request.board().id())
        .map(found -> new Reading(request, new BoardColumns(found)))
        .flatMap(reading -> admitted(reading)
            .flatMap(guards -> planned(reading, by)
                .flatMap(move -> counted(reading, move))
                .map(move -> move.guardedBy(guards))
                .map(move -> addition.apply(move, by)))
            .flatMap(move -> save(reading, move, context, writer))
            .map(card -> CardView.of(card, reading.board())));
  }

  /**
   * Confere as barreiras da coluna de conclusão, a da etapa delegada antes
   * das que o quadro liga, como o painel, e emite os bloqueadores
   * lidos, que a gravação confere de novo, para o cartão não entrar com um
   * bloqueador que saiu da coluna de conclusão entre a leitura e a escrita.
   */
  private Uni<List<Card>> admitted(Reading reading) {
    ColumnId target = reading.request().target();
    if (!DoneEntry.enters(reading.board(), reading.card(), target)) {
      return Uni.createFrom().item(List.of());
    }
    DoneEntry entry = new DoneEntry(reading.board(), reading.target(),
        reading.card());
    reading.request().delegatedTask().ifPresent(entry::requireStepResolved);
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

  private Uni<CardMove> planned(Reading reading, Authorship by) {
    Column target = reading.target();
    Optional<CardId> before = reading.request().before();
    if (before.isEmpty()) {
      return atEnd(reading, target, by);
    }
    return cards.find(reading.workspace(), before.get())
        .map(next -> requireNeighbor(next, reading.card(), target))
        .flatMap(next -> beforeCard(reading, target, next, by));
  }

  private Uni<CardMove> atEnd(Reading reading, Column target, Authorship by) {
    Card card = reading.card();
    if (!card.isIn(target.id())) {
      return Uni.createFrom().item(
          CardMove.of(card, reading.source(), Slot.atEnd(target), by,
              reading.admission()));
    }
    return cards.following(reading.workspace(), card, 1)
        .map(after -> after.isEmpty()
            ? CardMove.unmoved(card)
            : CardMove.of(card, reading.source(), Slot.atEnd(target), by,
                reading.admission()));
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
                .item(CardMove.of(card, reading.source(), slot.get(), by,
                    reading.admission()));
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
            by, reading.admission()));
  }

  private static Uni<Card> save(Reading reading, CardMove move,
      CommandContext context, Writer writer) {
    if (move.isEmpty()) {
      return Uni.createFrom().item(reading.card());
    }
    return WriteAttempts
        .stale(writer.write(reading.workspace(), move, context));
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
