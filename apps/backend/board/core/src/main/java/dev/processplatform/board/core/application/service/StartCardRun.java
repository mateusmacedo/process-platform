package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BoardBindings;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardRunning;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunTrigger;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * O início manual da execução no cartão, pelo vínculo da chave na versão em
 * uso: reserva a execução no cartão e grava o pedido de início, como o
 * movimento para a coluna de gatilho ({@link CardRunning}).
 */
public final class StartCardRun {

  public static final BoardPermission REQUIRED = BoardPermission.START_EXECUTIONS;

  private static final String BUSY = "O cartão recebeu outras mudanças ao"
      + " mesmo tempo. Tente iniciar a execução de novo.";

  public record Command(WorkspaceId workspace, CardId card, BindingKey binding,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(binding, "binding");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Cards cards;
  private final Bindings bindings;
  private final Supplier<RunId> runs;
  private final Clock clock;

  public StartCardRun(Grants grants, Boards boards, Cards cards,
      Bindings bindings, Supplier<RunId> runs, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.bindings = Objects.requireNonNull(bindings, "bindings");
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<CardView> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> WriteAttempts
            .retrying(cards,
                WriteSubject.ofCard(command.workspace(), command.card())
                    .within(context),
                () -> attempt(command, context), BUSY));
  }

  private Uni<CardView> attempt(Command command, CommandContext context) {
    WorkspaceId workspace = command.workspace();
    return CardLookup.requireLive(cards, workspace, command.card())
        .flatMap(card -> BoardLookup.require(boards, workspace, card.board())
            .flatMap(board -> bindings.current(workspace, board.id())
                .map(BoardBindings::new)
                .map(found -> reserved(command, card, found, context))
                .flatMap(change -> save(workspace, change, context))
                .map(saved -> CardView.of(saved, board))));
  }

  private Change<Card> reserved(Command command, Card card,
      BoardBindings found, CommandContext context) {
    CardRunning.Start start = new CardRunning.Start(runs.get(),
        found.requireFor(command.binding(), card), RunTrigger.MANUAL);
    Authorship by = new Authorship(command.workspace(), context.actor(),
        clock.instant());
    return CardRunning.reserve(card, start, context, by);
  }

  private Uni<Card> save(WorkspaceId workspace, Change<Card> change,
      CommandContext context) {
    if (change.isEmpty()) {
      return Uni.createFrom().item(change.state());
    }
    return WriteAttempts.stale(cards.save(workspace, change, context));
  }
}
