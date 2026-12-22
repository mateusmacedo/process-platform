package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.SAVED;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardArchiving;
import dev.processplatform.board.core.domain.model.CardFact.RunStartRequested;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardRunning;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunReservation;
import dev.processplatform.board.core.domain.model.RunTrigger;

class StartCardRunTest {

  private static final CardId CONTRACT = new CardId("card-1");
  private static final BoardBindingVersion REVIEW = BindingSamples.version(ID,
      BindingSamples.REVIEW, 2, BindingSamples.terms(DOING));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final StartCardRun startCardRun = new StartCardRun(purchases.grants,
      purchases.boards, purchases.cards, purchases.bindings,
      PurchasesBoard::nextRun, CLOCK);

  @BeforeEach
  void storeTheCardAndTheBinding() {
    purchases.cards.put(WORKSPACE, PurchasesBoard.card(CONTRACT, TODO, 1,
        Position.first(), "Contrato"));
    purchases.bindings.put(WORKSPACE, REVIEW);
  }

  private StartCardRun.Command command(String key, CommandRequest request) {
    return new StartCardRun.Command(WORKSPACE, CONTRACT, new BindingKey(key),
        request);
  }

  private CardView start() {
    return await(startCardRun.execute(command("contract-review", REQUEST)));
  }

  @Test
  void reservesTheRunAndRequestsTheStartByHand() {
    purchases.grants.allow(WORKSPACE, BoardPermission.START_EXECUTIONS);

    CardView started = start();

    RunReservation reserved = started.card().run().orElseThrow();
    assertEquals(new RunId("run-1"), reserved.run());
    assertEquals(RunTrigger.MANUAL, reserved.trigger());
    assertEquals(2, reserved.bindingVersion());
    assertEquals(SAVED.next(), started.card().revision());
    assertEquals(List.of(new RunStartRequested(occurrence("card-1"), "run-1",
        "card-1", "b-compras", "contract-review", 2, "proc-contratos", 5,
        List.of(), "manual", null)), purchases.log.facts());
    assertEquals(started.card(), purchases.cards.get(WORKSPACE, CONTRACT));
  }

  @Test
  void asksForThePermissionToStartExecutions() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.FORBIDDEN,
        startCardRun.execute(command("contract-review", REQUEST)));
  }

  @Test
  void refusesASecondRunWhileTheCardHasOne() {
    purchases.grants.allow(WORKSPACE, BoardPermission.START_EXECUTIONS);
    start();
    CommandRequest another = new CommandRequest(new IdempotencyKey("key-2"),
        "hash-2", "correlation-2");

    assertFails(Code.CARD_HAS_ACTIVE_RUN,
        startCardRun.execute(command("contract-review", another)));
  }

  @Test
  void answersTheSameRunToTheSameRequestWithoutWritingAgain() {
    purchases.grants.allow(WORKSPACE, BoardPermission.START_EXECUTIONS);
    CardView first = start();

    CardView again = start();

    assertEquals(first.card(), again.card());
    assertEquals(1, purchases.log.facts().size());
  }

  @Test
  void refusesABindingThatTheBoardDoesNotHave() {
    purchases.grants.allow(WORKSPACE, BoardPermission.START_EXECUTIONS);

    assertFails(Code.BINDING_INVALID,
        startCardRun.execute(command("outro", REQUEST)));
  }

  @Test
  void refusesTheArchivedCard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.START_EXECUTIONS);
    Card card = purchases.cards.get(WORKSPACE, CONTRACT);
    purchases.cards.put(WORKSPACE, CardArchiving.archiveWith(card, card,
        new Authorship(WORKSPACE, Actor.system(), NOW)).state());

    assertFails(Code.CONFLICT,
        startCardRun.execute(command("contract-review", REQUEST)));
  }

  @Test
  void readsAgainWhenAnotherRunIsReservedBeforeTheWrite() {
    purchases.grants.allow(WORKSPACE, BoardPermission.START_EXECUTIONS);
    AtomicBoolean crossed = new AtomicBoolean();
    purchases.cards.interfereWithSaves(() -> {
      if (!crossed.getAndSet(true)) {
        purchases.cards.put(WORKSPACE, reservedElsewhere());
      }
    });

    assertFails(Code.CARD_HAS_ACTIVE_RUN,
        startCardRun.execute(command("contract-review", REQUEST)));
    assertEquals(new RunId("run-0"), purchases.cards
        .get(WORKSPACE, CONTRACT).run().orElseThrow().run());
  }

  /** O cartão que outro pedido reservou e gravou, com a revisão seguinte. */
  private static Card reservedElsewhere() {
    Card touched = new Card(CONTRACT, ID, TODO, 1, Position.first(),
        "Contrato", "", Optional.empty(), CardFieldValues.none(), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(),
        Optional.empty(), 0, new Revision(2));
    CommandContext other = new CommandContext(Actor.of(FixedGrants.ANA),
        new IdempotencyKey("other"), "hash", "corr");
    return CardRunning.reserve(touched,
        new CardRunning.Start(new RunId("run-0"), REVIEW, RunTrigger.MANUAL),
        other, new Authorship(WORKSPACE, Actor.of(FixedGrants.ANA), NOW))
        .state();
  }
}
