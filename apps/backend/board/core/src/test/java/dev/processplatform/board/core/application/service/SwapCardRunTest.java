package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardCapacityWaits;
import dev.processplatform.board.core.domain.model.CardFact.RunSwapped;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardMilestones;
import dev.processplatform.board.core.domain.model.CardRunning;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.Occurrence;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.RunCause;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunReservation;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.RunSwapAnswers;
import io.smallrye.mutiny.Uni;

class SwapCardRunTest {

  private static final CardId CONTRACT = new CardId("card-1");
  private static final BoardBindingVersion REVIEW = BindingSamples.version(ID,
      BindingSamples.REVIEW, 2,
      BindingSamples.terms(DOING, new MilestoneColumn("review", DONE)));
  private static final ProcessVersionRef TARGET = new ProcessVersionRef(
      "p-contrato", 3);
  private static final String SWAP_EVENT = "evt-swap";

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final RecordingAnswers answers = new RecordingAnswers();
  private final SwapCardRun swapCardRun = new SwapCardRun(purchases.cards,
      purchases.bindings, answers, CLOCK);

  @BeforeEach
  void storeTheRunningContract() {
    purchases.bindings.put(WORKSPACE, REVIEW);
    ExecutionSamples.store(purchases, ExecutionSamples.running(
        PurchasesBoard.card(CONTRACT, DOING, 1,
            dev.processplatform.board.core.domain.model.Position.first(),
            "Contrato"),
        REVIEW, "run-1"));
  }

  private Handling swap(String from, String to, String eventId,
      List<String> milestones) {
    return await(swapCardRun.execute(new SwapCardRun.Command(
        ExecutionSamples.delivery(eventId),
        new CardRunning.Swap(CONTRACT, new RunId(from), new RunId(to), TARGET,
            "mig-1"),
        milestones)));
  }

  private Handling swap() {
    return swap("run-1", "run-2", SWAP_EVENT, List.of("review"));
  }

  private Card contract() {
    return purchases.cards.get(WORKSPACE, CONTRACT);
  }

  private RunReservation reservation() {
    return contract().run().orElseThrow();
  }

  private List<DomainFact> facts() {
    return purchases.log.facts();
  }

  private static RunSwapped answer(String result, String reason) {
    return answer(result, reason, SWAP_EVENT);
  }

  private static RunSwapped answer(String result, String reason,
      String eventId) {
    Occurrence occurrence = new Occurrence(WORKSPACE.value(), "card-1",
        "system", NOW.toString()).causedBy(
            new Causation(eventId,
                "correlation-run"));
    return new RunSwapped(occurrence, "mig-1", "card-1", "run-1", "run-2",
        result, reason);
  }

  @Test
  void movesTheReservationToTheNewRunWithTheTargetVersion() {
    Handling handling = swap();

    assertEquals(Handling.applied("swapped"), handling);
    assertEquals(new RunId("run-2"), reservation().run());
    assertEquals(TARGET, reservation().process());
    assertEquals(2, reservation().bindingVersion());
    assertEquals(0, reservation().milestoneVersion());
  }

  @Test
  void recordsTheSwapInTheCardHistory() {
    swap();

    assertEquals(List.of(answer("swapped", null)), facts());
    assertTrue(answers.recorded().isEmpty());
  }

  @Test
  void answersAgainWithoutChangingTheCardWhenTheNewRunAlreadyHoldsIt() {
    swap();
    int factsBefore = facts().size();

    Handling handling = swap("run-1", "run-2", "evt-swap-2",
        List.of("review"));

    assertEquals(Handling.applied("already in the new run"), handling);
    assertEquals(factsBefore, facts().size());
    assertEquals(List.of(answer("swapped", null, "evt-swap-2")),
        answers.recorded());
  }

  @Test
  void refusesWhenTheCardDoesNotExist() {
    purchases.cards.clear();

    Handling handling = swap();

    assertEquals(Handling.refused("card_not_found"), handling);
    assertEquals(List.of(answer("refused", "card_not_found")),
        answers.recorded());
    assertEquals(new Revision(1), answers.revisions().get(0));
  }

