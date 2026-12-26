package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.OTHER_WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.BoardError.FieldRefusal;
import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.BindingFact.BindingActivated;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingOccurrences;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.OccurrenceRefusal;
import dev.processplatform.board.core.domain.model.ProcessStart;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;

class BindingCommandsTest {

  private static final BindingTerms FIRST_TERMS = BindingSamples.terms(TODO);
  private static final BindingTerms REVIEWING = BindingSamples.terms(TODO,
      new MilestoneColumn("Em análise", DOING));
  private static final BindingTerms BY_EVENT = BindingSamples.byEvent(TODO);
  private static final ProcessStart MONTHLY = BindingSamples
      .timer("start-month");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final FixedProcessVersions processes = new FixedProcessVersions();
  private final ListBindings listBindings = new ListBindings(purchases.grants,
      purchases.boards, purchases.bindings, purchases.occurrences);
  private final ActivateBinding activateBinding = new ActivateBinding(
      purchases.grants,
      new ActivateBinding.Reads(purchases.boards, purchases.columns,
          purchases.cardTypes, purchases.bindings, processes),
      CLOCK);

  private ActivateBinding.Command command(BindingTerms terms,
      Optional<Revision> expected) {
    return new ActivateBinding.Command(WORKSPACE, ID, BindingSamples.REVIEW,
        terms, expected, REQUEST);
  }

  private BoardBindingVersion activate(BindingTerms terms,
      Optional<Revision> expected) {
    return await(activateBinding.execute(command(terms, expected)));
  }

  private void storeFirstVersion() {
    purchases.bindings.put(WORKSPACE, BindingSamples.version(ID,
        BindingSamples.REVIEW, 1, FIRST_TERMS));
  }

