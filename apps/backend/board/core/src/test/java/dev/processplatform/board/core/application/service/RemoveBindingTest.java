package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.assertFails;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BindingFact.BindingRemoved;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.Occurrence;
import dev.processplatform.board.core.domain.model.Revision;

class RemoveBindingTest {

  private static final BindingTerms REVIEWING = BindingSamples.terms(TODO,
      new MilestoneColumn("Em análise", DOING));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final FixedProcessVersions processes = new FixedProcessVersions();
  private final RemoveBinding removeBinding = new RemoveBinding(
      purchases.grants, purchases.boards, purchases.bindings, CLOCK);
  private final ActivateBinding activateBinding = new ActivateBinding(
      purchases.grants,
      new ActivateBinding.Reads(purchases.boards, purchases.columns,
          purchases.cardTypes, purchases.bindings, processes),
      CLOCK);
  private final ListBindings listBindings = new ListBindings(purchases.grants,
      purchases.boards, purchases.bindings, purchases.occurrences);

  private RemoveBinding.Command command(BindingKey key,
      Optional<Revision> expected) {
    return new RemoveBinding.Command(WORKSPACE, ID, key, expected, REQUEST);
  }

  private BoardBindingVersion remove(Optional<Revision> expected) {
    return await(removeBinding.execute(command(BindingSamples.REVIEW,
        expected)));
  }

  private void storeInUse(int version) {
    purchases.bindings.put(WORKSPACE, BindingSamples.version(ID,
        BindingSamples.REVIEW, version, REVIEWING));
  }

  private void storeRemoved(int version) {
    purchases.bindings.put(WORKSPACE, BindingSamples.removed(ID,
        BindingSamples.REVIEW, version, REVIEWING));
  }

  @Test
  void writesTheNextVersionInactiveWithTheTermsInUseAndWhoRemovedIt() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    storeInUse(2);

    BoardBindingVersion removed = remove(Optional.empty());

    assertEquals(new BoardBindingVersion(ID, BindingSamples.REVIEW, 3,
        REVIEWING, "p-ana", NOW, false), removed);
    assertEquals(removed, purchases.bindings.versions().get(1));
  }

  @Test
  void recordsTheRemovalFactOnlyForTheOutbox() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    storeInUse(1);

    remove(Optional.empty());

    List<DomainFact> facts = purchases.log.facts();
    assertEquals(List.of(new BindingRemoved(new Occurrence("w-1",
        "b-compras/contract-review", "p-ana", NOW.toString()), "b-compras",
        "contract-review", 2)), facts);
    assertEquals("binding.removed.v1", facts.get(0).type());
  }

  @Test
  void releasesTheProcessTheEventBindingHeld() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    BoardBindingVersion byEvent = BindingSamples.byEvent(ID,
        BindingSamples.REVIEW, 1, BindingSamples.byEvent(TODO),
        BindingSamples.timer("start-month"));
    purchases.bindings.put(WORKSPACE, byEvent);

    BoardBindingVersion removed = remove(Optional.empty());

    assertEquals(byEvent.eventStarts(), removed.eventStarts());
    assertTrue(await(purchases.bindings.owners(WORKSPACE, byEvent.claims()))
        .isEmpty());
  }

  @Test
  void leavesTheRemovedBindingOutOfTheBindingsInUse() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE,
        BoardPermission.READ);
    storeInUse(1);

    remove(Optional.of(new Revision(1)));

    assertTrue(await(listBindings
        .execute(new ListBindings.Command(WORKSPACE, ID))).bindings().current()
        .isEmpty());
  }

  @Test
  void answersTheRemovedBindingAgainWithoutWriting() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    storeInUse(1);
    storeRemoved(2);

    BoardBindingVersion removed = remove(Optional.of(Revision.unsaved()));

    assertEquals(2, removed.version());
    assertFalse(removed.active());
    assertTrue(purchases.log.facts().isEmpty());
  }

  @Test
  void refusesAnIfMatchThatIsNotTheVersionInUse() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    storeInUse(1);
    storeRemoved(2);

    assertFails(Code.PRECONDITION_FAILED, removeBinding
        .execute(command(BindingSamples.REVIEW, Optional.of(new Revision(1)))));
  }

  @Test
  void refusesAKeyThatTheBoardNeverHad() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);

    assertFails(Code.NOT_FOUND, removeBinding
        .execute(command(new BindingKey("aprovacao"), Optional.empty())));
  }

  @Test
  void refusesThePersonWithoutPermissionToUpdateTheBoard() {
    purchases.grants.allow(WORKSPACE, BoardPermission.READ);
    storeInUse(1);

    assertFails(Code.FORBIDDEN,
        removeBinding
            .execute(command(BindingSamples.REVIEW, Optional.empty())));
  }

  @Test
  void readsAgainWhenAnotherChangeWritesFirst() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    storeInUse(1);
    AtomicBoolean crossed = new AtomicBoolean();
    purchases.bindings.interfere(() -> {
      if (!crossed.getAndSet(true)) {
        storeInUse(2);
      }
    });

    assertEquals(3, remove(Optional.empty()).version());
  }

  @Test
  void activatesTheRemovedBindingAgainInTheVersionAfterTheInactiveOne() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
    processes.publish(BindingSamples.PROCESS, true, "Em análise");
    storeInUse(1);
    storeRemoved(2);

    BoardBindingVersion activated = await(activateBinding
        .execute(new ActivateBinding.Command(WORKSPACE, ID,
            BindingSamples.REVIEW, REVIEWING, Optional.of(Revision.unsaved()),
            REQUEST)));

    assertEquals(3, activated.version());
    assertTrue(activated.active());
  }
}