  @Test
  void refusesWhenAnotherRunHoldsTheCard() {
    Handling handling = swap("run-0", "run-2", SWAP_EVENT, List.of("review"));

    assertEquals(Handling.refused("reservation_not_held"), handling);
    assertEquals(new RunId("run-1"), reservation().run());
    assertTrue(facts().isEmpty());
  }

  @Test
  void refusesWhileTheOldRunWaitsForASlot() {
    Card waiting = CardCapacityWaits.start(contract(),
        new CardMilestones.Target(new RunId("run-1"), "review", DONE),
        new IdempotencyKey("evt-0"), "correlation-run", Duration.ofHours(24),
        new Authorship(WORKSPACE, Actor.system(), NOW)).state();
    purchases.cards.put(WORKSPACE, waiting);

    Handling handling = swap();

    assertEquals(Handling.refused("reservation_not_held"), handling);
    assertEquals(new RunId("run-1"), reservation().run());
  }

  @Test
  void refusesWhenAChildCardStillRunsAStepOfTheOldRun() {
    Card child = ExecutionSamples.delegated(
        PurchasesBoard.linked(new CardId("child-1"), DOING, 2, "Revisão",
            Optional.of(CONTRACT), List.of(), ChildCounts.none()),
        new TaskId("task-1"), CONTRACT, "run-1");
    purchases.cards.put(WORKSPACE, child);

    Handling handling = swap();

    assertEquals(Handling.refused("delegated_step"), handling);
    assertEquals(List.of(answer("refused", "delegated_step")),
        answers.recorded());
    assertEquals(new RunId("run-1"), reservation().run());
  }

  @Test
  void refusesWhenAMilestoneOfTheTargetVersionHasNoColumnInTheFixedBinding() {
    Handling handling = swap("run-1", "run-2", SWAP_EVENT,
        List.of("review", "approve"));

    assertEquals(Handling.refused("milestones_unmapped"), handling);
    assertEquals(List.of(answer("refused", "milestones_unmapped")),
        answers.recorded());
    assertEquals(new RunId("run-1"), reservation().run());
  }

  @Test
  void keepsTheNewRunWhenTheOldRunCloses() {
    swap();

    Handling handling = await(new CloseCardRun(purchases.cards,
        purchases.waits, CLOCK).execute(
            new CloseCardRun.Command(
                ExecutionSamples.delivery("evt-closed"), new RunId("run-1"),
                CONTRACT, RunCause.FAILED)));

    assertEquals(Handling.Kind.IGNORED, handling.kind());
    assertEquals(new RunId("run-2"), reservation().run());
  }

  @Test
  void ignoresTheMilestoneOfTheOldRunAfterTheSwap() {
    swap();
    ApplyMilestone applyMilestone = new ApplyMilestone(purchases.boards,
        purchases.columns, purchases.cards, purchases.bindings,
        purchases.waits, Duration.ofHours(24), CLOCK);

    Handling handling = await(applyMilestone.execute(new ApplyMilestone.Command(
        ExecutionSamples.delivery("evt-milestone"), new RunId("run-1"),
        CONTRACT, "review")));

    assertEquals(Handling.Kind.IGNORED, handling.kind());
    assertEquals(new RunId("run-2"), reservation().run());
  }

  /** A resposta gravada sem tocar no cartão, em ordem. */
  private static final class RecordingAnswers implements RunSwapAnswers {

    private final List<RunSwapped> answers = new ArrayList<>();
    private final List<Revision> revisions = new ArrayList<>();

    @Override
    public Uni<Void> answer(WorkspaceId workspace, RunSwapped answer,
        Revision revision, Optional<BoardId> board, CommandContext context) {
      answers.add(answer);
      revisions.add(revision);
      return Uni.createFrom().voidItem();
    }

    List<RunSwapped> recorded() {
      return answers;
    }

    List<Revision> revisions() {
      return revisions;
    }
  }
}