  private void allowAndPublish() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    processes.publish(BindingSamples.PROCESS, true, "Em análise");
  }

  @Test
  void listsTheBindingsInUseOfTheBoardInTheOrderOfTheKeys() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);
    BoardBindingVersion second = BindingSamples.version(ID,
        BindingSamples.REVIEW, 2, REVIEWING);
    BoardBindingVersion other = BindingSamples.version(ID,
        new BindingKey("aprovacao"), 1, BindingSamples.terms(DOING));
    storeFirstVersion();
    purchases.bindings.put(WORKSPACE, second);
    purchases.bindings.put(WORKSPACE, other);
    purchases.bindings.put(WORKSPACE, BindingSamples.version(
        new BoardId("b-outro"), BindingSamples.REVIEW, 1, FIRST_TERMS));

    assertEquals(List.of(other, second), await(listBindings
        .execute(new ListBindings.Command(WORKSPACE, ID))).bindings()
        .current());
  }

  @Test
  void listsWhatHappenedToTheOccurrencesThatDidNotBecomeACard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);
    BoardBindingVersion byEvent = OccurrenceSamples.binding(2,
        AutomatedMoveAtCapacity.WAIT);
    BoardBindingVersion byColumn = BindingSamples.version(ID,
        new BindingKey("other"),
        1, REVIEWING);
    purchases.bindings.put(WORKSPACE, byEvent);
    purchases.bindings.put(WORKSPACE, byColumn);
    OccurrenceSamples.waiting(purchases, "order:1", NOW);
    refuse(NOW.minusSeconds(60));
    refuse(NOW);

    BindingsOverview overview = await(
        listBindings.execute(new ListBindings.Command(WORKSPACE, ID)));

    assertEquals(new BindingOccurrences(1,
        List.of(new BindingOccurrences.Refused("column_locked", 2, NOW))),
        overview.occurrencesOf(byEvent));
    assertTrue(overview.occurrencesOf(byColumn).isEmpty());
  }

  private void refuse(Instant at) {
    purchases.occurrences.put(WORKSPACE,
        new StartOccurrences.Refused(ID, BindingSamples.REVIEW,
            OccurrenceRefusal.COLUMN_LOCKED, at, Optional.empty()));
  }

  @Test
  void refusesTheListWithoutReadPermissionOrOfABoardOfAnotherWorkspace() {
    purchases.grants.allow(OTHER_WORKSPACE, BoardPermission.READ);

    assertFails(Code.FORBIDDEN, listBindings
        .execute(new ListBindings.Command(WORKSPACE, ID)));
    assertFails(Code.NOT_FOUND, listBindings
        .execute(new ListBindings.Command(OTHER_WORKSPACE, ID)));
  }

  @Test
  void activatesTheFirstVersionWithTheFactAndTheAuthor() {
    allowAndPublish();

    BoardBindingVersion activated = activate(REVIEWING, Optional.empty());

    assertEquals(new BoardBindingVersion(ID, BindingSamples.REVIEW, 1,
        REVIEWING, "p-ana", NOW), activated);
    assertEquals(List.of(activated), purchases.bindings.versions());
    assertTrue(purchases.log.facts().get(0) instanceof BindingActivated);
    assertEquals("p-ana",
        purchases.log.contexts().get(0).actor().value());
  }

  @Test
  void activatesTheNextVersionOverTheExpectedRevision() {
    allowAndPublish();
    storeFirstVersion();

    BoardBindingVersion activated = activate(REVIEWING,
        Optional.of(new Revision(1)));

    assertEquals(2, activated.version());
    assertEquals(2, purchases.bindings.versions().size());
  }

  @Test
  void refusesAnOutdatedExpectedRevision() {
    allowAndPublish();
    storeFirstVersion();

    assertFails(Code.PRECONDITION_FAILED, activateBinding
        .execute(command(REVIEWING, Optional.of(new Revision(3)))));
    assertFails(Code.PRECONDITION_FAILED, activateBinding
        .execute(new ActivateBinding.Command(WORKSPACE, ID,
            new BindingKey("novo"), REVIEWING, Optional.of(new Revision(1)),
            REQUEST)));
  }

  @Test
  void writesNothingWhenTheTermsAreTheOnesInUse() {
    allowAndPublish();
    storeFirstVersion();

    BoardBindingVersion kept = activate(FIRST_TERMS, Optional.empty());

    assertEquals(1, kept.version());
    assertEquals(1, purchases.bindings.versions().size());
    assertEquals(List.of(), purchases.log.facts());
  }

  @Test
  void refusesAVersionThatTheProcessDoesNotPublish() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.BINDING_INVALID,
        activateBinding.execute(command(REVIEWING, Optional.empty())));
    assertEquals(List.of(), purchases.bindings.versions());
  }

  @Test
  void endsWithoutEffectWhenTheProcessDoesNotAnswer() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    processes.failWith(BoardError.processUnavailable("Sem resposta"));

    assertFails(Code.PROCESS_UNAVAILABLE,
        activateBinding.execute(command(REVIEWING, Optional.empty())));
    assertEquals(List.of(), purchases.bindings.versions());
  }

  @Test
  void asksTheProcessOnlyAfterThePermissionAndTheBoard() {
    assertFails(Code.FORBIDDEN,
        activateBinding.execute(command(REVIEWING, Optional.empty())));
    purchases.grants.allow(OTHER_WORKSPACE, BoardPermission.UPDATE);
    assertFails(Code.NOT_FOUND,
        activateBinding.execute(new ActivateBinding.Command(OTHER_WORKSPACE,
            ID, BindingSamples.REVIEW, REVIEWING, Optional.empty(),
            REQUEST)));

    assertEquals(0, processes.lookups());
  }

  @Test
  void readsAgainWhenAnotherActivationWritesFirst() {
    allowAndPublish();
    AtomicBoolean crossed = new AtomicBoolean();
    purchases.bindings.interfere(() -> {
      if (!crossed.getAndSet(true)) {
        storeFirstVersion();
      }
    });

    BoardBindingVersion activated = activate(REVIEWING, Optional.empty());

    assertEquals(2, activated.version());
    assertEquals(1, processes.lookups());
  }

  @Test
  void activatesByEventHoldingTheProcessInTheWorkspace() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    processes.publishStarting(BindingSamples.PROCESS, MONTHLY);

    BoardBindingVersion activated = activate(BY_EVENT, Optional.empty());

    assertEquals(List.of(MONTHLY), activated.eventStarts());
    BoardError refused = assertFails(Code.BINDING_INVALID,
        activateBinding.execute(another("fechamento")));
    assertEquals(
        List.of(new FieldRefusal("processId", "O processo já inicia por"
            + " evento: o vínculo contract-review do quadro Compras está"
            + " ativo.")),
        refused.fields());
  }

  @Test
  void namesTheOwnerByItsIdWhenTheBoardIsGone() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    processes.publishStarting(BindingSamples.PROCESS, MONTHLY);
    purchases.bindings.put(WORKSPACE, BindingSamples.byEvent(
        new BoardId("b-gone"), new BindingKey("antigo"), 1, BY_EVENT,
        MONTHLY));

    BoardError refused = assertFails(Code.BINDING_INVALID,
        activateBinding.execute(command(BY_EVENT, Optional.empty())));

    assertTrue(refused.fields().get(0).message().contains("quadro b-gone"));
  }

  @Test
  void refusesWithTheOwnerThatReservedBetweenTheReadAndTheWrite() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    processes.publishStarting(BindingSamples.PROCESS, MONTHLY);
    AtomicBoolean crossed = new AtomicBoolean();
    purchases.bindings.interfere(() -> {
      if (!crossed.getAndSet(true)) {
        purchases.bindings.put(WORKSPACE, BindingSamples.byEvent(ID,
            new BindingKey("rapido"), 1, BY_EVENT, MONTHLY));
      }
    });

    BoardError refused = assertFails(Code.BINDING_INVALID,
        activateBinding.execute(command(BY_EVENT, Optional.empty())));

    assertTrue(refused.fields().get(0).message().contains("rapido"));
    assertEquals(1, purchases.bindings.versions().size());
  }

  @Test
  void letsAnotherBindingHoldTheProcessAfterTheOwnerStartsByColumn() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    processes.publishStarting(BindingSamples.PROCESS, MONTHLY,
        ProcessStart.plain("start-hand", "Pedido"));
    activate(BY_EVENT, Optional.empty());
    activate(FIRST_TERMS, Optional.empty());

    BoardBindingVersion other = await(
        activateBinding.execute(another("fechamento")));

    assertEquals(new BindingKey("fechamento"), other.key());
  }

  private static ActivateBinding.Command another(String key) {
    return new ActivateBinding.Command(WORKSPACE, ID, new BindingKey(key),
        BY_EVENT, Optional.empty(), REQUEST);
  }

  @Test
  void answersConflictWhenTheActivationsKeepCrossing() {
    allowAndPublish();
    purchases.bindings.interfere(() -> {
      int next = purchases.bindings.versions().size() + 1;
      purchases.bindings.put(WORKSPACE, BindingSamples.version(ID,
          BindingSamples.REVIEW, next, FIRST_TERMS));
    });

    assertFails(Code.CONFLICT,
        activateBinding.execute(command(REVIEWING, Optional.empty())));
  }
}
