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

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.Code;
import dev.processplatform.board.core.domain.model.BindingFact.BindingActivated;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.Revision;

class BindingCommandsTest {

  private static final BindingTerms FIRST_TERMS = BindingSamples.terms(TODO);
  private static final BindingTerms REVIEWING = BindingSamples.terms(TODO,
      new MilestoneColumn("Em análise", DOING));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final FixedProcessVersions processes = new FixedProcessVersions();
  private final ListBindings listBindings = new ListBindings(purchases.grants,
      purchases.boards, purchases.bindings);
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
        .execute(new ListBindings.Command(WORKSPACE, ID))).current());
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
