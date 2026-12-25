package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardBindings;
import dev.processplatform.board.core.domain.model.BoardColumns;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.ColumnGuard;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Cria o cartão no fim da coluna, com o número seguinte do quadro. A coluna
 * travada e a de limite rígido cheia recusam o cartão; a de limite flexível
 * aceita. Com pai, do mesmo quadro, o cartão nasce filho dele ({@link
 * CardBirth}). Na coluna de gatilho de um vínculo, o cartão nasce com a
 * execução reservada e o pedido de início na mesma transação
 * ({@link BoardBindings#startingOnBirth}). A coluna protegida por um vínculo
 * do tipo do cartão recusa com {@code card_guarded_column} ({@link
 * ColumnGuard}).
 *
 * <p>
 * NOTE: quando outro pedido muda o quadro ou a coluna entre a leitura e a
 * gravação, a gravação não acontece, e o caso de uso lê de novo e tenta outra
 * vez ({@link WriteAttempts}).
 */
public final class CreateCard {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  private static final String BUSY = "O quadro recebeu outras mudanças ao"
      + " mesmo tempo. Tente criar o cartão de novo.";

  /** NOTE: {@code description} nula ou em branco deixa o cartão sem ela. */
  public record Command(WorkspaceId workspace, BoardId board, ColumnId column,
      String title, String description, Optional<CardId> parent,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(column, "column");
      Objects.requireNonNull(parent, "parent");
      Objects.requireNonNull(request, "request");
    }

    /** O cartão sem pai. */
    public Command(WorkspaceId workspace, BoardId board, ColumnId column,
        String title, String description, CommandRequest request) {
      this(workspace, board, column, title, description, Optional.empty(),
          request);
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;
  private final Cards cards;
  private final Bindings bindings;
  private final Supplier<CardId> ids;
  private final Supplier<RunId> runs;
  private final Clock clock;

  public CreateCard(Grants grants, Boards boards, Columns columns, Cards cards,
      RunStarts starts, Supplier<CardId> ids, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
    this.cards = Objects.requireNonNull(cards, "cards");
    Objects.requireNonNull(starts, "starts");
    this.bindings = starts.bindings();
    this.ids = Objects.requireNonNull(ids, "ids");
    this.runs = starts.runs();
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<CardView> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> createFor(command, context));
  }

  /**
   * WHY: a integração e as automações já trazem o autor no contexto e não têm
   * pessoa logada para conferir; quem chama confere a permissão antes.
   */
  public Uni<CardView> createFor(Command command, CommandContext context) {
    CardId id = ids.get();
    return WriteAttempts.retrying(cards,
        WriteSubject.ofBoard(command.workspace(), command.board())
            .within(context),
        () -> attempt(command, id, context), BUSY);
  }

  private Uni<CardView> attempt(Command command, CardId id,
      CommandContext context) {
    Authorship by = new Authorship(command.workspace(), context.actor(),
        clock.instant());
    return BoardLookup.require(boards, command.workspace(), command.board())
        .flatMap(board -> parentOf(command)
            .flatMap(parent -> columns.of(command.workspace(), board.id())
                .map(found -> CardBirth.of(board, new BoardColumns(found),
                    new CardBirth.Request(id, command.column(),
                        command.title(), command.description(),
                        parent.map(Change::none)),
                    by)))
            .flatMap(creation -> bindingsFor(command.workspace(), board)
                .map(found -> started(found, creation, board, context, by))))
        .flatMap(creation -> WriteAttempts
            .stale(cards.create(creation, context))
            .map(card -> CardView.of(card, creation.board())));
  }

  /**
   * WHY: a coluna de conclusão nunca dispara um vínculo, mas pode ser
   * protegida por um; toda criação lê os vínculos do quadro.
   */
  private Uni<BoardBindings> bindingsFor(WorkspaceId workspace, Board board) {
    return bindings.current(workspace, board.id()).map(BoardBindings::new);
  }

  private Cards.NewCard started(BoardBindings found, Cards.NewCard creation,
      Board board, CommandContext context, Authorship by) {
    ColumnGuard.outsideRun(found).requireBirth(creation.card().state(),
        creation.column());
    Change<Card> card = found.startingOnBirth(creation.card(), board,
        runs.get(), context, by);
    return new Cards.NewCard(creation.board(), creation.column(), card,
        creation.parent());
  }

  private Uni<Optional<Card>> parentOf(Command command) {
    if (command.parent().isEmpty()) {
      return Uni.createFrom().item(Optional.empty());
    }
    return cards.find(command.workspace(), command.parent().get())
        .map(parent -> Optional.of(requireParent(parent)));
  }

  private static Card requireParent(Card parent) {
    if (parent == null) {
      throw BoardError
          .invalidInput("O pai precisa ser um cartão do mesmo quadro");
    }
    return parent;
  }
}
