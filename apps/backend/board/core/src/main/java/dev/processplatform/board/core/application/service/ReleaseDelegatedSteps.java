package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardDelegating;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.RunCause;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Cards;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Desfaz, quando a execução acaba ({@code run.closed.v1}), o elo dos cartões
 * filhos que ainda executam uma etapa delegada dela: a tarefa não foi
 * decidida e não será mais. Cada filho é gravado na própria transação, como
 * política, com o fato do elo desfeito no histórico dele.
 *
 * <p>
 * NOTE: os filhos vêm do índice dos filhos do cartão dono; o filho delegado
 * que uma pessoa pôs sob outro pai não é achado e fica com o elo.
 */
public final class ReleaseDelegatedSteps {

  static final String POLICY = "run-closed-step";
  private static final String BUSY = "O cartão filho recebeu outras mudanças"
      + " ao mesmo tempo.";

  /** A execução encerrada, o cartão dono dela e como ela terminou. */
  public record Command(Delivery delivery, RunId run, CardId owner,
      RunCause cause) {

    public Command {
      Objects.requireNonNull(delivery, "delivery");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(owner, "owner");
      Objects.requireNonNull(cause, "cause");
    }
  }

  private final Cards cards;
  private final Clock clock;

  public ReleaseDelegatedSteps(Cards cards, Clock clock) {
    this.cards = Objects.requireNonNull(cards, "cards");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Handling> execute(Command command) {
    Objects.requireNonNull(command, "command");
    WorkspaceId workspace = command.delivery().workspace();
    return cards.children(workspace, command.owner())
        .onItem().transformToMulti(children -> Multi.createFrom()
            .iterable(children))
        .onItem().transformToUniAndConcatenate(child -> released(command,
            child))
        .collect().asList()
        .map(ReleaseDelegatedSteps::summary);
  }

  private Uni<Boolean> released(Command command, CardId child) {
    CommandContext context = command.delivery()
        .context(POLICY + "#" + child.value());
    return WriteAttempts.retrying(cards,
        WriteSubject.ofCard(command.delivery().workspace(), child)
            .within(context),
        () -> attempt(command, child, context), BUSY);
  }

  private Uni<Boolean> attempt(Command command, CardId id,
      CommandContext context) {
    WorkspaceId workspace = command.delivery().workspace();
    Authorship by = new Authorship(workspace, Actor.system(), clock.instant());
    return cards.find(workspace, id).flatMap(child -> {
      if (child == null) {
        return Uni.createFrom().item(false);
      }
      Change<Card> ended = CardDelegating.endWithRun(child, command.run(),
          command.cause(), by);
      if (ended.isEmpty()) {
        return Uni.createFrom().item(false);
      }
      return WriteAttempts.stale(cards.save(workspace, ended, context))
          .replaceWith(true);
    });
  }

  private static Handling summary(List<Boolean> released) {
    int count = 0;
    for (boolean done : released) {
      if (done) {
        count++;
      }
    }
    if (count == 0) {
      return Handling.ignored("no delegated step of the run");
    }
    return Handling.applied("delegated steps released=" + count);
  }
}
