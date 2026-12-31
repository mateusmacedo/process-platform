package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardArchiving;
import dev.processplatform.board.core.domain.model.CardFact.StepEnded;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.Occurrence;
import dev.processplatform.board.core.domain.model.RunCause;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.StepDelegation;
import dev.processplatform.board.core.domain.model.TaskId;

class ReleaseDelegatedStepsTest {

  private static final CardId OWNER = new CardId("card-1");
  private static final CardId CHILD = new CardId("child-1");
  private static final CardId OTHER_RUN_CHILD = new CardId("child-2");
  private static final CardId PLAIN_CHILD = new CardId("child-3");
  private static final TaskId TASK = new TaskId("run-1.token-3");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final ReleaseDelegatedSteps releaseDelegatedSteps = new ReleaseDelegatedSteps(
      purchases.cards, CLOCK);

  @BeforeEach
  void storeTheChildrenOfTheOwner() {
    purchases.storeRules();
    ExecutionSamples.store(purchases, delegated(CHILD, TASK, "run-1"));
    ExecutionSamples.store(purchases, delegated(OTHER_RUN_CHILD,
        new TaskId("run-0.token-1"), "run-0"));
    ExecutionSamples.store(purchases, child(PLAIN_CHILD));
  }

  private static Card child(CardId id) {
    return PurchasesBoard.linked(id, DOING, 2, "Filho", Optional.of(OWNER),
        List.of(), ChildCounts.none());
  }

  private static Card delegated(CardId id, TaskId task, String run) {
    return ExecutionSamples.delegated(child(id), task, OWNER, run);
  }

  private Handling close(String eventId) {
    return await(releaseDelegatedSteps.execute(
        new ReleaseDelegatedSteps.Command(ExecutionSamples.delivery(eventId),
            new RunId("run-1"), OWNER, RunCause.CANCELLED)));
  }

  private Optional<StepDelegation> linkOf(CardId card) {
    return purchases.cards.get(WORKSPACE, card).delegation();
  }

  @Test
  void releasesTheChildThatStillExecutesAStepOfTheClosedRun() {
    Handling handling = close("evt-9");

    assertEquals(Handling.applied("delegated steps released=1"), handling);
    assertTrue(linkOf(CHILD).orElseThrow().ended());
  }

  @Test
  void recordsThatTheStepEndedWithTheRunInTheHistoryOfTheChild() {
    close("evt-9");

    List<DomainFact> facts = purchases.log.facts();
    assertEquals(List.of(new StepEnded(new Occurrence("w-1", "child-1",
        "system", NOW.toString()), "run-1.token-3", "run-1", "cancelled")),
        facts);
    assertEquals("card.step-ended.v1", facts.get(0).type());
  }

  @Test
  void keepsTheChildOfAnotherRunAndTheChildWithoutStep() {
    close("evt-9");

    assertEquals("run-0", linkOf(OTHER_RUN_CHILD).orElseThrow().run().value());
    assertEquals(Optional.empty(), linkOf(PLAIN_CHILD));
    assertEquals(1, purchases.log.facts().size());
  }

  @Test
  void doesNothingWhenTheSameMessageArrivesAgain() {
    close("evt-9");

    Handling again = close("evt-9");

    assertEquals(Handling.Kind.IGNORED, again.kind());
    assertEquals(1, purchases.log.facts().size());
  }

  @Test
  void keepsTheChildThatLeftTheBoard() {
    Card read = purchases.cards.get(WORKSPACE, CHILD);
    purchases.cards.put(WORKSPACE, CardArchiving
        .archiveWith(read, read, ExecutionSamples.BY_ANA).state());

    assertEquals(Handling.Kind.IGNORED, close("evt-9").kind());
  }

  @Test
  void ignoresAnOwnerWithoutChildren() {
    purchases.cards.clear();

    assertEquals(Handling.ignored("no delegated step of the run"),
        close("evt-9"));
  }
}
