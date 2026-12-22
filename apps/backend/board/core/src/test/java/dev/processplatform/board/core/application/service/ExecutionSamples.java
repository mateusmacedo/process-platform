package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;

import java.util.Optional;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardDelegating;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardRunning;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.ProcessTask;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunTrigger;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.TaskState;

/** Cartões em execução, filhos delegados e mensagens para os testes. */
final class ExecutionSamples {

  static final Authorship BY_ANA = new Authorship(WORKSPACE,
      Actor.of(FixedGrants.ANA), NOW);
  static final CommandContext ANA_STARTED = new CommandContext(
      Actor.of(FixedGrants.ANA), new IdempotencyKey("key-0"), "hash-0",
      "correlation-0");

  private ExecutionSamples() {
  }

  /** O cartão com a execução reservada pela versão do vínculo. */
  static Card running(Card card, BoardBindingVersion binding, String run) {
    return CardRunning.reserve(card, new CardRunning.Start(new RunId(run),
        binding, RunTrigger.COLUMN), ANA_STARTED, BY_ANA).state();
  }

  /** O cartão que executa a tarefa do dono, por delegação. */
  static Card delegated(Card child, TaskId task, CardId owner, String run) {
    ProcessTask executed = new ProcessTask(task, new RunId(run), owner,
        "Etapa", TaskState.OPEN);
    return CardDelegating.delegate(Change.none(child), executed, BY_ANA)
        .state();
  }

  /** A mensagem da fila de entrada com o {@code eventId}. */
  static Delivery delivery(String eventId) {
    return new Delivery(WORKSPACE, new IdempotencyKey(eventId),
        "correlation-run");
  }

  /** Grava o cartão no fim da coluna, que passa a contá-lo. */
  static void store(PurchasesBoard purchases, Card card) {
    purchases.cards.put(WORKSPACE, card);
    Column column = purchases.columns.get(WORKSPACE, card.column());
    purchases.columns.put(WORKSPACE,
        new Column(column.id(), column.board(), column.name(),
            column.position(), column.wip(), column.hidden(), column.locked(),
            column.occupancy() + 1, Optional.of(card.position()),
            column.revision()));
  }
}
